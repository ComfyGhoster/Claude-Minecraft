package com.comfyghoster.comfysmonitor.core;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import com.comfyghoster.comfysmonitor.core.Snapshot.ModRow;
import com.comfyghoster.comfysmonitor.core.Snapshot.Stutter;
import com.comfyghoster.comfysmonitor.core.Snapshot.TypeRow;

// El informe en texto ("Exportar informe"): todas las tablas, en español, en <carpeta del juego>/comfysmonitor/informe-<fecha-hora>.txt.
// Se escribe en un hilo aparte (escribir en el disco puede tardar y no queremos que el juego se pare ni un instante)
public final class ReportWriter {
    public static volatile String lastPath;
    public static volatile String lastError;
    public static volatile long lastAtMs;

    private ReportWriter() {
    }

    public static void export(Snapshot snap, File gameDir, String gameInfo) {
        Thread t = new Thread(() -> {
            try {
                File dir = new File(gameDir, "comfysmonitor");
                Files.createDirectories(dir.toPath());
                String stamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(new Date());
                File file = new File(dir, "informe-" + stamp + ".txt");
                Files.writeString(file.toPath(), build(snap, gameInfo), StandardCharsets.UTF_8);
                lastError = null;
                lastPath = file.toPath().toAbsolutePath().normalize().toString();
                Monitor.LOG.info("[Comfy's Monitor] Informe guardado en {}", lastPath);
            } catch (Throwable e) {
                lastError = e.toString();
                Monitor.LOG.warn("[Comfy's Monitor] No se pudo guardar el informe: {}", e.toString());
            }
            lastAtMs = System.currentTimeMillis();
        }, "Comfy's Monitor export");
        t.setDaemon(true);
        t.start();
    }

    public static File folder(File gameDir) {
        return new File(gameDir, "comfysmonitor");
    }

    // Los informes EXPORTADOS a mano desde el histórico: copias de sus .txt en <carpeta>/exportados (así se distinguen los que ya se sacaron)
    public static File exportedFolder(File gameDir) {
        return new File(folder(gameDir), "exportados");
    }

    public static File exportedFile(File gameDir, String base) {
        return new File(exportedFolder(gameDir), base + ".txt");
    }

    public static boolean isExported(File gameDir, String base) {
        return base != null && exportedFile(gameDir, base).exists();
    }

