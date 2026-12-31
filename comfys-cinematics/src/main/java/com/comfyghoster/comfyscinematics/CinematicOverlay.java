package com.comfyghoster.comfyscinematics;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.util.Mth;

// Lo que se dibuja ENCIMA de todo (las pantallas de Minecraft y de otros mods quedan debajo): la pantalla de carga (negro y
// "Cargando.." abajo), el fundido desde negro al empezar y las franjas negras de las cinemáticas que las llevan. Al ser un
// "Overlay" de Minecraft (como la pantalla de carga del juego al arrancar) se dibuja después de cualquier pantalla
public class CinematicOverlay extends Overlay {
    // El color del destello de Comfy's Tales (el mismo que usa su pantalla de entrada: así no se nota el relevo)
    private static final int FLASH_COLOR = 0xF2FFFB;

    // Un "Overlay" para el juego (en un mundo de un jugador) mientras se ve, como un menú. Salvo en las del teletransporte (tapado por
    // la luz, el mundo tiene que seguir funcionando para que llegue el terreno del destino, y las hojas y la luz tienen que moverse) y en
    // la caída del cielo (el jugador cae de verdad: en pausa se vería a tirones y no gritaría), y en la de dormir (las hojas, los animales y la
    // lluvia que escampa siguen vivos)
    @Override
    public boolean isPauseScreen() {
        Cinematic current = CinematicDirector.current();
        return !Cinematics.isTeleport(current) && !CinematicDirector.isFallState() && !(current != null && current.id().equals(Cinematics.SLEEP));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        switch (CinematicDirector.state()) {
            case RESPAWN_WAIT -> graphics.fill(0, 0, width, height, 0xFF000000);
            case WAIT_TERRAIN, LOADING -> {
                graphics.fill(0, 0, width, height, 0xFF000000);
                var font = Minecraft.getInstance().font;
                graphics.drawCenteredString(font, CinematicDirector.loadingText(), width / 2, height - 40, 0xFFE8E8E8);
            }
            case PLAYING, FALLING, LANDED, GETUP, RUSH -> {
                Cinematic cinematic = CinematicDirector.current();
                double t = CinematicDirector.frameTime();
                if (cinematic == null) {
                    return;
                }
                if (t < 0.0) {
                    // (la caída espera en negro, o en el destello de Comfy's Tales, a que el servidor suba al jugador al cielo)
                    if (CinematicDirector.state() == CinematicDirector.State.FALLING) {
                        graphics.fill(0, 0, width, height, CinematicDirector.flashOpacity(true) > 0.0 ? FLASH_COLOR | 0xFF000000 : 0xFF000000);
                    }
                    return;
                }
                drawBars(graphics, CinematicDirector.barOpenness());
                // los ojos cerrados al dormir y al despertar (tapa también las franjas)
                double asleep = CinematicDirector.sleepBlack();
                if (asleep >= 0.0) {
                    graphics.fill(0, 0, width, height, (int) Math.round(255.0 * asleep) << 24);
                    return;
                }
                // fundido a negro al final (la muerte)
                double fadeStart = cinematic.lengthTicks() - cinematic.fadeOutTicks();
                if (cinematic.fadeOutTicks() > 0 && t > fadeStart) {
                    int alpha = (int) Math.round(255.0 * Mth.clamp((t - fadeStart) / cinematic.fadeOutTicks(), 0.0, 1.0));
                    graphics.fill(0, 0, width, height, alpha << 24);
                }
                // El destello de Comfy's Tales, por encima de todo (con él no hace falta el fundido desde negro)
                double flash = CinematicDirector.flashOpacity(false);
                if (flash > 0.0) {
                    graphics.fill(0, 0, width, height, (int) Math.round(255.0 * flash) << 24 | FLASH_COLOR);
                } else if (cinematic.fadeInTicks() > 0 && t < cinematic.fadeInTicks()) {
                    int alpha = (int) Math.round(255.0 * (1.0 - t / cinematic.fadeInTicks()));
                    graphics.fill(0, 0, width, height, alpha << 24);
                }
            }
            default -> {
            }
        }
    }

    // Las franjas negras, en píxeles de verdad (no en los de la interfaz, que son de 2x2, 3x3...): así se deslizan sin escalones
    private static void drawBars(GuiGraphics graphics, double open) {
        var window = Minecraft.getInstance().getWindow();
        int width = window.getWidth();
        int height = window.getHeight();
        int bar = (int) Math.round(height * Config.BAR_PERCENT.get() / 100.0 * open);
        if (bar <= 0) {
            return;
        }
        float pixel = (float) (1.0 / window.getGuiScale());
        graphics.pose().pushPose();
        graphics.pose().scale(pixel, pixel, 1.0f);
        graphics.fill(0, 0, width, bar, 0xFF000000);
        graphics.fill(0, height - bar, width, height, 0xFF000000);
        graphics.pose().popPose();
    }
}