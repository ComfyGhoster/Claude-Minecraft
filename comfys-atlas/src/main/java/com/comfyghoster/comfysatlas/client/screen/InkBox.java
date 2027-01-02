package com.comfyghoster.comfysatlas.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

// Un campo de texto escrito a tinta: el de Minecraft pone siempre sombra a las letras, y sobre papel claro se leían dobles
final class InkBox extends EditBox {
    InkBox(Font font, int x, int y, int width, int height, Component message) {
        super(font, x, y, width, height, message);
    }

    @Override
    public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.flush();
        GuiGraphics flat = new GuiGraphics(Minecraft.getInstance(), g.bufferSource()) {
            @Override
            public int drawString(Font font, String text, int x, int y, int color, boolean shadow) {
                return super.drawString(font, text, x, y, color, false);
            }

            @Override
            public int drawString(Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
                return super.drawString(font, text, x, y, color, false);
            }
        };
        flat.pose().last().pose().set(g.pose().last().pose());
        super.renderWidget(flat, mouseX, mouseY, partialTick);
        flat.flush();
    }
}