    // Exporta una sesión pasada: copia su informe de texto a exportados/. Devuelve el archivo, o null si su .txt ya no existe
    public static File exportSession(File gameDir, String base) throws java.io.IOException {
        File src = new File(folder(gameDir), base + ".txt");
        if (!src.exists()) {
            return null;
        }
        File out = exportedFile(gameDir, base);
        Files.createDirectories(out.getParentFile().toPath());
        Files.copy(src.toPath(), out.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        return out;
    }

    // El informe de una SESIÓN (automática o en directo): sesion-<fecha-hora>-auto.txt (o -directo) y su .json para el histórico.
    // Lo llama el muestreador al acabar la sesión
    static void writeSession(Snapshot snap, File gameDir, String gameInfo) throws java.io.IOException {
        File dir = folder(gameDir);
        Files.createDirectories(dir.toPath());
        String root = snap.fileBase != null && !snap.fileBase.isEmpty() ? snap.fileBase
                : "sesion-" + new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(new Date(snap.startMs))
                        + (snap.sessionType == Session.LIVE ? "-directo" : "-auto");
        String base = root;
        // (si ya hubiera uno con el mismo nombre, se le añade un número)
        for (int n = 2; new File(dir, base + ".json").exists(); n++) {
            base = root + "-" + n;
        }
        snap.fileBase = base;
        snap.gameInfo = gameInfo;
        File txt = new File(dir, base + ".txt");
        File json = new File(dir, base + ".json");
        Files.writeString(txt.toPath(), build(snap, gameInfo), StandardCharsets.UTF_8);
        Files.writeString(json.toPath(), SessionJson.write(snap), StandardCharsets.UTF_8);
        Monitor.LOG.info("[Comfy's Monitor] Sesión guardada: {} ({} KB + {} KB, gravedad {})", txt.toPath().toAbsolutePath().normalize(),
                txt.length() / 1024, json.length() / 1024, Severity.spanishName(snap.severity));
    }

    // El guardado de seguridad de una sesión en curso: <base>-parcial.txt y .json (se sobrescriben cada 30 s)
    static void writePartial(Snapshot snap, File gameDir, String gameInfo) throws java.io.IOException {
        File dir = folder(gameDir);
        Files.createDirectories(dir.toPath());
        String base = snap.fileBase;
        snap.gameInfo = gameInfo;
        snap.fileBase = base + "-parcial";
        Files.writeString(new File(dir, base + "-parcial.txt").toPath(), build(snap, gameInfo), StandardCharsets.UTF_8);
        // (el .json guarda el nombre "bueno", sin -parcial, para cuando se recupere)
        snap.fileBase = base;
        Files.writeString(new File(dir, base + "-parcial.json").toPath(), SessionJson.write(snap), StandardCharsets.UTF_8);
    }

    static void deletePartial(File gameDir, String base) {
        File dir = folder(gameDir);
        new File(dir, base + "-parcial.txt").delete();
        new File(dir, base + "-parcial.json").delete();
    }

    static String duration(int seconds) {
        if (seconds < 60) {
            return seconds + " s";
        }
        return seconds / 60 + " min " + (seconds % 60) + " s";
    }

    // "12 tirones/min · peor tirón 480 ms · 1 % bajo 18 FPS · culpable: Mod X" (por qué una sesión es crítica)
    public static String severityReason(float spm, float worst, float low1, float gcMs, String culprit, boolean comma) {
        StringBuilder b = new StringBuilder();
        b.append(Fmt.dec(spm, 1, comma)).append(" tirones/min · peor tirón ").append(Fmt.dec(worst, 0, comma)).append(" ms · 1 % bajo ")
                .append(Fmt.dec(low1, 0, comma)).append(" FPS");
        if (gcMs >= 100) {
            b.append(" · recolector ").append(Fmt.dec(gcMs, 0, comma)).append(" ms");
        }
        if (culprit != null && !culprit.isEmpty()) {
            b.append(" · culpable: ").append(culprit);
        }
        return b.toString();
    }

    // (números siempre con coma decimal: el informe va en español)
    private static String n(double v) {
        return Fmt.smart(v, true);
    }

    private static String d(double v, int decimals) {
        return Fmt.dec(v, decimals, true);
    }

    // El nombre que se lee de un efecto medido por GpuSpans. "post:mod:shaders/post/bloom.json" -> "Mod · efecto bloom"
    static String spanLabel(String key) {
        switch (key) {
            case "mano":
                return "La mano (y lo que llevas en ella)";
            case "nubes":
                return "Nubes";
            case "lluvia":
                return "Lluvia y nieve";
            case "veil":
                return "Veil (efectos de pantalla de Sable y de otros mods que lo usan)";
            default:
                break;
        }
        if (key.startsWith("evento:")) {
            // "evento:Mod|neoforge:after_level": lo que dibuja ese mod en ese momento del dibujado del mundo (ver StageListeners)
            int bar = key.indexOf('|');
            String mod = bar > 7 ? key.substring(7, bar) : key.substring(7);
            String stage = bar > 0 ? key.substring(bar + 1) : "";
            stage = stage.substring(stage.indexOf(':') + 1);
            String when = switch (stage) {
                case "after_sky" -> "tras el cielo";
                case "after_solid_blocks", "after_cutout_mipped_blocks_blocks", "after_cutout_blocks" -> "con el terreno";
                case "after_entities" -> "tras las entidades";
                case "after_block_entities" -> "tras los bloques con datos";
                case "after_translucent_blocks", "after_tripwire_blocks" -> "tras el agua y el cristal";
                case "after_particles" -> "tras las partículas";
                case "after_weather" -> "tras el clima";
                case "after_level" -> "al final del mundo (post-proceso)";
                default -> stage;
            };
            return mod + " · " + when;
        }
        boolean lodestone = key.startsWith("lodestone:");
        String location = key.substring(key.indexOf(':') + 1);
        int colon = location.indexOf(':');
        String namespace = colon > 0 ? location.substring(0, colon) : "minecraft";
        String path = colon > 0 ? location.substring(colon + 1) : location;
        path = path.replace("shaders/post/", "").replace(".json", "");
        String mod = "minecraft".equals(namespace) ? "Minecraft" : namespace;
        int index = ModResolver.byModId(namespace);
        if (index >= 0) {
            mod = ModResolver.name(index);
        }
        return mod + (lodestone ? " (con Lodestone)" : "") + " · efecto " + path;
    }

    // Por debajo de esto (RAM libre del PC), Windows ya va justo: empieza a comprimir memoria y a usar el disco como RAM
    private static final long PC_RAM_LOW = 1536L * 1048576L;

    // La RAM del PC entero (no solo la de Java): con mucha RAM dada a Minecraft y otros programas abiertos, Windows se queda sin memoria
    // y el juego da tirones aunque a Java le sobre
    private static void systemRam(StringBuilder r, Snapshot s) {
        double gb = 1073741824.0;
        if (s.processMax > 0) {
            // (memoria "comprometida": la que Windows le tiene apartada al juego. Incluye partes reservadas que no siempre están en la RAM
            // y, con gráficas integradas, la memoria de la gráfica: sirve para comparar sesiones, no para saber si cabe en el PC. Para eso
            // está la RAM libre del PC, más abajo)
            r.append("Minecraft entero (memoria apartada: Java + lo de fuera, como gráficos, sonido y el código de los mods): ")
                    .append(d(s.processMax / gb, 1)).append(" GB en el peor momento");
            if (s.outsideJavaMax > 0) {
                r.append(" · fuera de Java: ").append(d(s.outsideJavaMax / gb, 1)).append(" GB");
            }
            r.append('\n');
        }
        if (s.liveMin > 0) {
            r.append("Lo que Java dejó ocupado justo después de limpiar (lo mínimo): ").append(d(s.liveMin / gb, 1))
                    .append(" GB · es lo que el modpack necesita de verdad; lo demás de lo \"usado\" es basura esperando\n");
            // Cuánta memoria convendría darle a Java: lo vivo + un margen para la basura (con menos, limpia sin parar; con mucha más, se le
            // quita RAM a Windows sin ganar nada)
            if (s.heapMax > 0) {
                double need = s.liveMin / gb + 1.75;
                double has = s.heapMax / gb;
                r.append("  Memoria para Java (aprox.): lo ideal serían unos ").append(d(need, 1)).append(" GB; ahora tiene ").append(d(has, 1))
                        .append(" GB");
                if (has < need - 0.3) {
                    r.append(" → se queda corta: súbela si al PC le sobra RAM (mira la RAM libre del PC)");
                } else if (has > need + 1.5) {
                    r.append(" → le sobra: puedes bajarla a ").append(d(Math.ceil(need), 0)).append(" GB y dejar esa RAM a Windows");
                } else {
                    r.append(" → bien");
                }
                r.append('\n');
            }
        }
        if (s.sysTotal <= 0 || s.sysFreeMin < 0) {
            return;
        }
        if (s.session) {
            r.append("RAM del PC (todo Windows): ").append(d(s.sysFreeAvg / gb, 1)).append(" GB libres de media · en el peor momento: ")
                    .append(d(s.sysFreeMin / gb, 1)).append(" GB · total: ").append(d(s.sysTotal / gb, 1)).append(" GB\n");
        } else {
            r.append("RAM del PC (todo Windows): ").append(d(s.sysFreeMin / gb, 1)).append(" GB libres de ").append(d(s.sysTotal / gb, 1))
                    .append(" GB\n");
        }
        if (s.sysFreeMin < PC_RAM_LOW) {
            r.append("  OJO: Windows se quedó casi sin memoria libre. Entonces comprime memoria y usa el disco como RAM, y el juego da tirones\n")
                    .append("  aunque a Java le sobre. Cierra otros programas mientras juegas (navegador, editores, otros launchers) o, si no\n")
                    .append("  basta, dale a Minecraft algo menos de RAM: la suma de lo que das a Minecraft + unos 3 GB tiene que caber en el PC.\n");
        }
    }

    private static String pad(String s, int width) {
        if (s == null) {
            s = "";
        }
        if (s.length() >= width) {
            return s.substring(0, Math.max(0, width - 1)) + " ";
        }
        StringBuilder b = new StringBuilder(s);
        while (b.length() < width) {
            b.append(' ');
        }
        return b.toString();
    }

    private static String padLeft(String s, int width) {
        StringBuilder b = new StringBuilder();
        while (b.length() + s.length() < width) {
            b.append(' ');
        }
        return b.append(s).toString();
    }

    private static String kindText(ModRow row) {
        return switch (row.kind) {
            case ModResolver.KIND_LIBRARY -> " (librería" + (row.parent != null ? ", dentro de " + row.parent : "") + ")";
            case ModResolver.KIND_LIBRARY_MOD -> " (librería" + (row.parent != null ? ", dentro de " + row.parent : "") + ")";
            case ModResolver.KIND_VANILLA -> " (el juego base)";
            default -> row.parent != null ? " (dentro de " + row.parent + ")" : "";
        };
    }

    static String verdictText(Snapshot s) {
        return switch (s.verdict) {
            case WAITING -> "Todavía recogiendo datos.";
            case SMOOTH -> "Nada: el juego va fluido ahora mismo.";
            case LIMIT -> "Nada: vas al límite de FPS (" + n(s.verdictValue) + "). El juego va sobrado.";
            case GPU -> "La tarjeta gráfica (tarda " + n(s.gpuFrameMs) + " ms por fotograma). Prueba a bajar shaders, sombras o la distancia de renderizado.";
            case CPU -> "El procesador, en el hilo de dibujo" + (s.verdictMod.isEmpty() ? "" : " (sobre todo " + s.verdictMod + ")") + ".";
            case SERVER -> "El servidor (la simulación del mundo): va a " + d(s.tps, 1) + " TPS" + (s.tpsEstimated ? " (estimado)" : "")
                    + " (lo sano son 20)" + (s.server ? "; cada tick tarda " + n(s.msptAvg) + " ms (lo sano es menos de 50)" : "")
                    + (s.verdictMod.isEmpty() ? "" : "; lo que más pesa en el servidor: " + s.verdictMod) + ".";
            case MEMORY -> "La memoria: Java para el juego para limpiar basura (" + n(s.verdictValue) + " ms " + (s.session ? "en la sesión" : "en los últimos 10 s") + ")"
                    + (s.verdictMod.isEmpty() ? "" : "; quien más basura crea: " + s.verdictMod) + ".";
            case STUTTERS -> "Tirones de " + s.verdictMod + " (" + (int) s.verdictValue + " " + (s.session ? "en la sesión" : "en los últimos 10 s") + ").";
        };
    }

    public static String stutterCause(Stutter st, boolean comma) {
        if (st.cause() == Stutter.CAUSE_GC) {
            return "Recolector de basura " + Fmt.smart(st.gcMs(), comma) + " ms" + (st.gcName() != null ? " (" + st.gcName() + ")" : "");
        }
        if (st.cause() == Stutter.CAUSE_NO_SAMPLES) {
            return "Sin fotos: Java estaba parado (posible pausa del sistema)";
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < st.mods().length && i < 3; i++) {
            if (i > 0) {
                b.append(" · ");
            }
            b.append(ModResolver.name(st.mods()[i])).append(' ').append(Fmt.dec(st.pct()[i], 0, comma)).append(" %");
        }
        return b.toString();
    }

    private static String build(Snapshot s, String gameInfo) {
        StringBuilder r = new StringBuilder(32_000);
        String now = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date(s.wallMs));
        r.append("=============================================================\n");
        r.append(" COMFY'S MONITOR · INFORME DE RENDIMIENTO\n");
        r.append("=============================================================\n");
        r.append("Fecha: ").append(now).append('\n');
        if (s.session) {
            SimpleDateFormat clock = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT);
            r.append("Sesión: ").append(s.sessionType == Session.LIVE ? "en directo (botón REC)" : "automática").append(" · desde ")
                    .append(clock.format(new Date(s.startMs))).append(" hasta ").append(clock.format(new Date(s.endMs))).append(" (")
                    .append(duration(s.durationS)).append(") · ").append(s.complete ? "COMPLETA" : "INCOMPLETA (" + s.endReason + ")").append('\n');
            r.append("Gravedad: ").append(Severity.spanishName(s.severity)).append(" · ")
                    .append(severityReason(s.stuttersPerMin, s.worstStutter, s.low1, s.gcMs60, s.culprit, true)).append('\n');
        }
        r.append(gameInfo).append('\n');
        r.append("Java: ").append(System.getProperty("java.version")).append(" (").append(System.getProperty("java.vendor")).append(") · ")
                .append(System.getProperty("os.name")).append(" · ").append(s.cores).append(" núcleos\n");
        r.append("Mods instalados: ").append(s.modsInstalled).append(" · con actividad " + (s.session ? "en la sesión: " : "en el último minuto: ")).append(s.modsActive).append('\n');
        r.append("Muestreo: una foto cada ").append(s.intervalMs).append(" ms de los hilos de dibujo y servidor (").append(s.totalSamples)
                .append(" fotos en total). El monitor gasta ~").append(d(s.samplerCostPct, 2)).append(" % de un núcleo.\n\n");
        r.append("CÓMO LEERLO: cada pocos milisegundos se mira qué función se está ejecutando y de qué mod es. Si un mod sale en el 30 %\n");
        r.append("de las fotos del hilo de dibujo, se lleva más o menos el 30 % del tiempo de dibujar. Un TIRÓN es un fotograma mucho\n");
        r.append("más lento de lo normal (el juego se congela un instante): para cada uno se dice quién estaba trabajando en ese momento.\n\n");

