package com.comfyghoster.comfysmodmenu.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.comfyghoster.comfysmodmenu.ComfysModMenu;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.gui.LoadingErrorScreen;
import net.neoforged.neoforge.event.GameShuttingDownEvent;

// HASTA DÓNDE LLEGA LA PARTIDA, para CrashNotice: el menú principal, un minuto dentro de un mundo, y un cierre normal. Solo se apunta si hay
// cambios de mods por confirmar
@EventBusSubscriber(modid = ComfysModMenu.MODID, value = Dist.CLIENT)
final class SessionMarks {
    private static final int PLAYED_TICKS = 20 * 60;
    private static final boolean WATCHING = Files.exists(Helpers.folder().resolve("changes.txt"));
    private static boolean menu;
    private static int played;

    private SessionMarks() {
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        if (!WATCHING) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        // (cualquier pantalla vale: otros mods cambian el menú principal. La de errores de carga de NeoForge, no)
        if (!menu && mc.getOverlay() == null && mc.screen != null && !(mc.screen instanceof LoadingErrorScreen)) {
            menu = true;
            mark("session-menu");
        }
        if (mc.level != null && ++played == PLAYED_TICKS) {
            mark("session-played");
        }
    }

    @SubscribeEvent
    static void onClose(GameShuttingDownEvent event) {
        if (WATCHING) {
            mark("session-clean");
        }
    }

    private static void mark(String name) {
        try {
            Path file = Helpers.folder().resolve(name);
            if (!Files.exists(file)) {
                Files.createFile(file);
            }
        } catch (IOException e) {
            ComfysModMenu.LOGGER.debug("Comfy's Mod Menu: could not write {}", name, e);
        }
    }
}
