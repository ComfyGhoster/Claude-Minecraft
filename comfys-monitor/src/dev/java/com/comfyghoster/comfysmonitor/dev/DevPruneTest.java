package com.comfyghoster.comfysmonitor.dev;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import com.comfyghoster.comfysmonitor.core.History;
import com.comfyghoster.comfysmonitor.core.Monitor;

// Herramienta de desarrollo: el TOPE del histórico, con archivos de mentira en una carpeta temporal (no toca los informes de verdad). Al
// arrancar con el archivo run/comfysmonitor-tope.txt: 110 sesiones, la más vieja con estrella; tienen que quedar 100 + 1
final class DevPruneTest {
    private DevPruneTest() {
    }

    static void init() {
        if (!new File("comfysmonitor-tope.txt").exists()) {
            return;
        }
        try {
            Path game = Files.createTempDirectory("monitor-tope");
            Path dir = Files.createDirectories(game.resolve("comfysmonitor"));
            for (int i = 0; i < 110; i++) {
                for (String ext : new String[] { ".json", ".txt" }) {
                    Path f = Files.writeString(dir.resolve("sesion-" + i + ext), "{}");
                    f.toFile().setLastModified(1_700_000_000_000L + i * 60_000L);
                }
            }
            Files.writeString(dir.resolve("sesion-0-parcial.json"), "{}");
            boolean kept = History.toggleKept(game.toFile(), "sesion-0");
            History.prune(game.toFile());
            long json = Files.list(dir).filter(p -> p.toString().endsWith(".json")).count();
            Monitor.LOG.info("[DevPruneTest] estrella={} | json={} (101 + el parcial = 102) | conservada={} | borrada la 1={} | queda la 10={} y la 109={}", kept,
                    json, Files.exists(dir.resolve("sesion-0.txt")), !Files.exists(dir.resolve("sesion-1.txt")),
                    Files.exists(dir.resolve("sesion-10.txt")), Files.exists(dir.resolve("sesion-109.json")));
        } catch (Exception e) {
            Monitor.LOG.error("[DevPruneTest]", e);
        }
    }
}