        r.append(s.session ? "== RESUMEN (toda la sesión) ==\n" : "== RESUMEN (últimos 10 s) ==\n");
        r.append("FPS medios: ").append(n(s.fps)).append(" · 1 % bajo: ").append(n(s.low1)).append(" · fotograma normal (mediana): ")
                .append(n(s.medianMs)).append(" ms · el peor: ").append(n(s.worstMs)).append(" ms · tirones: ").append(s.session ? s.stutterCount : s.stutters10).append('\n');
        r.append("Límite de FPS: ").append(s.fpsLimit >= 260 ? "sin límite" : String.valueOf(s.fpsLimit)).append(Monitor.vsync ? " · sincronización vertical: SÍ" : "")
                .append('\n');
        r.append("CPU del proceso: ").append(s.processCpu < 0 ? "?" : n(s.processCpu) + " %").append(" del total · Java por dentro (recolector, compilador): ")
                .append(n(s.javaInternalPct)).append(" % de un núcleo (≈ ").append(d(s.javaInternalPct / 100.0, 1)).append(" núcleos)\n");
        r.append("RAM: ").append(Fmt.dec(s.heapUsed / 1073741824.0, 2, true)).append(" de ").append(Fmt.dec(s.heapMax / 1073741824.0, 2, true))
                .append(" GB · basura creada: ").append(n(s.allocMBs)).append(" MB/s\n");
        systemRam(r, s);
        r.append("Gráfica (GPU): ").append(s.gpuOk ? n(s.gpuFrameMs) + " ms por fotograma" : "sin datos (" + s.gpuStatus + ")")
                .append(" · CPU dibujando: ").append(n(s.cpuFrameMs)).append(" ms · el hilo de dibujo espera a la gráfica el ")
                .append(n(s.waitPct10)).append(" % del tiempo\n");
        if (s.server) {
            r.append("Servidor integrado: ").append(n(s.msptAvg)).append(" ms por tick de media (máx ").append(n(s.msptMax)).append(" ms) · ")
                    .append(n(s.tps)).append(" TPS · descansando el ").append(n(s.serverIdlePct10)).append(" % · " + (s.session ? "ticks lentos en la sesión: " : "ticks lentos en 60 s: "))
                    .append(s.tickSpikes60).append('\n');
        } else {
            r.append("Servidor integrado: no (multijugador o menú)\n");
        }
        if (s.tpsKnown) {
            r.append(s.tpsEstimated ? "TPS del servidor (estimado por la hora del mundo): " : "TPS del servidor: ").append(d(s.tps, 1))
                    .append(" de media (lo sano son 20) · el peor momento: ").append(d(s.tpsMin, 1)).append(" · ").append(s.tpsBelow15S)
                    .append(" s por debajo de 15\n");
        }
        r.append(s.session ? "\nVEREDICTO · lo que más frenó el juego en esta sesión: " : "\nVEREDICTO · lo que más frena tu juego ahora: ")
                .append(verdictText(s)).append("\n\n");

