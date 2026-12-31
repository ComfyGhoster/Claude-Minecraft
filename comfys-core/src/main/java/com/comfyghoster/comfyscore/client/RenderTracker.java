package com.comfyghoster.comfyscore.client;

import net.minecraft.world.entity.LivingEntity;

// El ser (jugador o no) que se está dibujando ahora mismo: lo pone LivingEntityRendererMixin al empezar a dibujar a cada uno y lo quita
// al acabar. Lo usa BendGate (a qué distancia está) y, a través de api.client.RenderedEntity, otros mods (Movements, para Punchy)
public final class RenderTracker {
    private static LivingEntity entity;

    private RenderTracker() {
    }

    public static void begin(LivingEntity living) {
        entity = living;
    }

    public static void end() {
        entity = null;
    }

    public static LivingEntity entity() {
        return entity;
    }
}
