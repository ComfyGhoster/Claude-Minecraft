package com.comfyghoster.comfysatlas.client.screen;

import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

// EL MENÚ DEL CLIC DERECHO del mapa: un trocito de pergamino con las opciones a tinta. Se abre junto al ratón, sin salirse del mapa
final class MapMenu {
    private static final int ROW = 14;

    // action null = opción apagada (se ve, pero no se puede elegir)
    record Option(Component label, Runnable action) {
    }

    private final Font font;
    private final List<Option> options;
    private final int x, y, w, h;

    // (left, top, right, bottom: el rectángulo del mapa)
    MapMenu(Font font, List<Option> options, int mouseX, int mouseY, int left, int top, int right, int bottom) {
        this.font = font;
        this.options = options;
        w = options.stream().mapToInt(o -> font.width(o.label())).max().orElse(0) + 16;
        h = options.size() * ROW + 6;
        x = Math.max(left, Math.min(mouseX, right - w));
        y = Math.max(top, Math.min(mouseY, bottom - h));
    }

    void render(GuiGraphics g, int mouseX, int mouseY) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.fill(x + 2, y + 3, x + w + 2, y + h + 3, 0x55000000);
        BookArt.tile(g, BookArt.PAPER, x, y, w, h, 64);
        g.renderOutline(x, y, w, h, 0xFF3B2A1A);
        g.renderOutline(x + 1, y + 1, w - 2, h - 2, 0x50A07A45);
        int hover = indexAt(mouseX, mouseY);
        for (int i = 0; i < options.size(); i++) {
            Option option = options.get(i);
            int top = y + 3 + i * ROW;
            boolean over = i == hover && option.action() != null;
            if (over) {
                g.fill(x + 3, top, x + w - 3, top + ROW, 0x408A5A20);
            }
            g.drawString(font, option.label(), x + 8, top + 3, option.action() == null ? BookArt.INK_FADED : over ? BookArt.INK_RED : BookArt.INK,
                    false);
        }
        g.pose().popPose();
    }

    private int indexAt(double mouseX, double mouseY) {
        if (mouseX < x || mouseX >= x + w || mouseY < y + 3 || mouseY >= y + h - 3) {
            return -1;
        }
        return (int) (mouseY - y - 3) / ROW;
    }

    boolean contains(double mouseX, double mouseY) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    // La opción bajo el ratón, o null si no hay ninguna que se pueda elegir
    Runnable actionAt(double mouseX, double mouseY) {
        int i = indexAt(mouseX, mouseY);
        return i < 0 || i >= options.size() ? null : options.get(i).action();
    }

    // (para las pruebas: el centro de una opción)
    int[] center(int index) {
        return new int[] { x + w / 2, y + 3 + index * ROW + ROW / 2 };
    }
}
