package com.comfyghoster.comfysmelodies;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

// Aviso "Está sonando" en la esquina superior derecha, con el MISMO estilo que tiene en la pausa de Comfy's Tales: sin caja, solo
// letra pegada a la derecha. Arriba "ESTÁ SONANDO" en negrita dorada, debajo el título de la canción algo más grande, y una rayita
// del color de tu raza (si Tales está; si no, dorada). Detrás, una sombra suave que se apaga hacia la izquierda (sin bordes) para que
// se lea sobre el cielo o la nieve. Si Comfy's HUD tiene ahí la vida, el hambre y la armadura, sale justo DEBAJO (hudBottom). Usa el sistema de avisos de Minecraft solo para colocarse y entrar/salir deslizándose
public class NowPlayingToast implements Toast {
    private static final int HEIGHT = 34;
    private static final int MIN_WIDTH = 140;
    private static final int MAX_WIDTH = 260;
    private static final int MARGIN = 8;
    private static final int GOLD = 0xE9C873;
    private static final int TEXT = 0xE9E6DA;

    @Nullable
    private static NowPlayingToast visible;

    private final Component header = Component.translatable("comfysmelodies.pause.now_playing").withStyle(s -> s.withBold(true));
    private final String title;
    private final float scale;
    private final int width;
    private final int accent = accent();
    // Lo que baja para no pisar el HUD (píxeles). El hueco se reserva al salir; si luego el HUD cambia de sitio, se ajusta al dibujar
    private int reserved;
    private float down;
    private boolean hide;