        // ---- Si la sesión acabó mal: el informe de error de Minecraft (si lo hay) y lo último que pasó
        if (s.interrupted) {
            r.append("== CIERRE INESPERADO ==\n");
            r.append("La sesión no acabó bien: ").append(s.endReason).append(".\n");
            if (s.crashFile != null) {
                r.append("Informe de error de Minecraft: ").append(s.crashFile).append('\n');
                r.append("  Ruta: ").append(s.crashPath).append('\n');
                if (s.crashDesc != null) {
                    r.append("  Description: ").append(s.crashDesc).append('\n');
                }
                if (s.crashLines != null && !s.crashLines.isEmpty()) {
                    r.append("  Primeras líneas del error:\n");
                    for (String line : s.crashLines.split("\n")) {
                        r.append("    ").append(line).append('\n');
                    }
                }
            } else {
                r.append("No hay informe de error de Minecraft de ese momento (¿se cerró de golpe o se congeló y hubo que matarlo?).\n");
            }
            r.append('\n');
        }
        if (s.lastSeconds != null && !s.lastSeconds.isEmpty() && s.interrupted) {
            r.append("== LO ÚLTIMO ANTES DEL CIERRE (últimos 30 s) ==\n").append(s.lastSeconds).append('\n');
        }

        r.append("== LOS MÁS SOSPECHOSOS (uso de CPU + tirones) ==\n");
        if (s.culprits.length == 0) {
            r.append("(ninguno todavía)\n");
        }
        for (int i = 0; i < s.culprits.length; i++) {
            ModRow m = s.culprits[i];
            r.append(padLeft(String.valueOf(i + 1), 2)).append(". ").append(m.name).append(kindText(m)).append(" · puntuación ")
                    .append(n(m.score)).append(" · dibujo ").append(n(m.render10)).append(" % · servidor ").append(n(m.server10))
                    .append(" % · culpable de ").append(m.stutterTop).append(" tirones, sale en ").append(m.stutterAny).append(" (")
                    .append(n(m.stutterMs)).append(" ms)\n");
        }
        r.append('\n');

