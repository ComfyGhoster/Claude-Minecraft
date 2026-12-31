package com.comfyghoster.comfysmonitor.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.concurrent.atomic.LongAdder;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.Property;

// DETECTOR DE "SPAM" EN EL REGISTRO (latest.log): cuántas líneas escribe cada mod por minuto, y cuántas son avisos (WARN) o errores.
// Un mod que escribe miles de líneas (o el mismo error una y otra vez) gasta disco y procesador, y suele ser la señal de que algo va mal.
// Se añade un "apéndice" al registro de Minecraft que solo CUENTA (no guarda las líneas). Con el monitor apagado no hace nada
public final class LogSpam {
    private LogSpam() {
    }

    private static final int MAX = ModResolver.MAX;
    // Por mod: [3*m] líneas, [3*m+1] avisos, [3*m+2] errores
    private static final AtomicLongArray COUNTS = new AtomicLongArray(MAX * 3);
    private static final ConcurrentHashMap<String, Integer> LOGGER_TO_MOD = new ConcurrentHashMap<>();
    // Los mensajes que más se repiten (avisos y errores): plantilla -> cuántas veces
    private static final ConcurrentHashMap<String, Msg> MESSAGES = new ConcurrentHashMap<>();
    private static final int MAX_MESSAGES = 400;
    private static volatile boolean installed;
    // Cuánto tiempo se ha contado de verdad (con el monitor encendido) y cuándo fue la última vuelta
    private static volatile long activeNs;
    private static long lastSecond;

    static final class Msg {
        final String text;
        final int mod;
        final boolean error;
        final LongAdder count = new LongAdder();

        Msg(String text, int mod, boolean error) {
            this.text = text;
            this.mod = mod;
            this.error = error;
        }
    }

    // Se pone una vez (al arrancar el muestreador)
    static synchronized void install() {
        if (installed) {
            return;
        }
        try {
            LoggerContext context = ((org.apache.logging.log4j.core.Logger) LogManager.getRootLogger()).getContext();
            Configuration config = context.getConfiguration();
            Counter counter = new Counter();
            counter.start();
            config.addAppender(counter);
            config.getRootLogger().addAppender(counter, Level.INFO, null);
            context.updateLoggers();
            installed = true;
            Monitor.LOG.info("[Comfy's Monitor] Detector de spam en el registro preparado");
        } catch (Throwable t) {
            Monitor.LOG.warn("[Comfy's Monitor] No se pudo preparar el detector de spam del registro: {}", t.toString());
        }
    }

    public static boolean installed() {
        return installed;
    }

    static final class Counter extends AbstractAppender {
        Counter() {
            super("ComfysMonitorLogSpam", null, null, true, Property.EMPTY_ARRAY);
        }

        @Override
        public void append(LogEvent event) {
            if (!Monitor.on || !Monitor.trackers) {
                return;
            }
            try {
                int mod = modOf(event.getLoggerName());
                if (mod < 0 || mod >= MAX) {
                    return;
                }
                COUNTS.incrementAndGet(mod * 3);
                Level level = event.getLevel();
                boolean error = level.isMoreSpecificThan(Level.ERROR);
                boolean warn = !error && level.isMoreSpecificThan(Level.WARN);
                if (error) {
                    COUNTS.incrementAndGet(mod * 3 + 2);
                } else if (warn) {
                    COUNTS.incrementAndGet(mod * 3 + 1);
                }
                if (error || warn) {
                    // (la PLANTILLA del mensaje, sin los números que cambian: así "Error en el chunk 12" y "...en el chunk 13" son el mismo)
                    String text = event.getMessage().getFormat();
                    if (text == null || text.isEmpty()) {
                        text = event.getMessage().getFormattedMessage();
                    }
                    if (text == null) {
                        return;
                    }
                    if (text.length() > 160) {
                        text = text.substring(0, 160);
                    }
                    Msg msg = MESSAGES.get(text);
                    if (msg == null) {
                        if (MESSAGES.size() >= MAX_MESSAGES) {
                            return;
                        }
                        String key = text;
                        msg = MESSAGES.computeIfAbsent(key, k -> new Msg(Privacy.clean(k), mod, error));
                    }
                    msg.count.increment();
                }
            } catch (Throwable ignored) {
                // (contar nunca debe romper el registro)
            }
        }
    }

