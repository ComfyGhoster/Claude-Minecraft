package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.ComfysCombat;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// El reloj de los efectos visuales (estelas, destellos, pausas de impacto): cuenta ticks de juego en tu ordenador con la
// fracción del fotograma, para que todo se mueva suave. Se para con la pausa del juego. No usa la hora del mundo porque esa
// la corrige el servidor de vez en cuando y daría saltos
@EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
public final class FxClock {
    private static long ticks;

    private FxClock() {
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && !mc.isPaused()) {
            ticks++;
        }
    }

    // Ahora mismo, en ticks (con decimales)
    public static double now() {
        return ticks + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
    }

    // Solo los ticks enteros (para lo que se decide en cada tick)
    public static long ticks() {
        return ticks;
    }
}
