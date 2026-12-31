package com.comfyghoster.comfyshud.client.settings;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.lwjgl.glfw.GLFW;

import com.comfyghoster.comfyshud.client.AtlasMap;
import com.comfyghoster.comfyshud.client.HudLayout;
import com.comfyghoster.comfyshud.client.HudLayout.Box;
import com.comfyghoster.comfyshud.client.HudLayout.Element;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

// EL EDITOR DEL HUD: se ve la partida con el HUD de verdad y cada pieza se arrastra con el ratón, en vivo. El tamaño se
// cambia de 1 en 1 % con la rueda, arrastrando la barra del panel o escribiéndolo (58, 37...); 100 % es el de fábrica. Las flechas la mueven de píxel en píxel y el clic derecho la devuelve a su sitio de fábrica. Al arrastrar se pega a los márgenes,
// al centro de la pantalla y a los bordes de las otras piezas (con una línea guía). Esta pantalla solo dibuja los marcos y los botones: las
// piezas las dibuja el HUD de siempre (HudLayout.editing hace que se vean todas, también las que ahora no tocarían)
public class HudEditorScreen extends Screen {
    private static final int BUTTON_W = 96;
    private static final int BUTTON_H = 20;
    private static final float SNAP = 4.0f;
    private static final int GREEN = 0xFF6CC349;
    private static final int GUIDE = 0xB0B8F08A;

    private final Screen parent;
    private final Map<Element, HudLayout.Place> before = HudLayout.snapshot();
    // La fila del tamaño: [-] barra [+] y la casilla para escribirlo
    private static final int ROW_H = 16;
    private static final int STEP_W = 18;
    private static final int TRACK_W = 170;
    private static final int FIELD_W = 50;

    private Element selected;
    // Lo que se está escribiendo en la casilla del tamaño (null = nada) y el tamaño que tenía antes
    private String typing;
    private int beforeTyping;
    private boolean sliding;
    private boolean dragging;
    private double grabX;
    private double grabY;
    private float guideX = Float.NaN;
    private float guideY = Float.NaN;

