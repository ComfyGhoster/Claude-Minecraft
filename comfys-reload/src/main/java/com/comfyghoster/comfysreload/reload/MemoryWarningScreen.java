package com.comfyghoster.comfysreload.reload;

import java.util.List;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

// El aviso de "no hay memoria para recargar", con el MISMO estilo que la pausa de Comfy's Tales: el juego oscurecido hacia la
// izquierda, barras negras de cine arriba y abajo, el bloque del título a la izquierda (línea pequeña dorada, palabra grande, línea
// fina con un punto de color y una frase) y las opciones solo con letra, que al pasar el ratón se iluminan con una flechita y una
// línea de color. Está dibujado aquí mismo (no usa Tales), así que se ve igual con o sin Tales; si Tales está, se usa el color de
// tu raza
final class MemoryWarningScreen extends Screen {
    private static final int GOLD = 0xE9C873;
    private static final int TEXT = 0xE9E6DA;
    private static final int TEXT_DIM = 0xB5B4A6;

    private final Component message;
    private final Runnable onOk;
    private final Runnable onAnyway;
    private final long openedAt = Util.getMillis();
    private final int accent = accent();
    private int optionsY = Integer.MAX_VALUE;

    MemoryWarningScreen(Component message, Runnable onOk, Runnable onAnyway) {
        super(Component.translatable("comfysreload.guard.title"));
        // (fuera el aviso pequeño de arriba a la derecha: taparía el título)
        net.minecraft.client.Minecraft.getInstance().getToasts().clear();
        this.message = message;
        this.onOk = onOk;
        this.onAnyway = onAnyway;
    }

    // El color de tu raza en Comfy's Tales (por reflexión: Reload funciona sin Tales). Sin Tales, el dorado de humano
    private static int accent() {
        try {
            return (int) Class.forName("com.comfyghoster.comfystales.client.ui.TalesUi").getMethod("accent").invoke(null);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return 0xE2B65A;
        }
    }

    private int left() {
        return Math.max(22, Math.round(width * 0.075f));
    }

    private static int barHeight(int h) {
        return Math.max(12, Math.round(h * 0.07f));
    }

    private int headerY() {
        return barHeight(height) + Math.round(height * 0.09f);
    }

    private float titleScale() {
        return Math.max(2.0f, height / 85.0f);
    }

    private float textScale() {
        return Mth.clamp(height / 255.0f, 1.0f, 1.45f);
    }

    private int textWidth() {
        return Math.round(width * 0.6f);
    }

    private int headerBottom() {
        return headerY() + 12 + Math.round(8 * titleScale()) + 8 + 15;
    }

    private List<FormattedCharSequence> lines() {
        return font.split(message, textWidth());
    }

    @Override
    protected void init() {
        int x = left();
        float scale = textScale();
        int itemH = Math.round(17 * scale);
        // Debajo del texto; si no cabe (pantalla pequeña o letra grande), pegadas a la barra de abajo: siempre se ven
        int bottom = height - barHeight(height) - 6;
        int y = Math.min(headerBottom() + 8 + lines().size() * 11 + 10, bottom - 2 * itemH);
        optionsY = y - 2;
        addRenderableWidget(new Option(Component.translatable("comfysreload.guard.ok"), onOk, x, y, scale, 0));
        addRenderableWidget(new Option(Component.translatable("comfysreload.guard.anyway"), onAnyway, x, y + itemH, scale, 1));
    }

    // Esc = "Entendido" (lo seguro)
    @Override
    public void onClose() {
        onOk.run();
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }

    private float seconds() {
        return (Util.getMillis() - openedAt) / 1000.0f;
    }

    private static float smooth(float x) {
        float c = Mth.clamp(x, 0.0f, 1.0f);
        return c * c * (3.0f - 2.0f * c);
    }

    private static float easeOut(float x) {
        float c = 1.0f - Mth.clamp(x, 0.0f, 1.0f);
        return 1.0f - c * c * c;
    }

    private static int argb(float alpha, int rgb) {
        return (Math.max(5, Math.round(Mth.clamp(alpha, 0.0f, 1.0f) * 255.0f)) << 24) | (rgb & 0xFFFFFF);
    }

