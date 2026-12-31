package com.comfyghoster.comfysfirstperson.client;

import java.util.ArrayList;
import java.util.List;

import com.comfyghoster.comfysfirstperson.ComfysFirstPerson;
import com.comfyghoster.comfysfirstperson.Config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.common.ModConfigSpec;

// EL EDITOR EN VIVO DE LAS MANOS: un panel a la izquierda con deslizadores (estilo Bedrock de Comfy's: verde, botones planos con relieve) y
// el juego visible detrás, en primera persona, para ver las manos mientras se ajustan. Mientras arrastras un deslizador, solo se ve él (el
// resto del panel se esconde). Los cambios se aplican al instante; "Hecho" los guarda y "Restablecer" vuelve a los de serie
public class HandEditorScreen extends Screen {
    private static final int GREEN = 0xFF3C8527;
    private static final int GREEN_DARK = 0xFF2A5E1B;
    private static final int PANEL = 0xCC1E2420;
    private static final int TEXT = 0xFFEFF5EA;
    private static final int PANEL_W = 190;
    private int rowH = 26;
    // (en ventanas bajas todo el panel se encoge lo justo: antes, con las manos por separado, los botones quedaban fuera de la pantalla)
    private float scale = 1.0f;

    private record Row(String key, ModConfigSpec.DoubleValue value, double min, double max) {
    }

    private final Screen parent;
    private final List<Row> rows = new ArrayList<>();
    private int dragging = -1;
    private net.minecraft.client.CameraType previousCamera;

    public HandEditorScreen(Screen parent) {
        super(Component.translatable("comfysfirstperson.editor.title"));
        this.parent = parent;
    }

    private void buildRows() {
        rows.clear();
        boolean separate = Config.SEPARATE_HANDS.get();
        rows.add(new Row(separate ? "comfysfirstperson.editor.right_x" : "comfysfirstperson.editor.x", Config.HAND_X, -8, 8));
        rows.add(new Row(separate ? "comfysfirstperson.editor.right_y" : "comfysfirstperson.editor.y", Config.HAND_Y, -8, 8));
        rows.add(new Row(separate ? "comfysfirstperson.editor.right_z" : "comfysfirstperson.editor.z", Config.HAND_Z, -8, 8));
        if (separate) {
            rows.add(new Row("comfysfirstperson.editor.left_x", Config.LEFT_X, -8, 8));
            rows.add(new Row("comfysfirstperson.editor.left_y", Config.LEFT_Y, -8, 8));
            rows.add(new Row("comfysfirstperson.editor.left_z", Config.LEFT_Z, -8, 8));
        }
        rows.add(new Row("comfysfirstperson.editor.spread", Config.HAND_SPREAD, 0, 4));
        rows.add(new Row("comfysfirstperson.editor.separation", Config.ARM_SEPARATION, 0, 4));
        rows.add(new Row("comfysfirstperson.editor.item_size", Config.ITEM_SIZE, 0.5, 1.5));
        rows.add(new Row("comfysfirstperson.editor.size", Config.HAND_SIZE, 0.5, 1.2));
        rows.add(new Row("comfysfirstperson.editor.height", Config.HAND_HEIGHT, -1, 2));
        rows.add(new Row("comfysfirstperson.editor.distance", Config.HAND_DISTANCE, 0, 4));
        rows.add(new Row("comfysfirstperson.editor.sway", Config.SWAY, 0, 2));
    }

    // (las filas se ajustan al alto de la ventana para que quepan todas y los botones)
    private void fit() {
        rowH = Mth.clamp((height - top() - 114) / Math.max(1, rows.size()), 18, 26);
        scale = Math.min(1.0f, height / (float) (panelBottom() + 4));
    }

    private int panelBottom() {
        return buttonsY() + 50;
    }