        r.append("== MODS (por puntuación) ==\n");
        r.append(s.session ? "Dibujo y Servidor = % de las fotos de ese hilo en TODA la sesión (las dos columnas valen lo mismo). Tirones = veces que fue el principal culpable / veces que salió\n"
                : "Dibujo y Servidor = % de las fotos de ese hilo (10 s / 60 s). Tirones = veces que fue el principal culpable / veces que salió\n");
        r.append("/ ms que le tocan. Memoria = basura creada (solo con JFR).\n");
        r.append(pad("Mod", 34)).append(padLeft("Dib10s", 8)).append(padLeft("Dib60s", 8)).append(padLeft("Serv10s", 9)).append(padLeft("Serv60s", 9))
                .append(padLeft("Tirones", 18)).append(padLeft("Memoria", 12)).append('\n');
        int shown = 0;
        for (int i : s.sortScore) {
            ModRow m = s.mods[i];
            r.append(pad(m.name + kindText(m), 34)).append(padLeft(n(m.render10) + "%", 8)).append(padLeft(n(m.render60) + "%", 8))
                    .append(padLeft(n(m.server10) + "%", 9)).append(padLeft(n(m.server60) + "%", 9))
                    .append(padLeft(m.stutterTop + "/" + m.stutterAny + "/" + d(m.stutterMs, 0) + "ms", 18))
                    .append(padLeft(m.allocMBs > 0 ? n(m.allocMBs) + "MB/s" : "-", 12)).append('\n');
            if (shown < 20 && m.methods.length > 0) {
                for (Snapshot.MethodRow method : m.methods) {
                    r.append("      · ").append(pad(method.name(), 70)).append(padLeft(n(method.pct()) + " %", 8)).append('\n');
                }
            }
            shown++;
        }
        r.append('\n');