    // Una línea de 1 píxel que se apaga hacia la derecha
    private static void fadeLine(GuiGraphics g, int x, int y, int w, float alpha, int rgb) {
        for (int i = 0; i < w; i++) {
            float f = 1.0f - i / (float) w;
            g.fill(x + i, y, x + i + 1, y + 1, (Math.max(4, Math.round(f * 0xC0 * alpha)) << 24) | (rgb & 0xFFFFFF));
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        float a = smooth(seconds() / 0.4f);
        g.fillGradient(0, 0, width, height, argb(0.25f * a, 0), argb(0.45f * a, 0));
        // La oscuridad que entra desde la izquierda, donde va el texto
        int shade = Math.round(width * 0.7f);
        for (int x = 0; x < shade; x++) {
            float f = 1.0f - x / (float) shade;
            g.fill(x, 0, x + 1, height, Math.round(0xD0 * a * f) << 24);
        }
        g.fillGradient(0, Math.round(height * 0.6f), width, height, 0x00000000, argb(0.3f * a, 0));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        float t = seconds();
        int x = left();
        // El bloque del título
        float alpha = smooth(t / 0.45f);
        float slide = (1.0f - alpha) * 10.0f;
        int y = headerY();
        float scale = titleScale();
        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 300.0f);
        g.drawString(font, Component.translatable("comfysreload.guard.top").withStyle(s -> s.withBold(true)), x + 2 - Math.round(slide), y,
                argb(alpha, GOLD), true);
        g.pose().pushPose();
        g.pose().translate(x - slide, y + 12, 0.0f);
        g.pose().scale(scale, scale, 1.0f);
        g.drawString(font, Component.translatable("comfysreload.guard.main"), 0, 0, argb(alpha, 0xFFFFFF), true);
        g.pose().popPose();
        int lineY = y + 12 + Math.round(8 * scale) + 8;
        fadeLine(g, x, lineY, Math.round(width * 0.26f), alpha * 0.85f, 0xFFFFFF);
        g.fill(x, lineY - 1, x + 5, lineY + 2, argb(alpha, accent));
        g.drawString(font, Component.translatable("comfysreload.guard.tagline"), x + 1, lineY + 6, argb(alpha * 0.9f, TEXT_DIM), true);
        // La explicación, debajo del título
        float textAlpha = smooth((t - 0.15f) / 0.4f);
        int ty = headerBottom() + 8;
        for (FormattedCharSequence line : lines()) {
            if (ty + 9 > optionsY - 4) {
                break;
            }
            g.drawString(font, line, x + 1, ty, argb(textAlpha, TEXT), true);
            ty += 11;
        }
        // Las barras de cine, por encima de todo
        int shown = Math.round(barHeight(height) * easeOut(t / 0.35f));
        g.fill(0, 0, width, shown, 0xFF000000);
        g.fill(0, height - shown, width, height, 0xFF000000);
        g.pose().popPose();
    }

    // Una opción en texto, como las de la pausa de Tales
    private final class Option extends AbstractButton {
        private final Runnable action;
        private final float scale;
        private final int index;
        private boolean wasHot;

        Option(Component label, Runnable action, int x, int y, float scale, int index) {
            super(x - 10, y - 2, Math.round(MemoryWarningScreen.this.width * 0.4f), Math.round(14 * scale), label);
            this.action = action;
            this.scale = scale;
            this.index = index;
        }

        @Override
        public void onPress() {
            action.run();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            float appear = Mth.clamp((seconds() - 0.3f - index * 0.05f) / 0.35f, 0.0f, 1.0f);
            if (appear <= 0.0f) {
                return;
            }
            float a = easeOut(appear);
            boolean hot = isHoveredOrFocused();
            if (hot && !wasHot) {
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.6f, 0.4f));
            }
            wasHot = hot;
            Font f = Minecraft.getInstance().font;
            int x = getX() + 10 + Math.round((1.0f - a) * -12.0f);
            int y = getY() + 2;
            int textW = Math.round(f.width(getMessage()) * scale);
            if (hot) {
                fadeLine(g, x, y + Math.round(8 * scale) + 3, textW + 6, a, accent);
                float time = (System.currentTimeMillis() % 10000000L) / 1000.0f;
                int ax = x - 11 + Math.round((Mth.sin(time * 5.0f) + 1.0f) * 1.2f);
                int ay = y + Math.round(4 * scale);
                for (int c = 0; c < 4; c++) {
                    g.fill(ax + c, ay - 3 + c, ax + c + 1, ay + 4 - c, argb(a, accent));
                }
            }
            g.pose().pushPose();
            g.pose().translate(x, y, 0.0f);
            g.pose().scale(scale, scale, 1.0f);
            g.drawString(f, getMessage(), 0, 0, argb(a, hot ? 0xFFFFFF : TEXT_DIM), true);
            g.pose().popPose();
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
