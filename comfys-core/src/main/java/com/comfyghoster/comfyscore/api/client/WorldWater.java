package com.comfyghoster.comfyscore.api.client;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import org.joml.Vector3f;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

// EL AGUA QUE EMPUJA, para todos los mods Comfy's (como WorldWind con el viento): a qué velocidad lleva el agua a alguien, contando la corriente, las olas de
// choque y el agua que corre. Lo decide Comfy's Atmosphere (water.WaterCurrent) y se lee por aquí; sin él, el agua está quieta
public final class WorldWater {
    // Desde esta velocidad (bloques por tick) el empujón empieza a ser brusco, y con esta lo es del todo
    private static final float ROUGH_FROM = 0.062f;
    private static final float ROUGH_FULL = 0.1f;

    private static boolean looked;
    private static MethodHandle pushing;

    private WorldWater() {
    }

    // Bloques por tick
    public static Vector3f pushing(Entity entity, Vector3f out) {
        out.set(0.0f);
        if (!looked) {
            looked = true;
            try {
                pushing = MethodHandles.publicLookup().findStatic(Class.forName("com.comfyghoster.comfysatmosphere.water.WaterCurrent"), "pushing",
                        MethodType.methodType(void.class, Entity.class, Vector3f.class));
            } catch (ReflectiveOperationException | LinkageError e) {
                pushing = null;
            }
        }
        if (pushing != null) {
            try {
                pushing.invokeExact(entity, out);
            } catch (Throwable e) {
                pushing = null;
                out.set(0.0f);
            }
        }
        return out;
    }

    // Lo brusco que es ese empujón: 0 = suave, 1 = lo arrastra
    public static float rough(Vector3f water) {
        float t = Mth.clamp((water.length() - ROUGH_FROM) / (ROUGH_FULL - ROUGH_FROM), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }
}
