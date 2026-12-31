package com.comfyghoster.comfysmonitor.core;

import java.io.File;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.locks.LockSupport;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonWriter;

import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

// CUÁNTO TARDA EN CARGAR: el arranque del juego por fases (Java y NeoForge, crear los mods, prepararlos, recursos...) y, por cada mod,
// lo que tardan sus eventos de preparación. Además, mientras carga, un muestreador ligero mira cada 25 ms qué está haciendo cada hilo
// que trabaja y se lo apunta al mod (como el monitor normal): así se ve qué mods hacen la carga larga.
// También mide cuánto se tarda en ENTRAR al mundo y cuánto dura cada recarga de recursos (F3+T, cambiar paquetes de recursos).
// Solo trabaja durante la carga (se para al llegar a la pantalla de título) y guarda el último resultado en comfysmonitor/carga.json
public final class StartupProfiler {
    private StartupProfiler() {
    }

    public static final long JVM_START = ManagementFactory.getRuntimeMXBean().getStartTime();
    private static long constructMs;
    private static long commonMs;
    private static long clientSetupMs;
    private static long completeMs;
    private static volatile long titleMs;
    // Por mod: [inicio común, total común, inicio cliente, total cliente] (en ns)
    private static final ConcurrentHashMap<String, long[]> SETUP = new ConcurrentHashMap<>();
    // El muestreo de la carga: veces que se vio trabajando a cada mod
    private static final int[] SAMPLES = new int[ModResolver.MAX];
    private static int vanillaSamples;
    private static int totalSamples;
    private static final int INTERVAL_MS = 25;
    private static volatile boolean sampling;
    // Recargas de recursos y entrada al mundo
    private static volatile long reloadStart;
    public static volatile long lastReloadMs = -1;
    private static long joinStart;
    public static volatile long lastJoinMs = -1;

    public record Phase(String key, long ms) {
    }

    public record ModLoad(String name, float setupMs, float sampledMs) {
    }

    public record Profile(long whenMs, long totalMs, List<Phase> phases, List<ModLoad> mods, long reloadMs, long joinMs, int samples, boolean current) {
    }

    public static volatile Profile profile;

    // ---- Lo llama el mod al construirse (muy pronto en la carga)
    public static void begin(IEventBus modBus) {
        constructMs = System.currentTimeMillis();
        try {
            modBus.addListener(EventPriority.HIGHEST, FMLCommonSetupEvent.class, e -> {
                if (commonMs == 0) {
                    commonMs = System.currentTimeMillis();
                }
            });
            modBus.addListener(EventPriority.LOWEST, FMLClientSetupEvent.class, e -> clientSetupMs = System.currentTimeMillis());
            modBus.addListener(EventPriority.LOWEST, FMLLoadCompleteEvent.class, e -> completeMs = System.currentTimeMillis());
            modBus.addListener(RegisterClientReloadListenersEvent.class, e -> e.registerReloadListener(new ReloadTimer()));
            // El tiempo de preparación de CADA mod: un oyente al principio y otro al final en el canal de eventos de cada mod
            ModList.get().forEachModContainer((id, container) -> {
                IEventBus bus = container.getEventBus();
                if (bus == null) {
                    return;
                }
                try {
                    bus.addListener(EventPriority.HIGHEST, FMLCommonSetupEvent.class, e -> start(id, 0));
                    bus.addListener(EventPriority.LOWEST, FMLCommonSetupEvent.class, e -> end(id, 0));
                    bus.addListener(EventPriority.HIGHEST, FMLClientSetupEvent.class, e -> start(id, 2));
                    bus.addListener(EventPriority.LOWEST, FMLClientSetupEvent.class, e -> end(id, 2));
                } catch (Throwable ignored) {
                    // (un mod con un canal raro: se queda sin su tiempo de preparación)
                }
            });
        } catch (Throwable t) {
            Monitor.LOG.warn("[Comfy's Monitor] No se pudo preparar la medida de la carga: {}", t.toString());
        }
        // El muestreador de la carga, en su propio hilo
        sampling = true;
        Thread thread = new Thread(StartupProfiler::sampleLoop, "Comfy's Monitor carga");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.start();
        loadPrevious();
    }

    private static void start(String id, int slot) {
        SETUP.computeIfAbsent(id, k -> new long[4])[slot] = System.nanoTime();
    }