    public HudEditorScreen(Screen parent) {
        super(Component.translatable("comfyshud.hud_editor.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        HudLayout.setEditing(true);
    }

    @Override
    public void removed() {
        HudLayout.setEditing(false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // Sin fondo ni desenfoque: hay que ver la partida y el HUD tal cual
    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
    }

    private static List<Element> elements() {
        List<Element> out = new ArrayList<>(List.of(Element.values()));
        if (!AtlasMap.available()) {
            out.remove(Element.MAP);
        }
        // Las piezas apagadas en los ajustes no se ven: tampoco se pueden coger
        out.removeIf(element -> HudLayout.shown(element) == null);
        return out;
    }

    private static Element at(double x, double y) {
        Element found = null;
        for (Element element : elements()) {
            Box box = HudLayout.shown(element);
            // (si dos se pisan, la más pequeña: la grande siempre se puede coger por otro lado)
            if (box != null && box.contains(x, y)
                    && (found == null || box.width() * box.height() < HudLayout.shown(found).width() * HudLayout.shown(found).height())) {
                found = element;
            }
        }
        return found;
    }

    private int buttonX(int index) {
        return width / 2 - (BUTTON_W * 3 + 12) / 2 + index * (BUTTON_W + 6);
    }

    private int buttonY() {
        return height / 2 + 14;
    }

    private int buttonAt(double x, double y) {
        for (int i = 0; i < 3; i++) {
            if (x >= buttonX(i) && x < buttonX(i) + BUTTON_W && y >= buttonY() && y < buttonY() + BUTTON_H) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.pose().pushPose();
        // Por delante de todo el HUD (los objetos de la hotbar y el retrato se dibujan más cerca de la cámara)
        g.pose().translate(0.0f, 0.0f, 700.0f);
        Element over = dragging ? selected : sliding || buttonAt(mouseX, mouseY) >= 0 || rowPart(mouseX, mouseY) >= 0 ? null : at(mouseX, mouseY);
        if (dragging) {
            if (!Float.isNaN(guideX)) {
                g.fill(Math.round(guideX), 0, Math.round(guideX) + 1, height, GUIDE);
            }
            if (!Float.isNaN(guideY)) {
                g.fill(0, Math.round(guideY), width, Math.round(guideY) + 1, GUIDE);
            }
        }
        for (Element element : elements()) {
            Box box = HudLayout.shown(element);
            if (box == null) {
                continue;
            }
            boolean active = element == over || element == selected;
            int x0 = Math.round(box.x()) - 2;
            int y0 = Math.round(box.y()) - 2;
            int x1 = Math.round(box.right()) + 2;
            int y1 = Math.round(box.bottom()) + 2;
            if (element == over) {
                g.fill(x0, y0, x1, y1, 0x306CC349);
            }
            g.renderOutline(x0, y0, x1 - x0, y1 - y0, element == selected ? GREEN : active ? 0xFFFFFFFF : 0x90FFFFFF);
            if (active) {
                // El nombre y el tamaño, debajo o encima según haya sitio
                Component label = Component.translatable("comfyshud.hud_editor." + element.id()).append(" · " + HudLayout.percent(element) + " %");
                int w = font.width(label) + 8;
                int lx = Mth.clamp((x0 + x1 - w) / 2, 2, Math.max(2, width - w - 2));
                int ly = y1 + 16 < height ? y1 + 2 : y0 - 15;
                g.fill(lx, ly, lx + w, ly + 13, 0xE01E1E1F);
                g.drawString(font, label, lx + 4, ly + 3, element == selected ? 0xFFB8F08A : 0xFFFFFFFF, false);
            }
        }
        panel(g, mouseX, mouseY);
        g.pose().popPose();
    }

    // Las instrucciones y los botones, en el centro (donde no hay HUD). Mientras se arrastra se esconden para no estorbar
    private void panel(GuiGraphics g, int mouseX, int mouseY) {
        if (dragging) {
            return;
        }
        List<net.minecraft.util.FormattedCharSequence> help = font.split(Component.translatable("comfyshud.hud_editor.help"), 290);
        int top = rowY() - 14 - help.size() * 10 - 26;
        g.fill(width / 2 - 158, top, width / 2 + 158, buttonY() + BUTTON_H + 8, 0xD01E1E1F);
        g.drawCenteredString(font, title, width / 2, top + 7, 0xFFB8F08A);
        int y = top + 21;
        for (net.minecraft.util.FormattedCharSequence line : help) {
            g.drawCenteredString(font, line, width / 2, y, 0xFFE8E8E8);
            y += 10;
        }
        sizeRow(g, mouseX, mouseY);
        int hovered = buttonAt(mouseX, mouseY);
        String[] names = { "reset", "cancel", "done" };
        for (int i = 0; i < 3; i++) {
            SettingsScreen.drawButton(g, buttonX(i), buttonY(), BUTTON_W, BUTTON_H, hovered == i ? 1.0f : 0.0f, 0.0f, i == 2, true);
            Component text = Component.translatable("comfyshud.hud_editor." + names[i]);
            g.drawString(font, text, buttonX(i) + (BUTTON_W - font.width(text)) / 2, buttonY() + 5, i == 2 ? 0xFFFFFFFF : SettingsScreen.textColor(),
                    false);
        }
    }

    // ---- El tamaño exacto de la pieza elegida

    private int rowX() {
        return width / 2 - (STEP_W * 2 + TRACK_W + FIELD_W + 12) / 2;
    }

    private int rowY() {
        return buttonY() - ROW_H - 10;
    }

    private void sizeRow(GuiGraphics g, int mouseX, int mouseY) {
        Component label = selected == null ? Component.translatable("comfyshud.hud_editor.pick")
                : Component.translatable("comfyshud.hud_editor.size", Component.translatable("comfyshud.hud_editor." + selected.id()));
        g.drawCenteredString(font, label, width / 2, rowY() - 13, selected == null ? 0xFFA8A8A8 : 0xFFB8F08A);
        if (selected == null) {
            return;
        }
        int x = rowX();
        int y = rowY();
        int part = rowPart(mouseX, mouseY);
        for (int i = 0; i < 2; i++) {
            int bx = i == 0 ? x : x + STEP_W + TRACK_W + 8;
            SettingsScreen.drawButton(g, bx, y, STEP_W, ROW_H, part == i * 2 ? 1.0f : 0.0f, 0.0f, false, true);
            g.drawString(font, i == 0 ? "-" : "+", bx + (STEP_W - 5) / 2, y + 3, SettingsScreen.textColor(), false);
        }
        // La barra: el 100 % queda justo en medio (con una marca)
        int tx = x + STEP_W + 4;
        int middle = y + ROW_H / 2;
        int knob = tx + Math.round(track(HudLayout.percent(selected)) * TRACK_W);
        g.fill(tx, middle - 2, tx + TRACK_W, middle + 2, 0xFF3A3B3D);
        g.fill(tx, middle - 2, knob, middle + 2, GREEN);
        g.fill(tx + TRACK_W / 2, middle - 5, tx + TRACK_W / 2 + 1, middle + 5, 0xFFA8A8A8);
        g.fill(knob - 3, middle - 6, knob + 3, middle + 6, 0xFF1E1E1F);
        g.fill(knob - 2, middle - 5, knob + 2, middle + 5, sliding || part == 1 ? 0xFFFFFFFF : 0xFFD8D8D8);
        // La casilla
        int fx = tx + TRACK_W + STEP_W + 8;
        g.fill(fx, y, fx + FIELD_W, y + ROW_H, typing != null ? GREEN : part == 3 ? 0xFFFFFFFF : 0xFF8A8A8A);
        g.fill(fx + 1, y + 1, fx + FIELD_W - 1, y + ROW_H - 1, 0xFF131314);
        String text = typing != null ? typing : String.valueOf(HudLayout.percent(selected));
        g.drawString(font, "%", fx + FIELD_W - 11, y + 4, 0xFFA8A8A8, false);
        g.drawString(font, text, fx + FIELD_W - 15 - font.width(text), y + 4, 0xFFFFFFFF, false);
        if (typing != null && net.minecraft.Util.getMillis() / 400L % 2L == 0L) {
            g.fill(fx + FIELD_W - 14, y + 3, fx + FIELD_W - 13, y + ROW_H - 3, 0xFFFFFFFF);
        }
    }

    // Qué hay bajo el ratón en la fila: 0 = menos, 1 = la barra, 2 = más, 3 = la casilla, -1 = nada
    private int rowPart(double x, double y) {
        if (selected == null || y < rowY() || y >= rowY() + ROW_H) {
            return -1;
        }
        double at = x - rowX();
        return at < 0 ? -1 : at < STEP_W ? 0 : at < STEP_W + TRACK_W + 8 ? 1 : at < STEP_W * 2 + TRACK_W + 8 ? 2
                : at >= STEP_W * 2 + TRACK_W + 12 && at < STEP_W * 2 + TRACK_W + 12 + FIELD_W ? 3 : -1;
    }

    // Del porcentaje al sitio en la barra (0 a 1) y al revés: la primera mitad va del mínimo al 100 % y la segunda, del 100 % al máximo
    private static float track(int percent) {
        return percent <= 100 ? 0.5f * (percent - HudLayout.MIN_PERCENT) / (100 - HudLayout.MIN_PERCENT)
                : 0.5f + 0.5f * (percent - 100) / (HudLayout.MAX_PERCENT - 100);
    }

    private void slide(double x) {
        float t = Mth.clamp((float) (x - rowX() - STEP_W - 4) / TRACK_W, 0.0f, 1.0f);
        HudLayout.setPercent(selected, Math.round(t <= 0.5f ? Mth.lerp(t * 2.0f, HudLayout.MIN_PERCENT, 100)
                : Mth.lerp(t * 2.0f - 1.0f, 100, HudLayout.MAX_PERCENT)));
    }

    private void step(Element element, int direction) {
        HudLayout.setPercent(element, HudLayout.percent(element) + direction * (hasShiftDown() ? 10 : 1));
        click(direction > 0 ? 1.4f : 1.1f);
    }

    private void startTyping(String text) {
        if (typing == null) {
            beforeTyping = HudLayout.percent(selected);
        }
        typing = text;
        applyTyping(false);
    }

    // Se ve al momento mientras se escribe (si ya es un tamaño válido); al terminar, lo que se pase de los límites se ajusta a ellos
    private void applyTyping(boolean finish) {
        if (typing == null) {
            return;
        }
        int value = typing.isEmpty() ? 0 : Integer.parseInt(typing);
        if (value >= HudLayout.MIN_PERCENT || finish && value > 0) {
            HudLayout.setPercent(selected, value);
        } else {
            HudLayout.setPercent(selected, beforeTyping);
        }
        if (finish) {
            typing = null;
        }
    }

    @Override
    public boolean charTyped(char character, int modifiers) {
        // Con una pieza elegida basta con empezar a escribir el número
        if (selected == null || dragging || character < '0' || character > '9') {
            return false;
        }
        if (typing == null || typing.length() < 3) {
            startTyping((typing == null ? "" : typing) + character);
        }
        return true;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        applyTyping(true);
        int part = rowPart(x, y);
        if (part >= 0) {
            if (part == 1) {
                sliding = true;
                slide(x);
            } else if (part == 3) {
                startTyping("");
            } else {
                step(selected, part - 1);
            }
            return true;
        }
        int pressed = buttonAt(x, y);
        if (pressed >= 0) {
            click(1.0f);
            if (pressed == 0) {
                HudLayout.resetAll();
                selected = null;
            } else {
                if (pressed == 1) {
                    HudLayout.restore(before);
                }
                onClose();
            }
            return true;
        }
        selected = at(x, y);
        if (selected == null) {
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            HudLayout.reset(selected);
            click(0.7f);
        } else if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            Box box = HudLayout.shown(selected);
            dragging = true;
            grabX = x - box.x();
            grabY = y - box.y();
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dragX, double dragY) {
        if (sliding) {
            slide(x);
            return true;
        }
        Box box = selected == null ? null : HudLayout.shown(selected);
        if (!dragging || box == null) {
            return false;
        }
        float nx = (float) (x - grabX);
        float ny = (float) (y - grabY);
        guideX = Float.NaN;
        guideY = Float.NaN;
        // Mayúsculas: sin imán
        if (!hasShiftDown()) {
            List<Float> columns = new ArrayList<>(List.of(width / 2.0f));
            List<Float> lines = new ArrayList<>(List.of(height / 2.0f));
            for (Element element : elements()) {
                Box other = element == selected ? null : HudLayout.shown(element);
                if (other != null) {
                    columns.addAll(List.of(other.x(), other.x() + other.width() / 2.0f, other.right()));
                    lines.addAll(List.of(other.y(), other.y() + other.height() / 2.0f, other.bottom()));
                }
            }
            float[] sx = magnet(nx, box.width(), columns);
            float[] sy = magnet(ny, box.height(), lines);
            nx = sx[0];
            guideX = sx[1];
            ny = sy[0];
            guideY = sy[1];
        }
        HudLayout.moveTo(selected, nx, ny, width, height);
        return true;
    }

    // Si el principio, el centro o el final de la pieza queda cerca de una de las líneas, se pega a ella: { sitio nuevo, línea (o NaN) }
    private static float[] magnet(float start, float size, List<Float> targets) {
        float best = SNAP;
        float[] out = { start, Float.NaN };
        for (float target : targets) {
            for (float part : new float[] { 0.0f, size / 2.0f, size }) {
                float distance = Math.abs(start + part - target);
                if (distance < best) {
                    best = distance;
                    out = new float[] { target - part, target };
                }
            }
        }
        return out;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        dragging = false;
        sliding = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        applyTyping(true);
        Element element = dragging || rowPart(x, y) >= 0 ? selected : at(x, y);
        double scroll = scrollY != 0 ? scrollY : scrollX;
        if (element != null && scroll != 0) {
            selected = element;
            step(element, scroll > 0 ? 1 : -1);
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (typing != null) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                applyTyping(true);
                return true;
            }
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                HudLayout.setPercent(selected, beforeTyping);
                typing = null;
                return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                startTyping(typing.isEmpty() ? "" : typing.substring(0, typing.length() - 1));
                return true;
            }
        }
        Box box = selected == null ? null : HudLayout.shown(selected);
        int dx = key == GLFW.GLFW_KEY_LEFT ? -1 : key == GLFW.GLFW_KEY_RIGHT ? 1 : 0;
        int dy = key == GLFW.GLFW_KEY_UP ? -1 : key == GLFW.GLFW_KEY_DOWN ? 1 : 0;
        if (box != null && (dx != 0 || dy != 0)) {
            HudLayout.moveTo(selected, box.x() + dx, box.y() + dy, width, height);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    // Escape o "Listo": se guarda. ("Cancelar" ha devuelto antes todo a como estaba)
    @Override
    public void onClose() {
        applyTyping(true);
        HudLayout.save();
        minecraft.setScreen(parent);
    }

    private void click(float pitch) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.4f));
    }

    // Para las pruebas (DevLayoutShot)
    public void devSelect(Element element) {
        selected = element;
    }
}