        r.append("== TIRONES (los últimos ").append(s.stutters.length).append(", del más nuevo al más viejo) ==\n");
        if (s.stutters.length == 0) {
            r.append("(ninguno)\n");
        }
        SimpleDateFormat hms = new SimpleDateFormat("HH:mm:ss", Locale.ROOT);
        for (Stutter st : s.stutters) {
            r.append('[').append(hms.format(new Date(st.wallMs()))).append("] ").append(padLeft(d(st.ms(), 0), 5)).append(" ms · ")
                    .append(st.thread() == FrameTimer.SERVER ? "servidor (tick)" : "dibujo (fotograma)").append(" · ").append(stutterCause(st, true));
            if (st.cause() != Stutter.CAUSE_GC && st.gcMs() > 0.5f) {
                r.append(" · con ").append(n(st.gcMs())).append(" ms de recolector");
            }
            if (st.topMethod() != null) {
                r.append(" · método: ").append(st.topMethod());
            }
            r.append(" · ").append(st.samples()).append(" fotos\n");
        }
        r.append('\n');

        r.append("== ENTIDADES (las más pesadas) ==\n");
        typeTable(r, s.entities);
        r.append("\n== BLOQUES CON DATOS (cofres, hornos, máquinas...) ==\n");
        typeTable(r, s.blockEntities);
        r.append("\n== ENTIDADES Y BLOQUES POR MOD ==\n");
        for (Snapshot.NamespaceRow ns : s.entityMods) {
            r.append(pad(ns.modName(), 34)).append(" dibujo ").append(padLeft(d(ns.renderMs(), 2), 6)).append(" ms/fotograma · lógica ")
                    .append(padLeft(d(ns.tickMs(), 2), 6)).append(" ms/tick · ").append(d(ns.count(), 0)).append(" a la vez\n");
        }
        r.append('\n');

        r.append("== MEMORIA ==\n");
        r.append("Usada: ").append(Fmt.dec(s.heapUsed / 1048576.0, 0, true)).append(" MB · reservada: ").append(Fmt.dec(s.heapCommitted / 1048576.0, 0, true))
                .append(" MB · máximo: ").append(Fmt.dec(s.heapMax / 1048576.0, 0, true)).append(" MB · basura creada: ").append(n(s.allocMBs))
                .append(" MB/s\n");
        systemRam(r, s);
        r.append(s.session ? "Pausas del recolector en la sesión: " : "Pausas del recolector en 60 s: ").append(s.gcCount60).append(" (").append(n(s.gcMs60)).append(" ms en total, la más larga ")
                .append(n(s.gcMax60)).append(" ms)\n");
        for (Snapshot.GcRow gc : s.gc) {
            r.append("  [").append(hms.format(new Date(gc.wallMs()))).append("] ").append(padLeft(n(gc.ms()), 5)).append(" ms · ").append(gc.name())
                    .append(" (").append(gc.cause()).append(')').append(gc.pause() ? "" : " · no para el juego").append('\n');
        }
        r.append("Memoria por mod (quién crea más basura, con JFR): ");
        if (!"on".equals(s.jfrStatus)) {
            r.append("no disponible (").append(s.jfrStatus).append(s.jfrError.isEmpty() ? "" : ": " + s.jfrError).append(")\n");
        } else {
            r.append('\n');
            for (Snapshot.AllocRow a : s.alloc) {
                r.append("  ").append(pad(a.name(), 34)).append(padLeft(n(a.mbs()), 8)).append(" MB/s\n");
            }
        }
        r.append('\n');

