package com.comfyghoster.comfystales.client.ui;

import com.comfyghoster.comfystales.ComfysTales;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// LOS ICONOS ANIMADOS de las opciones de los menús: pixel art propio de 24x24 (lo dibuja herramientas/iconos-tales.js; el orden de esta lista es el de sus
// filas). En reposo, quietos; al pasar el ratón cada uno hace lo suyo (el cofre se abre, el sol del cuadro se pone, el engranaje gira...) y, al quitarlo,
// acaba la vuelta y se para
public enum MenuIcon {
    RETURN, OPTIONS, MORE, ADVANCEMENTS, STATS, LAN, SOCIAL, MODS, FEEDBACK, LINKS, QUIT, DISCONNECT, GALLERY, PERSON, SOUND, VIDEO, CONTROLS, KEYS, LANGUAGE,
    CHAT, ACCESS, TALES, COMFYS, BACK;

    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "textures/gui/menu_icons.png");
    private static final int CELL = 24;
    private static final int FRAMES = 12;
    private static final float LOOP_MS = 1100.0f;

    // Cuándo empezó a moverse (-1 = quieto), y si sigue con el ratón encima. Cada icono sale una sola vez en pantalla: basta con uno por tipo
    private long started = -1L;
    private boolean hot;
    private float lift;
    private long lastDraw;

    // El icono de la opción con esta clave de texto ("menu.comfystales.<clave>"), o null
    public static MenuIcon of(String key) {
        return switch (key) {
            case "pause_return", "new" -> RETURN;
            case "pause_options", "options", "opt_classic" -> OPTIONS;
            case "pause_more", "opt_more" -> MORE;
            case "pause_advancements" -> ADVANCEMENTS;
            case "pause_stats" -> STATS;
            case "pause_lan" -> LAN;
            case "pause_social", "multiplayer" -> SOCIAL;
            case "pause_mods", "mods" -> MODS;
            case "pause_feedback" -> FEEDBACK;
            case "pause_links" -> LINKS;
            case "pause_quit", "quit" -> QUIT;
            case "pause_disconnect" -> DISCONNECT;
            case "opt_gallery", "pause_gallery" -> GALLERY;
            case "opt_skin" -> PERSON;
            case "opt_sound" -> SOUND;
            case "opt_video" -> VIDEO;
            case "opt_controls" -> CONTROLS;
            case "opt_keys" -> KEYS;
            case "opt_language", "worlds" -> LANGUAGE;
            case "opt_chat" -> CHAT;
            case "opt_access" -> ACCESS;
            case "opt_tales", "continue" -> TALES;
            case "opt_comfys" -> COMFYS;
            case "opt_back" -> BACK;
            default -> null;
        };
    }

    // Lo que mide para una fila de "rowH": siempre un número entero de píxeles de la pantalla por cada píxel del dibujo (si no, saldría torcido)
    public static float size(float rowH) {
        double gui = Minecraft.getInstance().getWindow().getGuiScale();
        return (float) (CELL * Math.max(1, Math.round(rowH * gui / CELL)) / gui);
    }

    // Centrado en (x + size / 2, cy)
    public void draw(GuiGraphics g, float x, float cy, float size, boolean over, float alpha) {
        long now = Util.getMillis();
        float dt = Math.min(0.1f, (now - lastDraw) / 1000.0f);
        lastDraw = now;
        hot = over;
        if (over && started < 0L) {
            started = now;
        }
        int frame = 0;
        if (started >= 0L) {
            float t = (now - started) / LOOP_MS;
            if (!hot && t >= 1.0f) {
                // (al quitar el ratón acaba la vuelta que llevaba)
                started = -1L;
            } else {
                if (t >= 1.0f) {
                    started = now - (long) (t % 1.0f * LOOP_MS);
                }
                frame = (int) (t * FRAMES) % FRAMES;
            }
        }
        lift = Mth.approach(lift, over ? 1.0f : 0.0f, dt * 7.0f);
        double gui = Minecraft.getInstance().getWindow().getGuiScale();
        // (en píxeles enteros de la pantalla)
        float px = (float) (Math.round(x * gui) / gui);
        float py = (float) (Math.round((cy - size / 2.0f - lift) * gui) / gui);
        float light = 0.82f + 0.18f * lift;
        RenderSystem.enableBlend();
        g.setColor(light, light, light, alpha);
        g.pose().pushPose();
        g.pose().translate(px, py, 0.0f);
        g.pose().scale(size / CELL, size / CELL, 1.0f);
        g.blit(TEXTURE, 0, 0, frame * CELL, ordinal() * CELL, CELL, CELL, CELL * FRAMES, CELL * values().length);
        g.pose().popPose();
        g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
    }
}
