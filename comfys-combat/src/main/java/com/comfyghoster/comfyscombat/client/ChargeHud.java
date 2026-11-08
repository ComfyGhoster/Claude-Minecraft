package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.Config;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

// La barra de carga del giro, justo debajo de la mira y PIXELADA como los círculos de cooldown de Comfy's Movements: grises,
// cada píxel un cuadradito de la cuadrícula de la interfaz. Solo se ve mientras se carga:
// - se llena de izquierda a derecha; una muesca marca dónde queda listo el giro normal
// - al llegar a la muesca destella y lo cargado se aclara; al llenarse del todo (gran giro) se queda blanca y destella otra vez
public final class ChargeHud {
    // La mira de Minecraft mide 15x15 píxeles; la barra va centrada debajo, a 4 píxeles
    private static final int CROSSHAIR_SIZE = 15;
    private static final int GAP = 4;
    private static final int HALF_WIDTH = 10;
    private static final int HEIGHT = 2;
    private static final float OPACITY = 0.85f;
    // Ticks que dura el destello al quedar listo cada giro
    private static final float FLASH_TICKS = 6.0f;

    private ChargeHud() {
    }

    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (!SpinController.isCharging() || mc.options.hideGui || mc.player == null) {
            return;
        }
        float partial = deltaTracker.getGameTimeDeltaPartialTick(false);
        // La carga que se ENSEÑA: tras perder carga por un esquive o un dash, baja despacio hasta la real (SpinController)
        float charged = SpinController.shownChargedTicks(partial);
        float actualCharged = SpinController.chargedTicks(partial);
        int spinReady = Config.spinChargeTicks();
        boolean great = Config.GREAT_SPIN.get();
        // La barra entera es el gran giro (o el giro normal, si el gran giro está desactivado)
        int full = great ? Config.greatSpinChargeTicks() : spinReady;
        int width = HALF_WIDTH * 2 + 1;
        int left = (graphics.guiWidth() - CROSSHAIR_SIZE) / 2 + CROSSHAIR_SIZE / 2 - HALF_WIDTH;
        int top = (graphics.guiHeight() - CROSSHAIR_SIZE) / 2 + CROSSHAIR_SIZE + GAP;
        int filled = Mth.clamp(Math.round(width * charged / full), 0, width);
        int notch = Math.round(width * (float) spinReady / full);

        // Destello al quedar listo el giro y al quedar listo el gran giro
        float flash = Math.max(flashAt(charged, spinReady), great ? flashAt(charged, full) : 0.0f);
        int value;
        if (great && charged >= full) {
            value = 250;
        } else if (charged >= spinReady) {
            value = 220;
        } else {
            value = 175;
        }
        value = (int) Mth.lerp(flash, value, 255.0f);

        // Fondo (gris oscuro, translúcido), lo cargado encima y la muesca del giro normal (un píxel más alta, por arriba)
        graphics.fill(left, top, left + width, top + HEIGHT, gray(60, OPACITY * 0.5f));
        if (filled > 0) {
            graphics.fill(left, top, left + filled, top + HEIGHT, gray(value, OPACITY));
        }
        if (great && notch > 0 && notch < width) {
            graphics.fill(left + notch, top - 1, left + notch + 1, top + HEIGHT, gray(charged >= spinReady ? 255 : 130, OPACITY));
        }

        // Al terminar de cargar (el giro listo y, si lo hay, el gran giro): una ESTELA VERDE recorre la barra de izquierda a derecha y se
        // apaga. Se cuenta con la carga real, no con la mostrada (que puede estar bajando por un esquive)
        sweep(graphics, left, top, great ? notch : width, actualCharged - spinReady);
        if (great) {
            sweep(graphics, left, top, width, actualCharged - full);
        }

        // Pérdida de carga por esquivar o hacer dash: un destello ROJO pequeño sobre el trozo que se pierde (entre lo que queda de
        // verdad y lo que aún se enseña mientras baja), que se apaga, y un puntito rojo en el borde de la barra al empezar
        float loss = SpinController.lossProgress(partial);
        if (loss >= 0.0f) {
            int keep = Mth.clamp(Math.round(width * actualCharged / full), 0, width);
            float fade = 1.0f - loss;
            int red = Mth.clamp((int) (fade * 0.95f * 255.0f), 0, 255);
            if (filled > keep) {
                graphics.fill(left + keep, top, left + filled, top + HEIGHT, (red << 24) | 0xFF3C3C);
            }
            // El borde de arriba y de abajo de la barra, un destello tenue en los primeros ticks
            if (loss < 0.35f) {
                int edge = Mth.clamp((int) ((1.0f - loss / 0.35f) * 0.5f * 255.0f), 0, 255);
                graphics.fill(left - 1, top - 1, left + width + 1, top, (edge << 24) | 0xFF3C3C);
                graphics.fill(left - 1, top + HEIGHT, left + width + 1, top + HEIGHT + 1, (edge << 24) | 0xFF3C3C);
            }
        }
    }

    // Ticks que tarda la estela verde en recorrer la barra al quedar lista la carga, y cuánto mide la cola (píxeles)
    private static final float SWEEP_TICKS = 9.0f;
    private static final int SWEEP_TAIL = 9;
    private static final int SWEEP_RGB = 0x5CFF7A;

    // Estela verde: una cabeza brillante que va de 0 a "span" píxeles en SWEEP_TICKS, con una cola que se apaga y, debajo, un brillo
    // verde tenue sobre lo recorrido. "since" = ticks desde que la carga quedó lista (negativo = aún no)
    private static void sweep(GuiGraphics graphics, int left, int top, int span, float since) {
        if (since < 0.0f || since > SWEEP_TICKS || span <= 0) {
            return;
        }
        float t = since / SWEEP_TICKS;
        int head = Math.round(span * t);
        // El brillo tenue de lo ya recorrido, que se va apagando
        int glow = Mth.clamp((int) ((1.0f - t) * 0.3f * 255.0f), 0, 255);
        graphics.fill(left, top, left + Math.min(head, span), top + HEIGHT, (glow << 24) | SWEEP_RGB);
        for (int i = 0; i <= SWEEP_TAIL; i++) {
            int x = head - i;
            if (x < 0 || x >= span) {
                continue;
            }
            float a = (1.0f - i / (float) (SWEEP_TAIL + 1)) * (1.0f - t * 0.5f) * 0.95f;
            graphics.fill(left + x, top, left + x + 1, top + HEIGHT, (Mth.clamp((int) (a * 255.0f), 0, 255) << 24) | SWEEP_RGB);
        }
    }

    // 1 justo al llegar a "at", bajando a 0 en FLASH_TICKS
    private static float flashAt(float charged, int at) {
        float since = charged - at;
        return since < 0.0f ? 0.0f : Mth.clamp(1.0f - since / FLASH_TICKS, 0.0f, 1.0f);
    }

    // Un gris (0 = negro, 255 = blanco) con esa opacidad, en el formato de color de Minecraft (ARGB)
    private static int gray(int value, float alpha) {
        int a = Mth.clamp((int) (alpha * 255.0f), 0, 255);
        return (a << 24) | (value << 16) | (value << 8) | value;
    }
}
