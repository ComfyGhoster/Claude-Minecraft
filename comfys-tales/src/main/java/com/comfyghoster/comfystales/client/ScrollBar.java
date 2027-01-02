package com.comfyghoster.comfystales.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

// LA BARRA DE DESPLAZAMIENTO de todos los menús Comfy's: una cápsula de extremos redondeados con un poco de volumen (filo claro a la izquierda y arriba,
// oscuro a la derecha y abajo) dentro de un surco también redondeado. Es la misma clase en cada mod, porque son independientes: si cambia aquí, cambiar las demás
public final class ScrollBar {
    public static final int WIDTH = 4;
    private static final int MIN_KNOB = 16;

    private ScrollBar() {
    }

    // Lo alto que es el tirador en un surco de "track" píxeles. visible = qué parte de la lista se ve (0 a 1)
    public static int knob(int track, double visible) {
        return Math.min(track, Math.max(MIN_KNOB, (int) Math.round(track * visible)));
    }

    // x = su borde izquierdo; w = su ancho (3 o más); progress = por dónde va la lista (0 = arriba, 1 = abajo). Colores con opacidad (ARGB)
    public static void draw(GuiGraphics g, int x, int w, int y0, int y1, double visible, double progress, int trackColor, int knobColor) {
        pill(g, x, y0, x + w, y1, trackColor);
        int h = knob(y1 - y0, visible);
        int y = y0 + (int) Math.round((y1 - y0 - h) * Mth.clamp(progress, 0.0, 1.0));
        int light = shade(knobColor, 0xFF, 0.3f);
        int dark = shade(knobColor, 0x00, 0.28f);
        int x1 = x + w;
        int end = y + h;
        g.fill(x + 1, y, x1 - 1, y + 1, light);
        g.fill(x, y + 1, x + 1, end - 1, light);
        g.fill(x + 1, y + 1, x1 - 1, end - 1, knobColor);
        g.fill(x1 - 1, y + 1, x1, end - 1, dark);
        g.fill(x + 1, end - 1, x1 - 1, end, dark);
    }

    // Un rectángulo sin las cuatro puntas: a este tamaño se ve redondo
    public static void pill(GuiGraphics g, int x0, int y0, int x1, int y1, int color) {
        g.fill(x0 + 1, y0, x1 - 1, y0 + 1, color);
        g.fill(x0, y0 + 1, x1, y1 - 1, color);
        g.fill(x0 + 1, y1 - 1, x1 - 1, y1, color);
    }

    private static int shade(int color, int towards, float amount) {
        int r = Math.round(Mth.lerp(amount, color >> 16 & 255, towards));
        int gr = Math.round(Mth.lerp(amount, color >> 8 & 255, towards));
        int b = Math.round(Mth.lerp(amount, color & 255, towards));
        return color & 0xFF000000 | r << 16 | gr << 8 | b;
    }
}