    private static void end(String id, int slot) {
        long[] v = SETUP.get(id);
        if (v != null && v[slot] != 0) {
            v[slot + 1] += System.nanoTime() - v[slot];
            v[slot] = 0;
        }
    }

    private static void sampleLoop() {
        try {
            ModResolver.init();
            long until = System.currentTimeMillis() + 10 * 60_000L;
            Thread[] threads = new Thread[0];
            long nextList = 0;
            Thread self = Thread.currentThread();
            while (sampling && System.currentTimeMillis() < until) {
                long now = System.currentTimeMillis();
                if (now >= nextList) {
                    // (la lista de hilos se renueva cada segundo)
                    nextList = now + 1000;
                    threads = Thread.getAllStackTraces().keySet().toArray(new Thread[0]);
                }
                for (Thread t : threads) {
                    if (t == self || t.getState() != Thread.State.RUNNABLE || t.getName().startsWith("Comfy's")) {
                        continue;
                    }
                    StackTraceElement[] stack = t.getStackTrace();
                    int mod = -1;
                    boolean vanilla = false;
                    for (StackTraceElement frame : stack) {
                        int c = ModResolver.classify(frame);
                        if (c < 0) {
                            continue;
                        }
                        int index = c & ~ModResolver.WRAP;
                        if (index == ModResolver.VANILLA) {
                            vanilla = true;
                            continue;
                        }
                        mod = index;
                        break;
                    }
                    if (mod >= 0 && mod < SAMPLES.length) {
                        SAMPLES[mod]++;
                        totalSamples++;
                    } else if (vanilla) {
                        vanillaSamples++;
                        totalSamples++;
                    }
                }
                LockSupport.parkNanos(INTERVAL_MS * 1_000_000L);
            }
        } catch (Throwable t) {
            Monitor.LOG.warn("[Comfy's Monitor] Error en el muestreo de la carga: {}", t.toString());
        }
    }

    // ---- La pantalla de título: la carga ha terminado
    public static void onTitle() {
        if (titleMs != 0) {
            return;
        }
        titleMs = System.currentTimeMillis();
        sampling = false;
        try {
            build();
            saveAsync();
        } catch (Throwable t) {
            Monitor.LOG.warn("[Comfy's Monitor] No se pudo preparar el resultado de la carga: {}", t.toString());
        }
    }

    private static void build() {
        List<Phase> phases = new ArrayList<>();
        phase(phases, "java", JVM_START, constructMs);
        phase(phases, "construct", constructMs, commonMs);
        phase(phases, "setup", commonMs, Math.max(clientSetupMs, commonMs));
        phase(phases, "complete", Math.max(clientSetupMs, commonMs), completeMs);
        phase(phases, "title", completeMs, titleMs);
        List<ModLoad> mods = new ArrayList<>();
        int n = ModResolver.count();
        for (int m = ModResolver.FIRST_MOD; m < n; m++) {
            long[] setup = SETUP.get(ModResolver.id(m));
            float setupMs = setup == null ? 0 : (setup[1] + setup[3]) / 1e6f;
            float sampledMs = SAMPLES[m] * (float) INTERVAL_MS;
            if (setupMs >= 1.0f || sampledMs > 0) {
                mods.add(new ModLoad(ModResolver.name(m), setupMs, sampledMs));
            }
        }
        if (vanillaSamples > 0) {
            mods.add(new ModLoad(ModResolver.name(ModResolver.VANILLA), 0, vanillaSamples * (float) INTERVAL_MS));
        }
        mods.sort((a, b) -> Float.compare(b.sampledMs() + b.setupMs(), a.sampledMs() + a.setupMs()));
        profile = new Profile(System.currentTimeMillis(), titleMs - JVM_START, phases, mods.subList(0, Math.min(60, mods.size())), lastReloadMs,
                lastJoinMs, totalSamples, true);
        Monitor.LOG.info("[Comfy's Monitor] Carga: {} ms hasta el título ({} fotos de la carga)", titleMs - JVM_START, totalSamples);
    }

    private static void phase(List<Phase> phases, String key, long from, long to) {
        if (from > 0 && to >= from) {
            phases.add(new Phase(key, to - from));
        }
    }

    // ---- Entrar a un mundo: desde que empieza (servidor integrado o conexión) hasta que ya se puede jugar
    public static void joinStarted() {
        joinStart = System.currentTimeMillis();
    }

