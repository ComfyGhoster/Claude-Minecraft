package com.comfyghoster.comfysmelodies;

import org.jetbrains.annotations.Nullable;

import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// Aviso "Ahora suena" en la esquina superior derecha (usa el sistema de avisos de Minecraft, que ya hace el
// deslizamiento de entrada y salida). Estilo propio: panel oscuro semitransparente con esquinas redondeadas,
// borde dorado tenue, un disco que gira y el título de la canción
public class NowPlayingToast implements Toast {
    private static final int HEIGHT = 32;
    private static final int MIN_WIDTH = 160;
    private static final int MAX_WIDTH = 260;
    private static final int BACKGROUND = 0xE0141018;
    private static final int BORDER = 0x90C9A24A;
    private static final int ACCENT = 0xFFE0B656;
    private static final int TITLE = 0xFFFFFFFF;
    private static final ItemStack DISC = new ItemStack(Items.MUSIC_DISC_CAT);

    @Nullable
    private static NowPlayingToast visible;

    private final Component header = Component.translatable("comfysmelodies.toast.now_playing");
    private final String title;
    private final int width;
    private boolean hide;

    private NowPlayingToast(Font font, String fullTitle) {
        int maxText = MAX_WIDTH - 40;
        String t = fullTitle;
        if (font.width(t) > maxText) {
            t = font.plainSubstrByWidth(t, maxText - font.width("...")) + "...";
        }
        this.title = t;
        this.width = Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, 40 + Math.max(font.width(header), font.width(title))));
    }

    public static void show(Minecraft mc, Track track) {
        if (!Config.NOW_PLAYING_TOAST.get()) {
            return;
        }
        if (visible != null) {
            visible.hide = true; // el aviso anterior se va y entra el nuevo
        }
        visible = new NowPlayingToast(mc.font, track.title());
        mc.getToasts().addToast(visible);
    }

    @Override
    public Visibility render(GuiGraphics g, ToastComponent toasts, long timeSinceLastVisible) {
        Font font = toasts.getMinecraft().font;
        int w = width();

        // Panel con esquinas redondeadas (1 píxel recortado en cada esquina) y borde
        g.fill(1, 0, w - 1, HEIGHT, BORDER);
        g.fill(0, 1, w, HEIGHT - 1, BORDER);
        g.fill(2, 1, w - 2, HEIGHT - 1, BACKGROUND);
        g.fill(1, 2, w - 1, HEIGHT - 2, BACKGROUND);
        // Franja dorada a la izquierda
        g.fill(1, 5, 3, HEIGHT - 5, ACCENT);

        // Disco girando despacio (una vuelta cada 4 segundos)
        float angle = (timeSinceLastVisible % 4000L) / 4000.0f * 360.0f;
        g.pose().pushPose();
        g.pose().translate(16.0f, 16.0f, 0.0f);
        g.pose().mulPose(Axis.ZP.rotationDegrees(angle));
        g.pose().translate(-8.0f, -8.0f, 0.0f);
        g.renderFakeItem(DISC, 0, 0);
        g.pose().popPose();

        g.drawString(font, header, 30, 7, ACCENT, false);
        g.drawString(font, title, 30, 18, TITLE, false);

        double shown = Config.TOAST_SECONDS.get() * 1000.0 * toasts.getNotificationDisplayTimeMultiplier();
        if (hide || timeSinceLastVisible >= shown) {
            if (visible == this) {
                visible = null;
            }
            return Visibility.HIDE;
        }
        return Visibility.SHOW;
    }

    @Override
    public int width() {
        return width;
    }

    @Override
    public int height() {
        return HEIGHT;
    }
}
