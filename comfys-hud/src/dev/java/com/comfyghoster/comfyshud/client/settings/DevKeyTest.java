package com.comfyghoster.comfyshud.client.settings;

import java.io.File;

import com.comfyghoster.comfyshud.ComfysHud;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y el archivo run/comfyshud-tecla.txt. Abre el mundo comfyshud-test, pulsa la tecla de
// los ajustes (como si la pulsaras tú), comprueba que se abre la pantalla de ajustes, la cierra y lo repite. Resultados en el log
// ([DevKeyTest]) y captura en run/screenshots/comfyshud-tecla.png
public final class DevKeyTest {
    private static int ticks = -1;

    private DevKeyTest() {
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
            if (menu && mc.getOverlay() == null && new File(mc.gameDirectory, "comfyshud-tecla.txt").exists()) {
                ticks = 0;
                mc.createWorldOpenFlows().openWorld("comfyshud-test", () -> mc.setScreen(new TitleScreen()));
            }
            return;
        }
        if (mc.player == null || mc.level == null) {
            return;
        }
        int t = ++ticks;
        mc.options.pauseOnLostFocus = false;
        switch (t) {
            case 40 -> {
                if (mc.screen != null) {
                    mc.setScreen(null);
                }
            }
            case 50 -> {
                ComfysHud.LOGGER.info("[DevKeyTest] tecla: {} (por defecto: {})", SettingsKey.OPEN.getTranslatedKeyMessage().getString(),
                        SettingsKey.OPEN.getDefaultKey().getDisplayName().getString());
                KeyMapping.click(SettingsKey.OPEN.getKey());
            }
            case 55 -> ComfysHud.LOGGER.info("[DevKeyTest] 1ª pulsación -> pantalla abierta: {}", describe(mc));
            // Cambia de pestaña y baja un poco: al volver a abrir tiene que estar igual
            case 60 -> {
                if (mc.screen instanceof SettingsScreen s) {
                    s.devSelect("comfyshud");
                }
            }
            case 64 -> {
                if (mc.screen instanceof SettingsScreen s) {
                    s.devScroll(90);
                }
            }
            case 76 -> {
                if (mc.screen instanceof SettingsScreen s) {
                    ComfysHud.LOGGER.info("[DevKeyTest] antes de cerrar: {}", s.devState());
                }
            }
            case 70 -> Screenshot.grab(mc.gameDirectory, "comfyshud-tecla.png", mc.getMainRenderTarget(),
                    message -> ComfysHud.LOGGER.info("[DevKeyTest] {}", message.getString()));
            case 80 -> mc.screen.onClose();
            case 100 -> {
                ComfysHud.LOGGER.info("[DevKeyTest] tras cerrar -> pantalla: {}", describe(mc));
                KeyMapping.click(SettingsKey.OPEN.getKey());
            }
            case 105 -> ComfysHud.LOGGER.info("[DevKeyTest] 2ª pulsación -> pantalla abierta: {} {}", describe(mc),
                    mc.screen instanceof SettingsScreen s ? s.devState() : "");
            // La pantalla de ajustes con distintas escalas de interfaz: tiene que caber entera (encogida en proporción), sin apretujarse
            case 108, 116, 124 -> {
                int scale = t == 108 ? 2 : t == 116 ? 3 : 4;
                mc.options.guiScale().set(scale);
                mc.resizeDisplay();
            }
            case 113, 121, 129 -> Screenshot.grab(mc.gameDirectory, "comfyshud-ajustes-escala" + (t == 113 ? 2 : t == 121 ? 3 : 4) + ".png",
                    mc.getMainRenderTarget(), message -> ComfysHud.LOGGER.info("[DevKeyTest] {} (ventana {}x{})", message.getString(),
                            mc.getWindow().getWidth(), mc.getWindow().getHeight()));
            case 135 -> {
                mc.options.guiScale().set(0);
                mc.resizeDisplay();
                if (!new File(mc.gameDirectory, "mantener-abierto.txt").exists()) {
                    mc.stop();
                }
            }
            default -> {
            }
        }
    }

    private static String describe(Minecraft mc) {
        return mc.screen == null ? "ninguna (en la partida)" : mc.screen.getClass().getSimpleName();
    }
}