    public static void clientTick(Minecraft mc) {
        if (joinStart != 0 && mc.level != null && mc.player != null && mc.screen == null) {
            lastJoinMs = System.currentTimeMillis() - joinStart;
            joinStart = 0;
            Profile p = profile;
            if (p != null) {
                profile = new Profile(p.whenMs(), p.totalMs(), p.phases(), p.mods(), lastReloadMs, lastJoinMs, p.samples(), p.current());
                saveAsync();
            }
            Monitor.LOG.info("[Comfy's Monitor] Entrar al mundo: {} ms", lastJoinMs);
        }
    }

    // ---- Recarga de recursos: un "oyente" que apunta cuándo empieza y cuándo acaba la recarga
    private static final class ReloadTimer implements PreparableReloadListener {
        @Override
        public CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager manager, ProfilerFiller prepProfiler, ProfilerFiller applyProfiler,
                Executor background, Executor game) {
            reloadStart = System.currentTimeMillis();
            return barrier.wait(null).thenRunAsync(() -> {
                lastReloadMs = System.currentTimeMillis() - reloadStart;
                Profile p = profile;
                if (p != null) {
                    profile = new Profile(p.whenMs(), p.totalMs(), p.phases(), p.mods(), lastReloadMs, p.joinMs(), p.samples(), p.current());
                }
            }, game);
        }
    }

    // ---- Guardar / leer el último resultado (comfysmonitor/carga.json)
    private static void saveAsync() {
        Profile p = profile;
        if (p == null) {
            return;
        }
        Thread t = new Thread(() -> {
            try {
                File dir = ReportWriter.folder(net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().toFile());
                Files.createDirectories(dir.toPath());
                java.io.StringWriter text = new java.io.StringWriter();
                JsonWriter w = new JsonWriter(text);
                w.beginObject();
                w.name("when").value(p.whenMs());
                w.name("total").value(p.totalMs());
                w.name("reload").value(p.reloadMs());
                w.name("join").value(p.joinMs());
                w.name("samples").value(p.samples());
                w.name("phases").beginArray();
                for (Phase ph : p.phases()) {
                    w.beginArray().value(ph.key()).value(ph.ms()).endArray();
                }
                w.endArray();
                w.name("mods").beginArray();
                for (ModLoad m : p.mods()) {
                    w.beginArray().value(m.name()).value(Math.round(m.setupMs())).value(Math.round(m.sampledMs())).endArray();
                }
                w.endArray();
                w.endObject();
                w.close();
                Files.writeString(new File(dir, "carga.json").toPath(), text.toString(), StandardCharsets.UTF_8);
            } catch (Throwable e) {
                Monitor.LOG.warn("[Comfy's Monitor] No se pudo guardar carga.json: {}", e.toString());
            }
        }, "Comfy's Monitor guardar carga");
        t.setDaemon(true);
        t.start();
    }

    // (al arrancar: el resultado de la vez anterior, por si se abre el panel antes de que acabe la carga de ahora)
    private static void loadPrevious() {
        try {
            File file = new File(ReportWriter.folder(net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().toFile()), "carga.json");
            if (!file.exists()) {
                return;
            }
            JsonObject o = JsonParser.parseString(Files.readString(file.toPath(), StandardCharsets.UTF_8)).getAsJsonObject();
            List<Phase> phases = new ArrayList<>();
            for (var e : o.getAsJsonArray("phases")) {
                JsonArray a = e.getAsJsonArray();
                phases.add(new Phase(a.get(0).getAsString(), a.get(1).getAsLong()));
            }
            List<ModLoad> mods = new ArrayList<>();
            for (var e : o.getAsJsonArray("mods")) {
                JsonArray a = e.getAsJsonArray();
                mods.add(new ModLoad(a.get(0).getAsString(), a.get(1).getAsFloat(), a.get(2).getAsFloat()));
            }
            profile = new Profile(o.get("when").getAsLong(), o.get("total").getAsLong(), phases, mods, o.get("reload").getAsLong(),
                    o.get("join").getAsLong(), o.get("samples").getAsInt(), false);
        } catch (Throwable ignored) {
            // (sin resultado anterior)
        }
    }

    // (para el informe) los tiempos por mod de la carga, en texto
    public static Map<String, float[]> devSetupTimes() {
        Map<String, float[]> map = new java.util.TreeMap<>();
        for (var e : SETUP.entrySet()) {
            map.put(e.getKey(), new float[] { e.getValue()[1] / 1e6f, e.getValue()[3] / 1e6f });
        }
        return map;
    }
}
