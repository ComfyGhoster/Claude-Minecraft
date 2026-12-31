package com.comfyghoster.comfyshud.client.settings;

import java.io.File;

import com.comfyghoster.comfyshud.ComfysHud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO funciona al lanzar el juego desde el proyecto (runClient) y si existe run/comfyshud-ajustes.txt.
// Abre la pantalla de ajustes en el menú principal y saca capturas: abriéndose, Animaciones y Combate en modo claro, el cambio de pestaña,
// la transición a modo noche, Combate y Movimientos en modo noche, una búsqueda y Animaciones con "Saltos" apagado (y lo deja como estaba). Capturas en run/screenshots/comfyshud-ajustes-*.png
public final class DevSettingsShot {
    private static int ticks = -1;
    private static SettingsScreen screen;
    private static boolean wasDark;

    private DevSettingsShot() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            boolean menu = mc.screen instanceof TitleScreen
                    || (mc.screen != null && mc.screen.getClass().getSimpleName().equals("StoryTitleScreen"));
            // (esperando a que acabe la pantalla de carga: mientras, el menú ya existe detrás)
            if (menu && mc.getOverlay() == null && new File(mc.gameDirectory, "comfyshud-ajustes.txt").exists()) {
                ticks = 0;
                screen = new SettingsScreen(mc.screen);
                mc.setScreen(screen);
            }
            return;
        }
        int t = ++ticks;
        switch (t) {
            case 2 -> {
                // (empieza en modo claro; al final se deja como estaba)
                wasDark = com.comfyghoster.comfyshud.Config.SETTINGS_DARK_MODE.get();
                com.comfyghoster.comfyshud.Config.SETTINGS_DARK_MODE.set(false);
            }
            case 3 -> shot(mc, "abriendo");
            case 20 -> shot(mc, "animaciones");
            case 22 -> screen.devSelect("comfyshud");
            case 24 -> shot(mc, "cambio-pestana");
            case 30 -> shot(mc, "combate");
            case 31 -> com.comfyghoster.comfyshud.Config.SETTINGS_DARK_MODE.set(true);
            case 33 -> shot(mc, "transicion");
            case 38 -> shot(mc, "noche-combate");
            case 39 -> screen.devScroll(120);
            case 46 -> shot(mc, "noche-movimientos");
            case 47 -> screen.devSearch("salto");
            case 54 -> shot(mc, "noche-busqueda");
            case 56 -> {
                screen.devSearch("");
                screen.devSelect("animations");
                ConfigAccess.Entry jumps = ConfigAccess.find("comfysmovements", "jumpAnimations");
                if (jumps != null) {
                    ConfigAccess.set(jumps, Boolean.FALSE);
                    ConfigAccess.saveAll();
                }
            }
            case 64 -> {
                shot(mc, "noche-saltos-apagado");
                ConfigAccess.Entry jumps = ConfigAccess.find("comfysmovements", "jumpAnimations");
                ComfysHud.LOGGER.info("[DevSettingsShot] jumpAnimations guardado = {}", jumps == null ? "?" : ConfigAccess.get(jumps));
                if (jumps != null) {
                    ConfigAccess.set(jumps, Boolean.TRUE);
                    ConfigAccess.saveAll();
                }
            }
            // El interruptor para desactivar un mod entero (con el .jar de Melodies en run/mods) y la pestaña de uno desactivado
            case 66 -> screen.devSelect("comfysmelodies");
            case 72 -> shot(mc, "mod-activado");
            case 73 -> ModToggle.set("comfysmelodies", false);
            case 80 -> shot(mc, "mod-apagado");
            case 81 -> {
                ModToggle.set("comfysmelodies", true);
                screen.devSelect("comfysquietchat");
            }
            case 88 -> shot(mc, "mod-desactivado");
            case 90 -> com.comfyghoster.comfyshud.Config.SETTINGS_DARK_MODE.set(wasDark);
            case 94 -> mc.stop();
            default -> {
            }
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyshud-ajustes-" + name + ".png", mc.getMainRenderTarget(),
                message -> ComfysHud.LOGGER.info("[DevSettingsShot] {}", message.getString()));
    }
}
