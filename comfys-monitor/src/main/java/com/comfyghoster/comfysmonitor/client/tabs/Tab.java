package com.comfyghoster.comfysmonitor.client.tabs;

import java.util.List;

import com.comfyghoster.comfysmonitor.client.Look;
import com.comfyghoster.comfysmonitor.client.MonitorScreen;
import com.comfyghoster.comfysmonitor.core.Snapshot;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

// Una pestaña del panel. Cada una sabe cuánto mide (para la barra de desplazamiento), cómo dibujarse y qué hacer con un clic.
// "abstract" = es un molde: no se usa tal cual, sino a través de sus hijas (SummaryTab, ModsTab...), que rellenan lo que falta.
// Las pestañas solo dibujan las filas que se ven (las de fuera se saltan) y guardan sus textos ya preparados mientras el resumen no cambie
public abstract class Tab {
    protected final MonitorScreen ui;

    protected Tab(MonitorScreen ui) {
        this.ui = ui;
    }

    public abstract String key();

    public abstract ItemStack icon();

    // El texto pequeño bajo el nombre de la pestaña (p. ej. "62 FPS")
    public abstract String badge(Snapshot s);

    // La línea bajo el título grande
    public abstract String subtitle(Snapshot s);

    // Alto total del contenido (para el desplazamiento)
    public abstract int height(Snapshot s, int width);

    // Dibuja el contenido. y0 = dónde empieza (ya desplazado)
    public abstract void render(Snapshot s, int x0, int y0, int x1);

    public boolean click(Snapshot s, double mouseX, double mouseY, int x0, int y0, int x1, int button) {
        return false;
    }

    // Una franja fija arriba de la lista (cabeceras de columnas)
    public int stickyHeight() {
        return 0;
    }

    public void renderSticky(Snapshot s, int x0, int y, int x1) {
    }

    public boolean clickSticky(Snapshot s, double mouseX, double mouseY, int x0, int y, int x1) {
        return false;
    }

    // (lo mismo, sabiendo qué botón del ratón: 0 = izquierdo, 1 = derecho)
    public boolean clickSticky(Snapshot s, double mouseX, double mouseY, int x0, int y, int x1, int button) {
        return clickSticky(s, mouseX, mouseY, x0, y, x1);
    }

    // Algo extra a la derecha del título (botones pequeños)
    public void renderHeaderExtra(Snapshot s, int right, int y) {
    }

    public boolean clickHeaderExtra(double mouseX, double mouseY, int right, int y) {
        return false;
    }

    // Teclas (para las pestañas con un cuadro de texto): devuelve true si se la queda
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return false;
    }

    public boolean charTyped(char c) {
        return false;
    }

    // Llega un resumen nuevo: se olvidan los textos preparados
    public void onSnapshot(Snapshot s) {
    }

    // Se acaba de elegir esta pestaña
    public void onSelected() {
    }

    // ---- Ayudas comunes

    protected GuiGraphics g() {
        return ui.graphics();
    }

    protected Font font() {
        return ui.font();
    }

    protected Look.Theme t() {
        return Look.T;
    }

    protected boolean visible(int y, int h) {
        return ui.visible(y, h);
    }

    protected boolean over(int x0, int y0, int x1, int y1) {
        return ui.mouseInList() && ui.mouseX() >= x0 && ui.mouseX() < x1 && ui.mouseY() >= y0 && ui.mouseY() < y1;
    }

    // Un título de sección (mayúsculas gruesas) con una raya debajo y, a la derecha, una nota pequeña
    protected static final int SECTION_H = 18;

    protected void section(String title, String note, int x0, int y, int x1) {
        if (!visible(y, SECTION_H)) {
            return;
        }
        Look.heading(g(), font(), title, x0 + 2, y + 5, 1.0f, t().header);
        if (note != null && !note.isEmpty()) {
            // (la nota, a la derecha, solo en el sitio que deja el título: así nunca se pisan)
            int room = Math.min((x1 - x0) / 2, x1 - x0 - Look.headingWidth(font(), title) - 16);
            if (room > 30) {
                Look.textRight(g(), font(), Look.fit(font(), note, room), x1 - 2, y + 5, t().subtext);
            }
        }
        g().fill(x0 + 2, y + 15, x1 - 2, y + 16, t().separator);
    }

    // Una "tarjeta" con un número grande: etiqueta arriba, valor y una línea pequeña debajo
    protected static final int TILE_H = 42;

    protected void tile(int x0, int y, int x1, String label, String value, int valueColor, String sub, float meter, int meterColor) {
        if (!visible(y, TILE_H)) {
            return;
        }
        Look.card(g(), x0, y, x1, y + TILE_H);
        g().drawString(font(), Look.fit(font(), label, x1 - x0 - 8), x0 + 5, y + 4, t().subtext, false);
        float scale = font().width(value) * 1.5f <= x1 - x0 - 8 ? 1.5f : 1.0f;
        Look.scaled(g(), font(), value, x0 + 5, y + 15, scale, valueColor, true);
        if (sub != null) {
            g().drawString(font(), Look.fit(font(), sub, x1 - x0 - 8), x0 + 5, y + 29, t().subtext, false);
        }
        if (meter >= 0) {
            Look.meter(g(), x0 + 1, y + TILE_H - 3, x1 - x0 - 2, 2, meter, meterColor);
        }
    }

    // Reparte el ancho en "n" tarjetas con 5 px entre ellas
    protected int tileX(int x0, int x1, int n, int i) {
        int w = (x1 - x0 - (n - 1) * 5) / n;
        return x0 + i * (w + 5);
    }

    protected int tileW(int x0, int x1, int n) {
        return (x1 - x0 - (n - 1) * 5) / n;
    }

    // Una nota: cuadro verde suave con una rayita verde a la izquierda (o ámbar si es un aviso)
    protected int noteHeight(List<FormattedCharSequence> lines) {
        return lines.size() * 10 + 10;
    }

    protected void note(List<FormattedCharSequence> lines, int x0, int y, int x1, boolean warning) {
        int h = noteHeight(lines);
        if (!visible(y, h)) {
            return;
        }
        g().fill(x0 + 2, y + 2, x1 - 2, y + h - 2, warning ? t().warnSoft : t().note);
        g().fill(x0 + 2, y + 2, x0 + 4, y + h - 2, warning ? t().warn : t().accent);
        int ly = y + 6;
        for (FormattedCharSequence line : lines) {
            g().drawString(font(), line, x0 + 9, ly, t().header, false);
            ly += 10;
        }
    }

    protected List<FormattedCharSequence> wrap(String text, int width) {
        return font().split(Component.literal(text), width);
    }

    // El fondo de una fila al pasar el ratón (verde suave con borde verde), que aparece poco a poco
    protected void rowHover(String key, boolean inside, int x0, int y, int x1, int h) {
        float a = ui.hover(key, inside);
        if (a > 0.01f) {
            g().fill(x0, y, x1, y + h, Look.withAlpha(t().accent, a));
            g().fill(x0 + 1, y + 1, x1 - 1, y + h - 1, Look.withAlpha(t().rowHover, a));
        }
    }
}
