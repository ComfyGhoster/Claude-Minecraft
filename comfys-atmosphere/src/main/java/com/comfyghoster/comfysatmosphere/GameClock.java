package com.comfyghoster.comfysatmosphere;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

// EL RELOJ de lo que se mueve con el viento o el agua sin depender de los ticks (olas, nubes, llamas): se para con la pausa del juego y sigue por
// donde iba. Con el reloj del ordenador, en la pausa las olas seguían moviéndose con las plantas quietas
public final class GameClock {
    private static long millis;
    private static long last;

    private GameClock() {
    }

    static void onFrame(RenderFrameEvent.Pre event) {
        long now = Util.getMillis();
        if (last != 0L && !Minecraft.getInstance().isPaused()) {
            millis += now - last;
        }
        last = now;
    }

    public static long millis() {
        return millis;
    }
}