    @Override
    protected void init() {
        buildRows();
        fit();
        Minecraft mc = Minecraft.getInstance();
        if (previousCamera == null) {
            previousCamera = mc.options.getCameraType();
            mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        // (sin fondo: el juego se ve detrás)
    }

    private int top() {
        return 12;
    }

    private int buttonsY() {
        return top() + 28 + rows.size() * rowH + 30;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        if (minecraft != null && minecraft.level == null) {
            // (desde el menú principal no hay juego detrás)
            renderPanorama(g, partial);
        }
        g.pose().pushPose();
        g.pose().scale(scale, scale, 1.0f);
        renderPanel(g, Math.round(mouseX / scale), Math.round(mouseY / scale));
        g.pose().popPose();
        super.render(g, mouseX, mouseY, partial);
    }

    private void renderPanel(GuiGraphics g, int mouseX, int mouseY) {
        int x0 = 10;
        int y0 = top();
        if (dragging < 0) {
            int h = panelBottom() - y0;
            g.fill(x0 - 4, y0 - 4, x0 + PANEL_W + 4, y0 + h, PANEL);
            g.fill(x0 - 4, y0 - 4, x0 + PANEL_W + 4, y0 + 18, GREEN);
            g.drawString(font, title, x0 + 4, y0 + 2, 0xFFFFFFFF, true);
            // Interruptor: manos por separado
            int ty = y0 + 24;
            boolean separate = Config.SEPARATE_HANDS.get();
            g.drawString(font, Component.translatable("comfysfirstperson.editor.separate"), x0 + 4, ty + 3, TEXT, false);
            drawToggle(g, x0 + PANEL_W - 34, ty, separate);
        }
        for (int i = 0; i < rows.size(); i++) {
            if (dragging >= 0 && dragging != i) {
                continue;
            }
            Row row = rows.get(i);
            int ry = y0 + 28 + 18 + i * rowH;
            if (dragging == i) {
                g.fill(x0 - 4, ry - 4, x0 + PANEL_W + 4, ry + rowH - 2, PANEL);
            }
            double v = row.value.get();
            g.drawString(font, Component.translatable(row.key), x0 + 4, ry, TEXT, false);
            String num = String.format("%.2f", v);
            g.drawString(font, num, x0 + PANEL_W - 4 - font.width(num), ry, TEXT, false);
            int bx = x0 + 4;
            int bw = PANEL_W - 8;
            int by = ry + 11;
            g.fill(bx, by, bx + bw, by + 4, 0xFF0D100E);
            float f = (float) ((v - row.min) / (row.max - row.min));
            int fx = bx + Math.round(f * bw);
            g.fill(bx, by, fx, by + 4, GREEN);
            g.fill(fx - 3, by - 3, fx + 3, by + 7, 0xFFFFFFFF);
            g.fill(fx - 3, by + 5, fx + 3, by + 7, 0xFFB5B5B5);
        }
        if (dragging < 0) {
            int by = buttonsY();
            drawButton(g, x0 + 4, by, 86, Component.translatable("comfysfirstperson.editor.reset"), false, mouseX, mouseY);
            drawButton(g, x0 + PANEL_W - 90, by, 86, Component.translatable("comfysfirstperson.editor.done"), true, mouseX, mouseY);
            // (todas las demás opciones: sin Comfy's HUD no había otra forma de llegar a ellas que editar el archivo)
            drawButton(g, x0 + 4, by + 24, PANEL_W - 8, Component.translatable("comfysfirstperson.editor.all"), false, mouseX, mouseY);
        }
    }

    private void drawToggle(GuiGraphics g, int x, int y, boolean on) {
        g.fill(x, y, x + 30, y + 14, on ? GREEN : 0xFF555555);
        g.fill(x, y + 12, x + 30, y + 14, on ? GREEN_DARK : 0xFF333333);
        g.drawString(font, on ? "I" : "O", on ? x + 6 : x + 20, y + 3, 0xFFFFFFFF, false);
    }

    private void drawButton(GuiGraphics g, int x, int y, int w, Component text, boolean primary, int mx, int my) {
        boolean over = mx >= x && mx < x + w && my >= y && my < y + 20;
        int face = primary ? (over ? 0xFF4C9E35 : GREEN) : (over ? 0xFF6B6B6B : 0xFF555555);
        int shade = primary ? GREEN_DARK : 0xFF333333;
        g.fill(x, y, x + w, y + 20, 0xFF111111);
        g.fill(x + 1, y + 1, x + w - 1, y + 17, face);
        g.fill(x + 1, y + 17, x + w - 1, y + 19, shade);
        g.drawCenteredString(font, text, x + w / 2, y + 6, 0xFFFFFFFF);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double mx = mouseX / scale;
        double my = mouseY / scale;
        int x0 = 10;
        int y0 = top();
        // interruptor
        int ty = y0 + 24;
        if (mx >= x0 + PANEL_W - 34 && mx < x0 + PANEL_W - 4 && my >= ty && my < ty + 14) {
            Config.SEPARATE_HANDS.set(!Config.SEPARATE_HANDS.get());
            click();
            buildRows();
            fit();
            return true;
        }
        for (int i = 0; i < rows.size(); i++) {
            int ry = y0 + 28 + 18 + i * rowH;
            if (mx >= x0 && mx < x0 + PANEL_W && my >= ry + 6 && my < ry + 20) {
                dragging = i;
                drag(mx);
                return true;
            }
        }
        int by = buttonsY();
        if (my >= by && my < by + 20) {
            if (mx >= x0 + 4 && mx < x0 + 90) {
                reset();
                click();
                return true;
            }
            if (mx >= x0 + PANEL_W - 90 && mx < x0 + PANEL_W - 4) {
                click();
                onClose();
                return true;
            }
        }
        if (my >= by + 24 && my < by + 44 && mx >= x0 + 4 && mx < x0 + PANEL_W - 4) {
            click();
            ModList.get().getModContainerById(ComfysFirstPerson.MODID)
                    .ifPresent(mod -> Minecraft.getInstance().setScreen(new ConfigurationScreen(mod, this)));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging >= 0) {
            drag(mx / scale);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        dragging = -1;
        return super.mouseReleased(mx, my, button);
    }

    private void drag(double mx) {
        Row row = rows.get(dragging);
        double f = Mth.clamp((mx - 14) / (PANEL_W - 8), 0.0, 1.0);
        double v = row.min + f * (row.max - row.min);
        row.value.set(Math.round(v * 20.0) / 20.0);
    }

    private void reset() {
        for (ModConfigSpec.DoubleValue v : List.of(Config.HAND_X, Config.HAND_Y, Config.HAND_Z, Config.LEFT_X, Config.LEFT_Y, Config.LEFT_Z,
                Config.HAND_SPREAD, Config.ARM_SEPARATION, Config.ITEM_SIZE, Config.HAND_SIZE, Config.HAND_HEIGHT, Config.HAND_DISTANCE, Config.SWAY)) {
            v.set(v.getDefault());
        }
    }

    private void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    // Se cierre como se cierre (Hecho, Esc, morir, desconectarse...): se guarda y vuelve la vista de antes
    @Override
    public void removed() {
        dragging = -1;
        Config.SPEC.save();
        if (previousCamera != null) {
            Minecraft.getInstance().options.setCameraType(previousCamera);
            previousCamera = null;
        }
    }
}
