package com.comfyghoster.comfyscore.api.client;

import com.comfyghoster.comfyscore.client.RenderTracker;

import net.minecraft.world.entity.LivingEntity;

// API PÚBLICA de Comfy's Core (nombres estables: no renombrar). Solo en el cliente
public final class RenderedEntity {
    private RenderedEntity() {
    }

    // El ser (jugador o no) que se está dibujando ahora mismo, o null fuera de su dibujado. Sirve en sitios de otros mods que no reciben
    // la entidad (p. ej. dentro de las animaciones de Punchy Moves)
    public static LivingEntity current() {
        return RenderTracker.entity();
    }
}
