package com.comfyghoster.comfysmonitor.core;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

// Sesiones que acabaron MAL: el juego tuvo un crash, se cerró de golpe o se congeló y hubo que matarlo.
// - link(): busca en <carpeta del juego>/crash-reports/ un informe de error de Minecraft de esa hora y lo enlaza (nombre, ruta, su línea
//   "Description:" y las primeras líneas del error), para que el informe de la sesión diga qué pasó
// - recover(): al abrir el juego, los guardados de seguridad ("-parcial") que se quedaron sin terminar se pasan al histórico, marcados
//   como interrumpidos (si Java se cierra de golpe, ni siquiera le da tiempo a avisar)
public final class CrashReports {
    private CrashReports() {
    }

    // El informe de error más nuevo entre "fromMs" y "toMs" (o null)
    static File find(File gameDir, long fromMs, long toMs) {
        File[] files = new File(gameDir, "crash-reports").listFiles((d, n) -> n.startsWith("crash-") && n.endsWith(".txt"));
        if (files == null) {
            return null;
        }
        File best = null;
        for (File f : files) {
            long t = f.lastModified();
            if (t >= fromMs && t <= toMs && (best == null || t > best.lastModified())) {
                best = f;
            }
        }
        return best;
    }

    // Enlaza un informe de error con la sesión (si lo hay en ese rato)
    static void link(Snapshot snap, File gameDir, long fromMs, long toMs) {
        try {
            File crash = find(gameDir, fromMs, toMs);
            if (crash == null) {
                return;
            }
            snap.crashFile = crash.getName();
            // (desde la carpeta del juego: la ruta entera lleva el nombre de usuario del sistema)
            snap.crashPath = Privacy.relative(crash, gameDir);
            List<String> lines = Files.readAllLines(crash.toPath(), StandardCharsets.UTF_8);
            StringBuilder stack = new StringBuilder();
            boolean afterDescription = false;
            int kept = 0;
            for (String line : lines) {
                if (line.startsWith("Description:")) {
                    snap.crashDesc = Privacy.clean(line.substring("Description:".length()).trim());
                    afterDescription = true;
                    continue;
                }
                if (!afterDescription) {
                    continue;
                }
                if (line.isBlank()) {
                    if (kept > 0) {
                        break;
                    }
                    continue;
                }
                // El error y sus primeras líneas ("at ...")
                stack.append(Privacy.clean(line.replace('\t', ' '))).append('\n');
                if (++kept >= 12) {
                    break;
                }
            }
            snap.crashLines = stack.toString();
        } catch (Throwable ignored) {
            // (si no se puede leer, se queda sin enlazar)
        }
    }

    // Al abrir el juego: los "-parcial" que quedaron de la vez anterior pasan al histórico como sesiones interrumpidas
    static void recover(File gameDir) {
        try {
            File dir = ReportWriter.folder(gameDir);
            File[] partials = dir.listFiles((d, n) -> n.startsWith("sesion-") && n.endsWith("-parcial.json"));
            if (partials == null) {
                return;
            }
            for (File partial : partials) {
                try {
                    recoverOne(partial, dir, gameDir);
                } catch (Throwable t) {
                    Monitor.LOG.warn("[Comfy's Monitor] No se pudo recuperar {}: {}", partial.getName(), t.toString());
                }
            }
            History.markDirty();
        } catch (Throwable t) {
            Monitor.LOG.warn("[Comfy's Monitor] No se pudieron recuperar las sesiones interrumpidas: {}", t.toString());
        }
    }

    // Una sesión a medias: se lee su último guardado de seguridad y se guarda como sesión "interrumpida"
    private static void recoverOne(File partial, File dir, File gameDir) throws java.io.IOException {
        String base = partial.getName().substring(0, partial.getName().length() - "-parcial.json".length());
        if (new File(dir, base + ".json").exists()) {
            // (ya se guardó bien: el parcial sobraba)
            ReportWriter.deletePartial(gameDir, base);
            return;
        }
        Snapshot snap = SessionJson.readFull(partial);
        if (snap == null) {
            // (ilegible: se aparta con otro nombre, para no volver a intentarlo en cada arranque)
            if (partial.renameTo(new File(dir, base + "-parcial.json.ilegible"))) {
                Monitor.LOG.warn("[Comfy's Monitor] El guardado de seguridad {} estaba dañado: se ha apartado", partial.getName());
            }
            return;
        }
        snap.past = false;
        snap.complete = false;
        snap.interrupted = true;
        snap.fileBase = base;
        snap.endReason = "interrumpida (el juego se cerró de golpe o se congeló)";
        // (un informe de error de Minecraft de ese rato, hasta 3 minutos después del último guardado)
        link(snap, gameDir, snap.startMs - 5_000L, snap.endMs + 180_000L);
        if (snap.crashFile != null) {
            snap.endReason = "interrumpida por un cierre inesperado (crash)";
        }
        if (snap.lastSeconds != null && !snap.lastSeconds.isEmpty()) {
            snap.lastSeconds = "(lo último que se guardó: hasta 30 s antes del cierre)\n" + snap.lastSeconds;
        }
        Severity.apply(snap);
        ReportWriter.writeSession(snap, gameDir, snap.gameInfo == null ? "Minecraft 1.21.1" : snap.gameInfo);
        ReportWriter.deletePartial(gameDir, base);
        Monitor.LOG.info("[Comfy's Monitor] Recuperada una sesión interrumpida: {} (informe de error: {})", base, snap.crashFile);
    }
}
