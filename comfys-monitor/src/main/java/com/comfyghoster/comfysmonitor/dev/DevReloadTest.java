package com.comfyghoster.comfysmonitor.dev;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import com.comfyghoster.comfysmonitor.core.Monitor;
import com.comfyghoster.comfysmonitor.core.ReloadMemory;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfysmonitor-recarga.txt. Prueba el INFORME DE MEMORIA DE LAS RECARGAS:
// 1. en la pantalla de título mira que exista el informe de la recarga del arranque
// 2. fuerza una recarga de recursos (como F3+T) con el aviso de "casi sin memoria" bajado al 1 % (para que salte seguro)
// 3. espera a que acabe, copia al registro el principio del informe ("[DevReloadTest]") y cierra el juego
public final class DevReloadTest {
    private static final String MARKER = "comfysmonitor-recarga.txt";
    private static int ticks = -1;
    private static String before;

    private DevReloadTest() {
    }

    public static void init() {
        if (!FMLEnvironment.production) {
            NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            if (mc.screen instanceof TitleScreen && mc.getOverlay() == null && new File(mc.gameDirectory, MARKER).exists()) {
                ticks = 0;
            }
            return;
        }
        ticks++;
        if (ticks == 40) {
            before = ReloadMemory.lastPath;
            log("informe de la recarga del arranque: {}", before);
            ReloadMemory.warnFraction = 0.01;
            log("forzando una recarga de recursos (como F3+T)");
            mc.reloadResourcePacks();
        }
        if (ticks > 40 && ReloadMemory.lastPath != null && !ReloadMemory.lastPath.equals(before)) {
            ReloadMemory.warnFraction = 0.90;
            String path = ReloadMemory.lastPath;
            before = path;
            try {
                List<String> lines = Files.readAllLines(new File(path).toPath(), StandardCharsets.UTF_8);
                log("informe nuevo: {} ({} líneas)", path, lines.size());
                for (int i = 0; i < Math.min(70, lines.size()); i++) {
                    log("| {}", lines.get(i));
                }
                int timeline = lines.indexOf("== REGISTRO EN VIVO (una línea por segundo) ==");
                for (int i = Math.max(0, timeline); i >= 0 && i < lines.size(); i++) {
                    log("| {}", lines.get(i));
                }
            } catch (Throwable t) {
                log("no se pudo leer el informe: {}", t.toString());
            }
            log("fin de la prueba");
            ticks = -1000000;
            mc.stop();
        }
        if (ticks == 40 + 20 * 120) {
            log("¡la recarga no terminó en 2 minutos!");
            mc.stop();
        }
    }

    private static void log(String text, Object... args) {
        Monitor.LOG.info("[DevReloadTest] " + text, args);
    }
}
