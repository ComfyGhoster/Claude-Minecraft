package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.Rush;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

// La barrita de la EMBESTIDA CARGADA bajo la mira, de la familia de los círculos de cooldown del dash y de la barra del giro: gris y
// pixelada, sin colores. Dos chevrons pequeños (">>", de embestir) a los lados de una barra que se llena desde el centro hacia fuera:
// - cargando: gris medio hasta lo mínimo para soltarla (una muesca lo marca), más clara después y blanca con un destello al llenarse
// - tras embestir, mientras sigas corriendo rápido: la barra vacía, tenue, se va rellenando con el cooldown (así sabes cuándo puedes otra)
public final class RushHud {
    private static final int CROSSHAIR_SIZE = 15;
    private static final int GAP = 4;
    private static final int HALF_WIDTH = 9;
    private static final int HEIGHT = 2;
    private static final float OPACITY = 0.85f;

    private RushHud() {
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null) {
            return;
        }
        float partial = delta.getGameTimeDeltaPartialTick(false);
        boolean charging = RushController.isCharging();
        float cooldown = RushController.cooldownLeft(partial);
        if (!charging && (cooldown <= 0.0f || !MovementsCompat.isFastSprinting(mc.player) || Rush.kindOf(mc.player) == Rush.NONE)) {
            return;
        }
        int cx = g.guiWidth() / 2;
        int top = (g.guiHeight() - CROSSHAIR_SIZE) / 2 + CROSSHAIR_SIZE + GAP;
        int left = cx - HALF_WIDTH;
        int width = HALF_WIDTH * 2 + 1;
        if (!charging) {
            // Cooldown: tenue, rellenándose desde el centro
            float alpha = OPACITY * 0.55f;
            g.fill(left, top, left + width, top + HEIGHT, gray(55, alpha * 0.6f));
            int half = Math.round(HALF_WIDTH * (1.0f - cooldown));
            g.fill(cx - half, top, cx + half + 1, top + HEIGHT, gray(150, alpha));
            chevrons(g, cx, top, gray(120, alpha));
            return;
        }
        float charged = RushController.chargedTicks(partial);
        int full = Rush.fullChargeTicks();
        int min = Rush.minChargeTicks();
        float fraction = Mth.clamp(charged / full, 0.0f, 1.0f);
        int value = charged >= full ? 250 : charged >= min ? 215 : 160;
        // Destello blanco al llenarse
        float since = charged - full;
        if (since >= 0.0f && since < 6.0f) {
            value = (int) Mth.lerp(1.0f - since / 6.0f, value, 255.0f);
        }
        g.fill(left, top, left + width, top + HEIGHT, gray(60, OPACITY * 0.5f));
        int half = Math.round(HALF_WIDTH * fraction);
        g.fill(cx - half, top, cx + half + 1, top + HEIGHT, gray(value, OPACITY));
        // Las muescas de lo mínimo (un píxel más altas, por arriba)
        int notch = Math.round(HALF_WIDTH * (float) min / full);
        int notchColor = gray(charged >= min ? 255 : 120, OPACITY);
        g.fill(cx - notch, top - 1, cx - notch + 1, top + HEIGHT, notchColor);
        g.fill(cx + notch, top - 1, cx + notch + 1, top + HEIGHT, notchColor);
        chevrons(g, cx, top, gray(charged >= full ? 255 : 170, OPACITY));
    }

    // ">" a la derecha y "<" a la izquierda, de 3 píxeles de alto, pegados a la barra
    private static void chevrons(GuiGraphics g, int cx, int top, int color) {
        int r = cx + HALF_WIDTH + 3;
        int l = cx - HALF_WIDTH - 3;
        g.fill(r, top - 1, r + 1, top, color);
        g.fill(r + 1, top, r + 2, top + 1, color);
        g.fill(r, top + 1, r + 1, top + 2, color);
        g.fill(l, top - 1, l + 1, top, color);
        g.fill(l - 1, top, l, top + 1, color);
        g.fill(l, top + 1, l + 1, top + 2, color);
    }

    private static int gray(int value, float alpha) {
        int a = Mth.clamp((int) (alpha * 255.0f), 0, 255);
        return (a << 24) | (value << 16) | (value << 8) | value;
    }
}