        r.append("== GRÁFICA Y PROCESADOR POR FASES (ms por fotograma) ==\n");
        r.append("(La gráfica NO se puede medir por mod, solo por fase: los mods que dibujan en una fase salen en esa fase.)\n");
        String[] names = { "Preparación", "Cielo", "Terreno (bloques)", "Entidades", "Bloques con datos", "Agua y cristal", "Partículas",
                "Nubes y clima", "Mano y post-proceso (shaders)", "Interfaz" };
        for (int i = 0; i < GpuTimer.PHASES; i++) {
            r.append("  ").append(pad(names[i], 32)).append(" GPU ").append(padLeft(s.gpuOk ? d(s.gpuPhase[i], 2) : "-", 6)).append(" · CPU ")
                    .append(padLeft(d(s.cpuPhase[i], 2), 6)).append('\n');
            if (i == GpuTimer.AFTER_LEVEL) {
                postBreakdown(r, s);
            }
        }
        r.append("  ").append(pad("Ticks del cliente", 32)).append("          CPU ").append(padLeft(d(s.cpuTickMs, 2), 6)).append('\n');
        if (s.spanNames.length > 0) {
            // Lo que sí se puede medir por separado: los efectos de pantalla (con su mod), la mano, las nubes y la lluvia/nieve
            r.append("Efectos medidos uno a uno (ms de gráfica por fotograma; están DENTRO de las fases de arriba):\n");
            for (int i = 0; i < s.spanNames.length; i++) {
                r.append("  ").append(pad(spanLabel(s.spanNames[i]), 62)).append(" GPU ").append(padLeft(d(s.spanMs[i], 2), 6)).append('\n');
            }
        }
        r.append('\n');

        r.append("== HILOS (CPU en el último segundo; 100 % = un núcleo) ==\n");
        for (Snapshot.ThreadRow t : s.threads) {
            r.append("  ").append(pad(t.label() + (t.threads() > 1 ? " ×" + t.threads() : ""), 40)).append(pad(t.modName(), 26))
                    .append(padLeft(n(t.cpuPct()) + " %", 8)).append(padLeft(n(t.allocMBs()) + " MB/s", 12)).append('\n');
        }
        r.append('\n');