    private NowPlayingToast(Minecraft mc, String fullTitle) {
        Font font = mc.font;
        this.scale = Mth.clamp(mc.getWindow().getGuiScaledHeight() / 255.0f, 1.0f, 1.3f);
        int maxText = Math.round((MAX_WIDTH - MARGIN * 2) / scale);
        String t = fullTitle;
        if (font.width(t) > maxText) {
            t = font.plainSubstrByWidth(t, maxText - font.width("...")) + "...";
        }
        this.title = t;
        int textW = Math.max(font.width(header), Math.round(font.width(title) * scale));
        this.width = Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, textW + MARGIN * 2 + 24));
        reserve(mc);
    }

    private void reserve(Minecraft mc) {
        // (un aviso de Minecraft puede medir como mucho 5 huecos de 32: uno más alto no llegaría a salir nunca)
        reserved = Math.min(5 * 32 - HEIGHT, hudBottom(mc.getWindow().getGuiScaledWidth() - width));
        down = reserved;
    }

    // Minecraft lo pregunta mientras el aviso espera en la cola. Recién entrado al mundo el HUD aún no se ha dibujado y no se sabe dónde está
    // (el aviso tapaba los corazones): se piden más huecos de los que hay (5) y Minecraft lo deja esperando ese segundo
    @Override
    public int slotCount() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && net.neoforged.fml.ModList.get().isLoaded("comfyshud") && (mc.player == null || mc.player.tickCount < 20)) {
            return 6;
        }
        reserve(mc);
        return Toast.super.slotCount();
    }

    // El color de tu raza en Comfy's Tales (por reflexión: Melodies funciona sin Tales). Sin Tales, dorado
    private static int accent() {
        if (!net.neoforged.fml.ModList.get().isLoaded("comfystales")) {
            return 0xE2B65A;
        }
        try {
            return (int) Class.forName("com.comfyghoster.comfystales.client.ui.TalesUi").getMethod("accent").invoke(null);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return 0xE2B65A;
        }
    }

    // Hasta dónde llega por abajo la vida, el hambre y la armadura de Comfy's HUD si están arriba a la derecha, donde sale el aviso (0 si no
    // está el HUD, no se ven o el jugador las ha movido a otro sitio). Por reflexión: Melodies funciona sin él. Se llama en
    // cada fotograma con el aviso a la vista: los métodos se buscan una sola vez
    private static boolean hudResolved;
    private static java.lang.reflect.Method hudShown;
    private static java.lang.reflect.Method boxBottom;
    private static java.lang.reflect.Method boxRight;
    private static Object hudStats;

    private static int hudBottom(int fromX) {
        if (!hudResolved) {
            hudResolved = true;
            if (net.neoforged.fml.ModList.get().isLoaded("comfyshud")) {
                try {
                    Class<?> layout = Class.forName("com.comfyghoster.comfyshud.client.HudLayout");
                    Class<?> element = Class.forName("com.comfyghoster.comfyshud.client.HudLayout$Element");
                    Class<?> box = Class.forName("com.comfyghoster.comfyshud.client.HudLayout$Box");
                    hudStats = element.getField("STATS").get(null);
                    boxBottom = box.getMethod("bottom");
                    boxRight = box.getMethod("right");
                    hudShown = layout.getMethod("shown", element);
                } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                    hudShown = null;
                }
            }
        }
        if (hudShown == null) {
            return 0;
        }
        try {
            Object box = hudShown.invoke(null, hudStats);
            if (box == null) {
                return 0;
            }
            float bottom = (float) boxBottom.invoke(box);
            float right = (float) boxRight.invoke(box);
            boolean top = bottom < Minecraft.getInstance().getWindow().getGuiScaledHeight() * 0.5f;
            return top && right > fromX ? Mth.ceil(bottom) + 4 : 0;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            hudShown = null;
            return 0;
        }
    }

    public static void show(Minecraft mc, Track track) {
        if (!Config.NOW_PLAYING_TOAST.get()) {
            return;
        }
        if (visible != null) {
            visible.hide = true; // el aviso anterior se va y entra el nuevo
        }
        visible = new NowPlayingToast(mc, track.title());
        mc.getToasts().addToast(visible);
    }

    private static int argb(float alpha, int rgb) {
        return (Math.max(5, Math.round(Mth.clamp(alpha, 0.0f, 1.0f) * 255.0f)) << 24) | (rgb & 0xFFFFFF);
    }

    @Override
    public Visibility render(GuiGraphics g, ToastComponent toasts, long timeSinceLastVisible) {
        Font font = toasts.getMinecraft().font;
        // En la pausa de Comfy's Tales (y en su lista de canciones) lo que suena ya se ve arriba a la derecha: no se repite
        if (talesPauseOpen(toasts.getMinecraft())) {
            if (visible == this) {
                visible = null;
            }
            return Visibility.HIDE;
        }
        int w = width();
        double shown = Config.TOAST_SECONDS.get() * 1000.0 * toasts.getNotificationDisplayTimeMultiplier();
        // Aparece y se apaga suave (además del deslizamiento de Minecraft)
        float a = Mth.clamp(timeSinceLastVisible / 350.0f, 0.0f, 1.0f) * Mth.clamp((float) (shown - timeSinceLastVisible) / 400.0f, 0.0f, 1.0f);
        if (hide) {
            a = 0.0f;
        }

        // Debajo de Comfy's HUD (si otro aviso ya lo ha bajado, solo lo que falte), moviéndose con suavidad si el HUD cambia
        float wanted = Math.max(0.0f, hudBottom(toasts.getMinecraft().getWindow().getGuiScaledWidth() - w) - g.pose().last().pose().m31());
        down += (Math.min(wanted, reserved) - down) * 0.2f;
        g.pose().pushPose();
        g.pose().translate(0.0f, Math.round(down), 0.0f);

        // La sombra suave, más oscura a la derecha (donde va el texto) y sin bordes
        for (int x = 0; x < w; x++) {
            float f = x / (float) w;
            g.fill(x, 0, x + 1, HEIGHT, Math.round(0x70 * a * f * f) << 24);
        }

        int right = w - MARGIN;
        g.drawString(font, header, right - font.width(header), 6, argb(a, GOLD), true);
        int titleW = Math.round(font.width(title) * scale);
        int ty = 18;
        g.pose().pushPose();
        g.pose().translate(right - titleW, ty, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        g.drawString(font, title, 0, 0, argb(a, TEXT), true);
        g.pose().popPose();
        // La rayita de color debajo, como en la pausa
        int lineY = ty + Math.round(8 * scale) + 3;
        g.fill(right - 5, lineY, right, lineY + 1, argb(a * 0.8f, accent));
        g.pose().popPose();

        if (hide || timeSinceLastVisible >= shown) {
            if (visible == this) {
                visible = null;
            }
            return Visibility.HIDE;
        }
        return Visibility.SHOW;
    }

    private static boolean talesPauseOpen(Minecraft mc) {
        if (mc.screen == null || !net.neoforged.fml.ModList.get().isLoaded("comfystales")) {
            return false;
        }
        return mc.screen instanceof net.minecraft.client.gui.screens.PauseScreen
                || mc.screen.getClass().getName().equals("com.comfyghoster.comfystales.client.TalesMusicScreen");
    }

    @Override
    public int width() {
        return width;
    }

    @Override
    public int height() {
        return HEIGHT + reserved;
    }
}
