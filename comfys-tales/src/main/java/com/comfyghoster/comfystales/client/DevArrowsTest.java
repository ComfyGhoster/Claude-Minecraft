package com.comfyghoster.comfystales.client;

import java.io.File;
import java.util.List;

import org.lwjgl.glfw.GLFW;

import com.comfyghoster.comfystales.ComfysTales;

import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

// Herramienta de desarrollo (solo con runClient y el archivo run/comfystales-flechas.txt): las flechas ◀ ▶ de los botones de varios
// valores en los ajustes de Tales. Abre Vídeo, pone el ratón sobre la flecha izquierda del primer botón de varios valores a la vista (captura), pulsa en ella, en la
// derecha y usa las teclas izquierda/derecha con el botón elegido, apuntando el valor de cada paso en el registro ("[DevArrowsTest]").
// Deja las nubes como estaban y cierra el juego. Capturas en run/screenshots/flechas-*.png
public final class DevArrowsTest {
    private static int ticks = -1;
    private static CloudStatus before;
    private static int beforeGui;

    private DevArrowsTest() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> tick());
    }

    private static CycleButton<?> clouds(Minecraft mc) {
        if (mc.screen == null) {
            return null;
        }
        for (GuiEventListener child : mc.screen.children()) {
            if (child instanceof CycleButton<?> b && !(b.getValue() instanceof Boolean) && b.visible) {
                return b;
            }
        }
        return null;
    }

    private static void mouseTo(Minecraft mc, double x, double y) {
        double scale = mc.getWindow().getGuiScale();
        GLFW.glfwSetCursorPos(mc.getWindow().getWindow(), x * scale, y * scale);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ticks < 0) {
            boolean menu = mc.screen != null && (mc.screen instanceof StoryTitleScreen
                    || mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen
                    || mc.screen instanceof com.comfyghoster.comfystales.client.intro.IntroScreen);
            if (menu && mc.getOverlay() == null && new File(mc.gameDirectory, "comfystales-flechas.txt").exists()) {
                ticks = 0;
                mc.options.pauseOnLostFocus = false;
                before = mc.options.cloudStatus().get();
                beforeGui = mc.options.guiScale().get();
                mc.setScreen(new TalesOptionsScreen(new StoryTitleScreen(), TalesOptionsScreen.Category.VIDEO, List.of()));
            }
            return;
        }
        int t = ++ticks;
        CycleButton<?> b = clouds(mc);
        if (t == 30) {
            shot(mc, "video");
            if (b != null) {
                ComfysTales.LOGGER.info("[DevArrowsTest] boton {} en x={} y={} w={} h={} valor={}", b.getMessage().getString(), b.getX(), b.getY(),
                        b.getWidth(), b.getHeight(), b.getValue());
                mouseTo(mc, b.getX() + 5, b.getY() + b.getHeight() / 2.0);
            } else {
                ComfysTales.LOGGER.info("[DevArrowsTest] no encuentro el botón de nubes");
            }
        } else if (t == 36) {
            shot(mc, "hover-izquierda");
        } else if (t == 38 && b != null) {
            Object v0 = b.getValue();
            mc.screen.mouseClicked(b.getX() + 5, b.getY() + b.getHeight() / 2.0, 0);
            mc.screen.mouseReleased(b.getX() + 5, b.getY() + b.getHeight() / 2.0, 0);
            ComfysTales.LOGGER.info("[DevArrowsTest] clic flecha izquierda: {} -> {}", v0, b.getValue());
        } else if (t == 40 && b != null) {
            mouseTo(mc, b.getX() + b.getWidth() - 5, b.getY() + b.getHeight() / 2.0);
        } else if (t == 46 && b != null) {
            shot(mc, "hover-derecha");
            Object v0 = b.getValue();
            mc.screen.mouseClicked(b.getX() + b.getWidth() - 5, b.getY() + b.getHeight() / 2.0, 0);
            mc.screen.mouseReleased(b.getX() + b.getWidth() - 5, b.getY() + b.getHeight() / 2.0, 0);
            ComfysTales.LOGGER.info("[DevArrowsTest] clic flecha derecha: {} -> {}", v0, b.getValue());
        } else if (t == 48 && b != null) {
            Object v0 = b.getValue();
            mc.screen.setFocused(b);
            mc.screen.keyPressed(GLFW.GLFW_KEY_LEFT, 0, 0);
            Object v1 = b.getValue();
            mc.screen.keyPressed(GLFW.GLFW_KEY_RIGHT, 0, 0);
            mc.screen.keyPressed(GLFW.GLFW_KEY_RIGHT, 0, 0);
            ComfysTales.LOGGER.info("[DevArrowsTest] teclas: {} -(izq)-> {} -(der, der)-> {}  (foco en nubes: {})", v0, v1, b.getValue(),
                    mc.screen.getFocused() == b);
        } else if (t == 54) {
            shot(mc, "teclado");
        } else if (t == 60) {
            // (se deja todo como estaba ANTES de cerrar: si la pantalla se rehace con el juego parándose, el tamaño de interfaz
            // máximo de Minecraft vale 2.147 millones y la lista de valores agota la memoria)
            mc.options.cloudStatus().set(before);
            mc.options.guiScale().set(beforeGui);
            mc.resizeDisplay();
            mc.options.save();
        } else if (t == 80) {
            mc.setScreen(null);
            mc.stop();
        }
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "flechas-" + name + ".png", mc.getMainRenderTarget(), message -> {
        });
        ComfysTales.LOGGER.info("[DevArrowsTest] shot {}", name);
    }
}
