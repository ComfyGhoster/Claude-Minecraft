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
