package com.comfyghoster.comfysmonitor.core;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// El HISTÓRICO de sesiones guardadas (los .json de <carpeta del juego>/comfysmonitor/).
// Todo lo que toca el disco va en un hilo aparte (leer cientos de archivos en el hilo de dibujo congelaría el juego). De cada archivo
// solo se guarda su resumen, y en un caché: si el archivo no ha cambiado, no se vuelve a leer.
// La pantalla solo lee "entries" (una lista que no cambia: cuando hay datos nuevos se publica otra)
public final class History {
    public static volatile List<SessionJson.Summary> entries = List.of();
    public static volatile boolean loading;
    public static volatile long version;
    private static volatile boolean dirty = true;
    // nombre del archivo -> {fecha de modificación, resumen}
    private static final Map<String, Object[]> CACHE = new HashMap<>();

    // Una sesión abierta (cargada entera en el hilo aparte)
    public static volatile Snapshot opened;
    public static volatile String openedBase;
    public static volatile boolean opening;

    private History() {
    }

    // Hay sesiones nuevas (o borradas): la próxima vez que se mire el histórico, se vuelve a leer la carpeta
    public static void markDirty() {
        dirty = true;
    }

    public static void refreshAsync(File gameDir, boolean force) {
        if (loading || (!dirty && !force)) {
            return;
        }
        loading = true;
        dirty = false;
        Thread t = new Thread(() -> {
            try {
                entries = load(ReportWriter.folder(gameDir));
                version++;
            } catch (Throwable e) {
                Monitor.LOG.warn("[Comfy's Monitor] No se pudo leer el histórico: {}", e.toString());
            } finally {
                loading = false;
            }
        }, "Comfy's Monitor history");
        t.setDaemon(true);
        t.start();
    }

    private static List<SessionJson.Summary> load(File dir) {
        // (los "-parcial" son sesiones que todavía se están grabando, o que se recuperan al abrir el juego: no se listan)
        File[] files = dir.listFiles((d, name) -> name.startsWith("sesion-") && name.endsWith(".json") && !name.endsWith("-parcial.json"));
        List<SessionJson.Summary> list = new ArrayList<>();
        if (files == null) {
            return list;
        }
        synchronized (CACHE) {
            Map<String, Object[]> seen = new HashMap<>();
            for (File f : files) {
                Object[] cached = CACHE.get(f.getName());
                SessionJson.Summary summary;
                if (cached != null && (long) cached[0] == f.lastModified()) {
                    summary = (SessionJson.Summary) cached[1];
                } else {
                    summary = SessionJson.readSummary(f);
                }
                if (summary != null) {
                    list.add(summary);
                    seen.put(f.getName(), new Object[] { f.lastModified(), summary });
                }
            }
            CACHE.clear();
            CACHE.putAll(seen);
        }
        list.sort((a, b) -> Long.compare(b.startMs(), a.startMs()));
        return List.copyOf(list);
    }

    // ---- El tope: se guardan las MAX_SESSIONS últimas y, aparte, todas las CONSERVADAS (la estrella de cada fila)

    public static final int MAX_SESSIONS = 100;
    private static final String KEPT_FILE = "conservadas.txt";
    // Los nombres de las conservadas (uno por línea en comfysmonitor/conservadas.txt); null = aún no se ha leído
    private static java.util.Set<String> kept;

    private static java.util.Set<String> kept(File gameDir) throws java.io.IOException {
        synchronized (CACHE) {
            if (kept == null) {
                File file = new File(ReportWriter.folder(gameDir), KEPT_FILE);
                java.util.Set<String> read = new java.util.TreeSet<>();
                if (file.exists()) {
                    for (String line : java.nio.file.Files.readAllLines(file.toPath())) {
                        if (!line.isBlank()) {
                            read.add(line.trim());
                        }
                    }
                }
                kept = read;
            }
            return kept;
        }
    }

    public static boolean isKept(File gameDir, String base) {
        synchronized (CACHE) {
            try {
                return kept(gameDir).contains(base);
            } catch (java.io.IOException e) {
                return false;
            }
        }
    }

