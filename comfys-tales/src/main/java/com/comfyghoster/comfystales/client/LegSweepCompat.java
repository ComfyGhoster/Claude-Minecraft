package com.comfyghoster.comfystales.client;

import java.lang.reflect.Method;
import java.util.function.Consumer;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.PlayerRaces;
import com.comfyghoster.comfystales.Races;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.ModList;

// Compatibilidad opcional con Comfy's Combat (por reflexión): cuando un elfo hace un barrido de pierna, levanta del suelo un
// puñado de sus hojas (ElfLeaves). Combat avisa de cada barrido (de cualquier jugador) y Tales solo reacciona al de los elfos
public final class LegSweepCompat {
    // Hojas que levanta cada barrido
    private static final int LEAF_BURST = 16;

    private LegSweepCompat() {
    }

    public static void register() {
        if (!ModList.get().isLoaded("comfyscombat")) {
            return;
        }
        try {
            Method add = Class.forName("com.comfyghoster.comfyscombat.CombatApi").getMethod("addLegSweepListener", Consumer.class);
            Consumer<Entity> listener = entity -> {
                if (entity instanceof AbstractClientPlayer player && PlayerRaces.is(player, Races.ELF)) {
                    ElfLeaves.burst(player, LEAF_BURST);
                }
            };
            add.invoke(null, listener);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            ComfysTales.LOGGER.warn("Comfy's Combat is installed but its leg sweep events could not be reached; elf sweeps will not lift leaves", e);
        }
    }
}