    // ¿De qué mod es este "logger"? Suelen llamarse como la clase (com.autor.mod.Algo), o como el mod ("Iris", "DistantHorizons")
    static int modOf(String logger) {
        if (logger == null || logger.isEmpty()) {
            return ModResolver.OTHER;
        }
        Integer cached = LOGGER_TO_MOD.get(logger);
        if (cached != null) {
            return cached;
        }
        int mod = -1;
        if (ModResolver.ready()) {
            if (logger.indexOf('.') > 0) {
                if (logger.startsWith("net.minecraft") || logger.startsWith("com.mojang") || logger.startsWith("net.neoforged")) {
                    mod = ModResolver.VANILLA;
                } else {
                    mod = ModResolver.ofClassName(logger);
                    // (si no es una clase, puede ser un paquete: se prueba quitando trozos por el final)
                    String name = logger;
                    while ((mod < 0 || mod == ModResolver.VANILLA) && name.lastIndexOf('.') > 0) {
                        name = name.substring(0, name.lastIndexOf('.'));
                        String module = ModResolver.moduleOfPackage(name);
                        if (module != null) {
                            mod = ModResolver.ofModule(module);
                        }
                    }
                }
            }
            if (mod < 0) {
                String lower = logger.toLowerCase(Locale.ROOT).replace(" ", "").replace("-", "").replace("_", "");
                if (lower.equals("minecraft") || lower.equals("neoforge") || lower.startsWith("fml") || lower.equals("mixin")) {
                    mod = ModResolver.VANILLA;
                } else {
                    mod = ModResolver.byModId(logger.toLowerCase(Locale.ROOT));
                    if (mod < 0) {
                        mod = ModResolver.findModInText(lower);
                    }
                }
            }
        }
        if (mod < 0) {
            mod = ModResolver.OTHER;
        }
        if (LOGGER_TO_MOD.size() < 5000) {
            LOGGER_TO_MOD.put(logger, mod);
        }
        return mod;
    }

    // ---- La vista del panel
    public record ModRow(String mod, int index, float linesPerMin, float warnPerMin, float errorPerMin, long lines, long warns, long errors) {
    }

    public record MsgRow(String text, String mod, boolean error, long count) {
    }

    public record View(float linesPerMin, float minutes, ModRow[] mods, MsgRow[] messages) {
    }

    public static volatile View view = new View(0, 0, new ModRow[0], new MsgRow[0]);

    private static final long[] LAST = new long[MAX * 3];
    private static final float[] RATE = new float[MAX * 3];

    // Botón "Reiniciar" (hilo del muestreador)
    static void clear() {
        for (int i = 0; i < COUNTS.length(); i++) {
            COUNTS.set(i, 0);
        }
        MESSAGES.clear();
        java.util.Arrays.fill(LAST, 0);
        java.util.Arrays.fill(RATE, 0);
        activeNs = 0;
        lastSecond = 0;
        view = new View(0, 0, new ModRow[0], new MsgRow[0]);
    }

    // Una vez por segundo (hilo del muestreador): las líneas por minuto (media suavizada de más o menos el último medio minuto)
    static void second(boolean publish) {
        if (!installed) {
            return;
        }
        long now = System.nanoTime();
        long step = now - lastSecond;
        if (lastSecond != 0 && step < 5_000_000_000L) {
            // (un hueco más largo es que el monitor estaba apagado: ese rato no se cuentan líneas, así que tampoco cuenta para la media)
            activeNs += step;
        }
        lastSecond = now;
        int n = Math.min(MAX, ModResolver.count()) * 3;
        float total = 0;
        for (int i = 0; i < n; i++) {
            long c = COUNTS.get(i);
            RATE[i] += ((c - LAST[i]) * 60.0f - RATE[i]) * 0.07f;
            LAST[i] = c;
            if (i % 3 == 0) {
                total += RATE[i];
            }
        }
        if (!publish) {
            return;
        }
        List<ModRow> mods = new ArrayList<>();
        for (int m = 0; m < n / 3; m++) {
            long lines = COUNTS.get(m * 3);
            if (lines == 0) {
                continue;
            }
            mods.add(new ModRow(ModResolver.name(m), m, RATE[m * 3], RATE[m * 3 + 1], RATE[m * 3 + 2], lines, COUNTS.get(m * 3 + 1),
                    COUNTS.get(m * 3 + 2)));
        }
        mods.sort((a, b) -> Long.compare(b.lines(), a.lines()));
        List<MsgRow> messages = new ArrayList<>();
        for (Msg msg : MESSAGES.values()) {
            long c = msg.count.sum();
            if (c >= 3) {
                messages.add(new MsgRow(msg.text, ModResolver.name(msg.mod), msg.error, c));
            }
        }
        messages.sort((a, b) -> Long.compare(b.count(), a.count()));
        float minutes = activeNs / 60e9f;
        view = new View(total, minutes, mods.subList(0, Math.min(10, mods.size())).toArray(new ModRow[0]),
                messages.subList(0, Math.min(6, messages.size())).toArray(new MsgRow[0]));
    }

    // Las líneas por minuto de media DESDE que se mide (para los consejos: más estable que la media de medio minuto)
    public static float averagePerMinute(long lines) {
        float minutes = activeNs / 60e9f;
        return minutes < 0.15f ? 0 : lines / minutes;
    }
}