        r.append("== LÍMITES (para ser honestos) ==\n");
        r.append("- El reparto por mod es por fotos: es muy fiable para lo que dura mucho, y aproximado para lo que dura poco.\n");
        r.append("- Si un mod cambia el código de Minecraft sin dejar rastro (@Overwrite), su trabajo sale como 'Minecraft'.\n");
        r.append("- La gráfica se mide por fases. Por mod solo se separan los efectos de pantalla (los de Minecraft, Veil y Lodestone), la\n")
                .append("  mano, las nubes y la lluvia/nieve; lo demás que dibuja cada mod queda dentro de su fase.\n");
        r.append("- La RAM que 'guarda' cada mod no se puede medir; solo la basura que crea (con JFR), que es lo que causa pausas.\n");
        r.append("- 'Esperando a la gráfica' = el procesador ya acabó y espera a la tarjeta gráfica (o al límite de FPS / sincronización).\n");
        return r.toString();
    }

    // Los trozos de "Mano y post-proceso" (ver GpuTimer.POST_SUB_IDS)
    private static final String[] POST_NAMES = { "1 Oyentes del evento AFTER_LEVEL (mods)", "2 La mano y el final de renderLevel",
            "3 Captura de pantalla (tras renderLevel)", "4 Contornos de 'brillo' (doEntityOutline)", "5 Efecto de cámara (postEffect)",
            "6 De ahí a la interfaz (bindWrite, limpiar...)" };
    private static final String[] POST_MARK_NAMES = { "fin de los oyentes de AFTER_LEVEL", "fin de renderLevel", "antes de doEntityOutline",
            "después de doEntityOutline", "antes de bindWrite" };

    // EL DESGLOSE DE "MANO Y POST-PROCESO": cada trozo con su gráfica y su procesador, los efectos medidos que caen dentro (y lo que queda
    // "sin dueño") y los mods que tienen parches en ese sitio, para saber a quién mirar
    private static void postBreakdown(StringBuilder r, Snapshot s) {
        float phase = s.gpuPhase[GpuTimer.AFTER_LEVEL];
        if (s.postSeen == 0) {
            r.append("      (sin desglose: las marcas de este trozo no llegaron, o el informe es de una versión anterior del monitor)\n");
            return;
        }
        r.append("      Desglose (de AFTER_LEVEL a la interfaz; la suma de los trozos es la línea de arriba):\n");
        float sum = 0;
        float ownerless = 0;
        for (int i = 0; i < GpuTimer.POST_SUBS; i++) {
            float gpu = s.postGpu[i];
            sum += gpu;
            r.append("      ").append(pad(POST_NAMES[i], 48)).append(" GPU ").append(padLeft(s.gpuOk ? d(gpu, 2) : "-", 6)).append(" · CPU ")
                    .append(padLeft(d(s.postCpu[i], 2), 6)).append('\n');
            // Los efectos cronometrados que se dibujaron en este trozo
            float measured = 0;
            StringBuilder inside = new StringBuilder();
            for (int k = 0; k < s.spanNames.length && k < s.spanZone.length; k++) {
                if (s.spanZone[k] == GpuTimer.ZONE_POST + i) {
                    measured += s.spanMs[k];
                    inside.append(inside.length() > 0 ? " · " : "").append(spanLabel(s.spanNames[k])).append(' ').append(d(s.spanMs[k], 2));
                }
            }
            if (inside.length() > 0) {
                r.append("          medido dentro: ").append(inside).append('\n');
            }
            if (s.gpuOk && gpu >= 0.05f) {
                float rest = Math.max(0, gpu - measured);
                ownerless += rest;
                r.append("          sin dueño (nadie lo cronometra): ").append(d(rest, 2)).append(" ms\n");
            }
            String mods = s.postMods[i];
            r.append("          parches de mods aquí: ").append(mods == null || mods.isEmpty() ? "ninguno encontrado" : mods).append('\n');
            if (i == 0) {
                r.append("          (y todos los mods que escuchan RenderLevelStageEvent: los que trabajan aquí salen arriba como 'al final del mundo')\n");
            }
        }
        if (s.gpuOk) {
            r.append("      Suma de los trozos: ").append(d(sum, 2)).append(" de ").append(d(phase, 2)).append(" ms · resto sin explicar: ")
                    .append(d(Math.max(0, phase - sum), 2)).append(" ms (fotogramas sin desglose)\n");
            r.append("      Sin dueño en total: ").append(d(ownerless, 2))
                    .append(" ms (trabajo de la gráfica que ningún cronómetro atribuye: mira los parches de ese trozo)\n");
        }
        for (int m = GpuTimer.POST_LISTENERS_END; m <= GpuTimer.POST_EFFECT_END; m++) {
            if ((s.postSeen & (1 << m)) == 0) {
                r.append("      (la marca '").append(POST_MARK_NAMES[m - GpuTimer.POST_LISTENERS_END])
                        .append("' no llegó nunca: otro mod cambió ese sitio; su rato va en el trozo de antes)\n");
            }
        }
        if (s.postUnsorted != null && !s.postUnsorted.isEmpty()) {
            r.append("      Parches en GameRenderer.render/renderLevel sin sitio claro (pueden caer en cualquier trozo): ").append(s.postUnsorted)
                    .append('\n');
        }
        if (s.postSync) {
            r.append("      MODO DIAGNÓSTICO (glFinish) ENCENDIDO: cada trozo lleva solo su trabajo. Esperó ").append(d(s.postSyncWaitMs, 2))
                    .append(" ms por fotograma\n      (esa espera va en la CPU del trozo de antes) y los FPS de esta sesión son más bajos de lo normal.\n");
        } else {
            r.append("      Aviso: en gráficas AMD e integradas la marca de tiempo puede \"arrastrar\" trabajo de fases anteriores (el terreno)\n")
                    .append("      hasta el primer trozo. Para separarlo de verdad: opción gpuSyncDiagnostic = true (baja los FPS) y otra sesión.\n");
        }
    }

    private static void typeTable(StringBuilder r, TypeRow[] rows) {
        if (rows.length == 0) {
            r.append("(ninguna)\n");
            return;
        }
        r.append(pad("Tipo", 42)).append(pad("Mod", 24)).append(padLeft("Cant.", 7)).append(padLeft("Dibujo ms", 11)).append(padLeft("Lógica ms", 11))
                .append('\n');
        for (TypeRow t : rows) {
            r.append(pad(t.id, 42)).append(pad(t.modName, 24)).append(padLeft(d(Math.max(t.renderCount, t.tickCount), 0), 7))
                    .append(padLeft(d(t.renderMs, 3), 11)).append(padLeft(d(t.tickMs, 3) + (t.clientTick ? "c" : ""), 11)).append('\n');
        }
    }
}
