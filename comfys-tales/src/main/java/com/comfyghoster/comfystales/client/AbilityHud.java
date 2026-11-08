package com.comfyghoster.comfystales.client;

import java.util.List;

import com.comfyghoster.comfystales.Race;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

// El selector de habilidades, en la ESQUINA INFERIOR DERECHA y elevado (lejos del borde de abajo, donde cada uno pone su barra de
// objetos): un círculo repartido en 4 REBANADAS (arriba-derecha, abajo-derecha, abajo-izquierda, arriba-izquierda), cada una con su
// fondo. La habilidad seleccionada tiene el fondo CLARO; las demás, oscuro y opaco. La imagen de la habilidad llena TODA su rebanada
// (recortada por el círculo). Por ahora solo la primera rebanada tiene habilidad (la del elfo): las otras tres llevan un signo de
// interrogación. Mientras la habilidad está en recarga, una sombra se va retirando en círculo (como un reloj) con los segundos que
// faltan; al quedar lista, el aro brilla en verde un momento. Los bordes del círculo van suavizados (los píxeles del borde son
// semitransparentes según cuánto de ellos cae dentro del círculo)
public final class AbilityHud {
    // Radio del círculo (píxeles de la interfaz) y separación de la esquina de abajo a la derecha
    private static final int RADIUS = 22;
    private static final int RIGHT_MARGIN = 14;
    private static final int BOTTOM_MARGIN = 40;
    // Grosor del aro
    private static final int RING = 2;
    // Cuánto se agranda el icono (de 16 px) para que llene la rebanada (que mide unos 28 px)
    private static final float ICON_SCALE = 1.6f;

    // Fondos: la rebanada elegida, clara; las demás, oscuras y opacas
    private static final int SELECTED_BG = 0xE02A3424;
    private static final int OTHER_BG = 0xF0060806;
    private static final int GAP_LINE = 0xFF0B0D0A;

    private AbilityHud() {
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!TalesClientConfig.SHOW_ABILITY_HUD.get()) {
            return;
        }
        if (minecraft.options.hideGui || minecraft.player == null || minecraft.player.isSpectator()) {
            return;
        }
        Race race = ClientAbilities.race();
        if (race == null) {
            return;
        }
        List<Race.Ability> actives = race.actives();
        if (actives.isEmpty()) {
            return;
        }
        int index = ClientAbilities.selectedIndex(actives);
        int cx = g.guiWidth() - RIGHT_MARGIN - RADIUS;
        int cy = g.guiHeight() - BOTTOM_MARGIN - RADIUS;
        int remaining = ClientAbilities.remaining(index);
        int flash = ClientAbilities.readyFlash(index);
        int inner = RADIUS - RING;

        // Fondos de las cuatro rebanadas (0 = arriba-derecha, 1 = abajo-derecha, 2 = abajo-izquierda, 3 = arriba-izquierda)
        int[] bg = new int[4];
        for (int slice = 0; slice < 4; slice++) {
            bg[slice] = slice == index ? SELECTED_BG : OTHER_BG;
        }
        disc(g, cx, cy, RADIUS, bg[3], bg[0], bg[2], bg[1]);
        // Las rayas que separan las rebanadas (una vertical y una horizontal, de 1 px)
        g.fill(cx, cy - inner, cx + 1, cy + inner + 1, GAP_LINE);
        g.fill(cx - inner, cy, cx + inner + 1, cy + 1, GAP_LINE);

        for (int slice = 0; slice < 4; slice++) {
            boolean right = slice == 0 || slice == 1;
            boolean bottom = slice == 1 || slice == 2;
            // Rectángulo de la rebanada (sin la raya del medio) y su centro
            int x1 = right ? cx + 1 : cx - inner;
            int x2 = right ? cx + inner : cx - 1;
            int y1 = bottom ? cy + 1 : cy - inner;
            int y2 = bottom ? cy + inner : cy - 1;
            float mx = (x1 + x2 + 1) / 2.0f;
            float my = (y1 + y2 + 1) / 2.0f;
            if (slice < actives.size()) {
                icon(g, new ItemStack(actives.get(slice).icon()), cx, cy, inner, x1, x2, y1, y2, mx, my);
            } else {
                // Aún sin habilidad: un signo de interrogación apagado
                g.pose().pushPose();
                g.pose().translate(mx, my, 0.0f);
                g.pose().scale(1.5f, 1.5f, 1.0f);
                g.drawCenteredString(minecraft.font, "?", 0, -4, 0xFF4A4C44);
                g.pose().popPose();
            }
        }

