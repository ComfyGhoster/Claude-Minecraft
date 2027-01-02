package com.comfyghoster.comfysatmosphere.api;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

import net.minecraft.world.entity.Entity;

// PARA OTROS MODS: que una entidad suya dé LUZ DE VERDAD (glow.DynamicLights: ilumina los bloques y a quien esté cerca, y las paredes la paran). Solo
// en el cliente. Nombre y forma estables: los mods Comfy's lo buscan por reflexión (Combat: el tridente clavado en un techo o una pared)
public final class EntityLights {
    private static final List<Function<Entity, float[]>> PROVIDERS = new CopyOnWriteArrayList<>();

    private EntityLights() {
    }

    // La función dice qué luz da esa entidad ahora: { nivel (0 a 15), rojo, verde, azul (0 a 1), y dónde, desde su posición: x, y, z en bloques }.
    // null = ninguna. Se pregunta en cada fotograma por cada entidad cercana: que sea rápida
    public static void register(Function<Entity, float[]> provider) {
        PROVIDERS.add(provider);
    }

    public static float[] of(Entity entity) {
        for (Function<Entity, float[]> provider : PROVIDERS) {
            float[] light = provider.apply(entity);
            if (light != null && light.length == 7 && light[0] > 0.0f) {
                return light;
            }
        }
        return null;
    }
}
