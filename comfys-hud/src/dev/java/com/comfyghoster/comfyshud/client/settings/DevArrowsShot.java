package com.comfyghoster.comfyshud.client.settings;

import java.io.File;

import org.lwjgl.glfw.GLFW;

import com.comfyghoster.comfyshud.ComfysHud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo: SOLO con runClient y run/comfyshud-flechas.txt (y Comfy's Atmosphere en run/mods). Las flechas ◀ ▶ de los
// botones de lista de valores: abre la pestaña de Atmosphere, pone el ratón en la flecha izquierda del preajuste de gráficos (captura),
// pulsa, pasa a la derecha (captura), pulsa y usa la tecla izquierda, apuntando el valor de cada paso ("[DevArrowsShot]"). Deja el
// preajuste como estaba. Capturas en run/screenshots/comfyshud-flechas-*.png
public final class DevArrowsShot {
    private static final String MOD = "comfysatmosphere";
    private static final String KEY = "graphicsPreset";
    private static int ticks = -1;
    private static SettingsScreen screen;
    private static Object before;

    private DevArrowsShot() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
    }

    private static void mouseTo(Minecraft mc, double[] p) {
        double scale = mc.getWindow().getGuiScale();
        GLFW.glfwSetCursorPos(mc.getWindow().getWindow(), p[0] * scale, p[1] * scale);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            boolean menu = mc.screen instanceof TitleScreen
                    || (mc.screen != null && mc.screen.getClass().getSimpleName().equals("StoryTitleScreen"));
            if (menu && mc.getOverlay() == null && new File(mc.gameDirectory, "comfyshud-flechas.txt").exists()) {
                ticks = 0;
                mc.options.pauseOnLostFocus = false;
                screen = new SettingsScreen(mc.screen);
                mc.setScreen(screen);
            }
            return;
        }
        int t = ++ticks;
        if (mc.screen != screen) {
            return;
        }
        if (t == 3) {
            screen.devSelect(MOD);
        } else if (t == 25) {
            before = screen.devValue(MOD, KEY);
            double[] p = screen.devEnumPoint(MOD, KEY, -1);
            ComfysHud.LOGGER.info("[DevArrowsShot] preajuste={} flecha izquierda en {}", before, p == null ? "?" : p[0] + "," + p[1]);
            if (p != null) {
                mouseTo(mc, p);
            }
        } else if (t == 32) {
            shot(mc, "hover-izquierda");
            double[] p = screen.devEnumPoint(MOD, KEY, -1);
            if (p != null) {
                Object v0 = screen.devValue(MOD, KEY);
                screen.mouseClicked(p[0], p[1], 0);
                screen.mouseReleased(p[0], p[1], 0);
                ComfysHud.LOGGER.info("[DevArrowsShot] clic flecha izquierda: {} -> {}", v0, screen.devValue(MOD, KEY));
            }
        } else if (t == 34) {
            double[] p = screen.devEnumPoint(MOD, KEY, 1);
            if (p != null) {
                mouseTo(mc, p);
            }
        } else if (t == 40) {
            shot(mc, "hover-derecha");
            double[] p = screen.devEnumPoint(MOD, KEY, 1);
            if (p != null) {
                Object v0 = screen.devValue(MOD, KEY);
                screen.mouseClicked(p[0], p[1], 0);
                screen.mouseReleased(p[0], p[1], 0);
                Object v1 = screen.devValue(MOD, KEY);
                screen.keyPressed(GLFW.GLFW_KEY_RIGHT, 0, 0);
                Object v2 = screen.devValue(MOD, KEY);
                screen.keyPressed(GLFW.GLFW_KEY_LEFT, 0, 0);
                ComfysHud.LOGGER.info("[DevArrowsShot] clic flecha derecha: {} -> {}; tecla derecha -> {}; tecla izquierda -> {}", v0, v1, v2,
                        screen.devValue(MOD, KEY));
            }
        } else if (t == 46) {
            shot(mc, "teclado");
        } else if (t == 48) {
            ConfigAccess.Entry entry = ConfigAccess.find(MOD, "presets." + KEY);
            if (entry != null && before != null) {
                ConfigAccess.set(entry, before);
                ConfigAccess.saveAll();
            }
            ComfysHud.LOGGER.info("[DevArrowsShot] preajuste devuelto a {}", before);
        } else if (t == 70) {
            mc.stop();
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "comfyshud-flechas-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
        ComfysHud.LOGGER.info("[DevArrowsShot] shot {}", name);
    }
}
