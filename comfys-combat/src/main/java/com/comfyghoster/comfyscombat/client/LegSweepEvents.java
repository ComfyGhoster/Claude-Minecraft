package com.comfyghoster.comfyscombat.client;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import com.comfyghoster.comfyscombat.ComfysCombat;

import net.minecraft.world.entity.Entity;

// Los avisos de "este jugador acaba de barrer con la pierna" (CombatApi.addLegSweepListener). Otros mods de la serie los usan
// para sus propios efectos (Comfy's Tales levanta las hojas del elfo). Una clase aparte, sin nada del cliente de Minecraft, para
// que la API pueda nombrarla desde cualquier sitio
public final class LegSweepEvents {
    private static final List<Consumer<Entity>> LISTENERS = new CopyOnWriteArrayList<>();

    private LegSweepEvents() {
    }

    public static void add(Consumer<Entity> listener) {
        LISTENERS.add(listener);
    }

    static void fire(Entity player) {
        for (Consumer<Entity> listener : LISTENERS) {
            try {
                listener.accept(player);
            } catch (RuntimeException e) {
                ComfysCombat.LOGGER.warn("A leg sweep listener failed", e);
            }
        }
    }
}