        // Todo lo que sigue va por encima de los iconos (los objetos se dibujan con adelanto de profundidad)
        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 300.0f);

        if (remaining > 0) {
            // La recarga: una sombra que se retira en círculo sobre la rebanada elegida
            boolean right = index == 0 || index == 1;
            boolean bottom = index == 1 || index == 2;
            int x1 = right ? cx + 1 : cx - inner;
            int x2 = right ? cx + inner : cx - 1;
            int y1 = bottom ? cy + 1 : cy - inner;
            int y2 = bottom ? cy + inner : cy - 1;
            float mx = (x1 + x2 + 1) / 2.0f;
            float my = (y1 + y2 + 1) / 2.0f;
            float fraction = Math.min(1.0f, (remaining - delta.getGameTimeDeltaPartialTick(false)) / ClientAbilities.total(index));
            for (int py = y1; py <= y2; py++) {
                for (int px = x1; px <= x2; px++) {
                    float dxc = px - cx;
                    float dyc = py - cy;
                    if (dxc * dxc + dyc * dyc > (float) inner * inner) {
                        continue;
                    }
                    float angle = (float) (Math.atan2(px + 0.5f - mx, -(py + 0.5f - my)) / Mth.TWO_PI);
                    if (angle < 0.0f) {
                        angle += 1.0f;
                    }
                    if (angle < fraction) {
                        g.fill(px, py, px + 1, py + 1, 0xB0000000);
                    }
                }
            }
            String seconds = String.valueOf((remaining + 19) / 20);
            g.drawCenteredString(minecraft.font, seconds, Math.round(mx), Math.round(my) - 4, 0xFFE4E0D0);
        }

        // El aro (el color dice si está lista), con borde interior y exterior suavizados
        int ring = remaining > 0 ? 0xFF3A3524 : flash > 0 ? 0xFFB8F08A : 0xFF79AE4B;
        annulus(g, cx, cy, RADIUS, inner, ring);
        g.pose().popPose();
    }

    // La imagen de una habilidad llenando una rebanada: el objeto se agranda y se recorta por el círculo (por bandas de filas)
    private static void icon(GuiGraphics g, ItemStack stack, int cx, int cy, int inner, int x1, int x2, int y1, int y2, float mx, float my) {
        for (int py = y1; py <= y2; py++) {
            // La fila más alejada del centro del círculo dentro de la banda manda (así no se sale del círculo)
            double dy = Math.max(Math.abs(py - cy), Math.abs(py + 1 - cy));
            double half = Math.sqrt(Math.max(0.0, (double) inner * inner - dy * dy));
            int hx = (int) Math.floor(half);
            int sx1 = Math.max(x1, cx - hx);
            int sx2 = Math.min(x2, cx + hx);
            if (sx2 < sx1) {
                continue;
            }
            g.enableScissor(sx1, py, sx2 + 1, py + 1);
            g.pose().pushPose();
            g.pose().translate(mx, my, 0.0f);
            g.pose().scale(ICON_SCALE, ICON_SCALE, 1.0f);
            g.renderItem(stack, -8, -8);
            g.pose().popPose();
            g.disableScissor();
        }
    }

    // Un píxel con parte de su opacidad (para suavizar los bordes)
    private static void pixel(GuiGraphics g, int x, int y, int color, float coverage) {
        int alpha = Math.round((color >>> 24) * Mth.clamp(coverage, 0.0f, 1.0f));
        if (alpha > 0) {
            g.fill(x, y, x + 1, y + 1, (alpha << 24) | (color & 0xFFFFFF));
        }
    }

    // Un círculo relleno de radio r, con un color distinto en cada cuarto (arriba-izquierda, arriba-derecha, abajo-izquierda, abajo-
    // derecha) y el borde suavizado. El centro es el píxel (cx, cy)
    private static void disc(GuiGraphics g, int cx, int cy, int r, int topLeft, int topRight, int bottomLeft, int bottomRight) {
        int solid = r - 1;
        for (int dy = -r - 1; dy <= r + 1; dy++) {
            int y = cy + dy;
            boolean top = dy < 0;
            int fullHalf = Math.abs(dy) <= solid ? (int) Math.floor(Math.sqrt((double) solid * solid - (double) dy * dy)) : -1;
            if (fullHalf >= 0) {
                g.fill(cx - fullHalf, y, cx, y + 1, top ? topLeft : bottomLeft);
                g.fill(cx, y, cx + fullHalf + 1, y + 1, top ? topRight : bottomRight);
            }
            // Los píxeles del borde, de dentro afuera, con su cobertura
            for (int dx = fullHalf + 1; dx <= r + 1; dx++) {
                float coverage = r + 0.5f - (float) Math.sqrt((double) dx * dx + (double) dy * dy);
                if (coverage <= 0.0f) {
                    break;
                }
                pixel(g, cx + dx, y, top ? topRight : bottomRight, coverage);
                pixel(g, cx - dx, y, top ? topLeft : bottomLeft, coverage);
            }
        }
    }

    // Un aro entre los radios inner y outer, con los dos bordes suavizados
    private static void annulus(GuiGraphics g, int cx, int cy, int outer, int inner, int color) {
        for (int dy = -outer - 1; dy <= outer + 1; dy++) {
            for (int dx = -outer - 1; dx <= outer + 1; dx++) {
                float dist = (float) Math.sqrt((double) dx * dx + (double) dy * dy);
                if (dist < inner - 0.5f || dist > outer + 0.5f) {
                    continue;
                }
                float coverage = Mth.clamp(outer + 0.5f - dist, 0.0f, 1.0f) * Mth.clamp(dist - inner + 0.5f, 0.0f, 1.0f);
                pixel(g, cx + dx, cy + dy, color, coverage);
            }
        }
    }
}