    // Pone o quita la estrella. Devuelve si se queda conservada
    public static boolean toggleKept(File gameDir, String base) {
        synchronized (CACHE) {
            try {
                java.util.Set<String> next = new java.util.TreeSet<>(kept(gameDir));
                if (!next.remove(base)) {
                    next.add(base);
                }
                SafeFiles.write(new File(ReportWriter.folder(gameDir), KEPT_FILE), String.join("\n", next) + "\n");
                kept = next;
                return next.contains(base);
            } catch (java.io.IOException e) {
                Monitor.LOG.warn("[Comfy's Monitor] No se pudo guardar la estrella: {}", e.toString());
                return isKept(gameDir, base);
            }
        }
    }

    // Tras guardar una sesión: borra las más viejas que pasen del tope. Si no se puede leer cuáles están conservadas, no borra nada
    public static void prune(File gameDir) {
        synchronized (CACHE) {
            try {
                java.util.Set<String> keep = kept(gameDir);
                File[] files = ReportWriter.folder(gameDir).listFiles((d, name) -> name.startsWith("sesion-") && name.endsWith(".json")
                        && !name.endsWith("-parcial.json") && !keep.contains(name.substring(0, name.length() - 5)));
                if (files == null || files.length <= MAX_SESSIONS) {
                    return;
                }
                java.util.Map<File, Long> dates = new HashMap<>();
                for (File f : files) {
                    dates.put(f, f.lastModified());
                }
                java.util.Arrays.sort(files, (a, b) -> Long.compare(dates.get(b), dates.get(a)));
                for (int i = MAX_SESSIONS; i < files.length; i++) {
                    String name = files[i].getName();
                    File txt = new File(files[i].getParentFile(), name.substring(0, name.length() - 5) + ".txt");
                    if (files[i].delete() && txt.exists() && !txt.delete()) {
                        Monitor.LOG.warn("[Comfy's Monitor] No se pudo borrar {}", txt.getName());
                    }
                }
                Monitor.LOG.info("[Comfy's Monitor] Histórico: borradas las {} sesiones más viejas (se guardan {})", files.length - MAX_SESSIONS,
                        MAX_SESSIONS);
                dirty = true;
            } catch (java.io.IOException | RuntimeException e) {
                Monitor.LOG.warn("[Comfy's Monitor] No se pudo recortar el histórico: {}", e.toString());
            }
        }
    }

    // Borra sesiones (su .json y su .txt) y vuelve a leer la lista
    public static void deleteAsync(List<SessionJson.Summary> toDelete, File gameDir, Runnable done) {
        Thread t = new Thread(() -> {
            int deleted = 0;
            for (SessionJson.Summary s : toDelete) {
                try {
                    boolean a = s.json().delete();
                    boolean b = !s.txt().exists() || s.txt().delete();
                    if (a && b) {
                        deleted++;
                    }
                } catch (Throwable e) {
                    Monitor.LOG.warn("[Comfy's Monitor] No se pudo borrar {}: {}", s.base(), e.toString());
                }
            }
            Monitor.LOG.info("[Comfy's Monitor] Histórico: {} sesiones borradas", deleted);
            dirty = true;
            while (loading) {
                java.util.concurrent.locks.LockSupport.parkNanos(5_000_000L);
            }
            refreshAsync(gameDir, true);
            if (done != null) {
                done.run();
            }
        }, "Comfy's Monitor history delete");
        t.setDaemon(true);
        t.start();
    }

    // Abre una sesión guardada (la lee entera) en el hilo aparte; cuando está, queda en "opened"
    public static void openAsync(SessionJson.Summary summary) {
        if (opening) {
            return;
        }
        opening = true;
        Thread t = new Thread(() -> {
            try {
                Snapshot s = SessionJson.readFull(summary.json());
                if (s != null) {
                    openedBase = summary.base();
                    opened = s;
                }
            } finally {
                opening = false;
            }
        }, "Comfy's Monitor history open");
        t.setDaemon(true);
        t.start();
    }
}
