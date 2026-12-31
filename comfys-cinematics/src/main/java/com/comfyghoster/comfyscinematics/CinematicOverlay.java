package com.comfyghoster.comfyscinematics;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.util.Mth;

// Lo que se dibuja ENCIMA de todo (las pantallas de Minecraft y de otros mods quedan debajo): la pantalla de carga (negro y
// "Cargando.." abajo), el fundido desde negro al empezar y las franjas negras de las cinemáticas que las llevan. Al ser un
// "Overlay" de Minecraft (como la pantalla de carga del juego al arrancar) se dibuja después de cualquier pantalla
public class CinematicOverlay extends Overlay {
    private static final int BAR_SLIDE_TICKS = 14;

    // Un "Overlay" para el juego (en un mundo de un jugador) mientras se ve, como un menú. Salvo en las del teletransporte: tapado por
    // la luz, el mundo tiene que seguir funcionando para que llegue el terreno del destino, y las hojas y la luz tienen que moverse
    @Override
    public boolean isPauseScreen() {
        return !Cinematics.isTeleport(CinematicDirector.current());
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
                double t = CinematicDirector.time(partialTick);
                if (cinematic == null) {
                    return;
                }
                if (t < 0.0) {
                    // (la caída espera en negro a que el servidor suba al jugador al cielo)
                    if (CinematicDirector.state() == CinematicDirector.State.FALLING) {
                        graphics.fill(0, 0, width, height, 0xFF000000);
                    }
                    return;
                }
                if (cinematic.bars()) {
                    double length = cinematic.lengthTicks();
                    double slide = Math.min(Mth.clamp(t / BAR_SLIDE_TICKS, 0.0, 1.0), Mth.clamp((length - t) / BAR_SLIDE_TICKS, 0.0, 1.0));
                    double eased = slide * slide * (3.0 - 2.0 * slide) * CinematicDirector.barOpenness();
                    int bar = (int) Math.round(height * Config.BAR_PERCENT.get() / 100.0 * eased);
                    if (bar > 0) {
                        graphics.fill(0, 0, width, bar, 0xFF000000);
                        graphics.fill(0, height - bar, width, height, 0xFF000000);
                    }
                }
                // fundido a negro al final (la muerte)
                double fadeStart = cinematic.lengthTicks() - cinematic.fadeOutTicks();
                if (cinematic.fadeOutTicks() > 0 && t > fadeStart) {
                    int alpha = (int) Math.round(255.0 * Mth.clamp((t - fadeStart) / cinematic.fadeOutTicks(), 0.0, 1.0));
                    graphics.fill(0, 0, width, height, alpha << 24);
                }
                if (cinematic.fadeInTicks() > 0 && t < cinematic.fadeInTicks()) {
                    int alpha = (int) Math.round(255.0 * (1.0 - t / cinematic.fadeInTicks()));
                    graphics.fill(0, 0, width, height, alpha << 24);
                }
            }
            default -> {
            }
        }
    }
}