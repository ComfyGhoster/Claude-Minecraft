package com.comfyghoster.comfyscombat.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

// EL NOMBRE DEL DUELO en pantalla, para distinguir los tres: "1 vs 1", "Espada vs Espada" y "Confrontamiento"
final class DuelName {
    static final String TANGLE = "comfyscombat.duel.tangle";
    static final String BLADES = "comfyscombat.duel.blades";
    static final String STRUGGLE = "comfyscombat.duel.struggle";

    private DuelName() {
    }

    // Centrado en x, un poco más grande que el texto normal (y = el borde de arriba)
    static void draw(GuiGraphics g, String key, int x, int y, float alpha) {
        // (por debajo de esto, Minecraft dibuja el texto opaco)
        if (alpha < 0.05f) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0f);
        g.pose().scale(1.25f, 1.25f, 1.0f);
        g.drawCenteredString(Minecraft.getInstance().font, Component.translatable(key), 0, 0, FencingClient.argb(alpha, 255, 214, 140));
        g.pose().popPose();
    }
}
