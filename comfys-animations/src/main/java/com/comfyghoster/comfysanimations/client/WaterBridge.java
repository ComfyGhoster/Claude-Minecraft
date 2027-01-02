package com.comfyghoster.comfysanimations.client;

import java.lang.reflect.Method;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

// La corriente del agua de Comfy's Atmosphere, por reflexión (no es obligatorio): para saber cuánto se mueve alguien por sí mismo y cuánto lo lleva el agua
final class WaterBridge {
    private static boolean tried;
    private static Method current;

    private WaterBridge() {
    }

    // Lo que avanzó este tick en horizontal, sin contar lo que lo arrastra la corriente
    static Vec3 ownMotion(Player player, double dx, double dz) {
        Vec3 moved = new Vec3(dx, 0.0, dz);
        if (!tried) {
            tried = true;
            if (ModList.get().isLoaded("comfysatmosphere")) {
                try {
                    current = Class.forName("com.comfyghoster.comfysatmosphere.water.WaterCurrent").getMethod("at", Level.class, double.class, double.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    // (un Atmosphere sin corriente)
                    current = null;
                }
            }
        }
        if (current == null) {
            return moved;
        }
        try {
            Vec3 water = (Vec3) current.invoke(null, player.level(), player.getX(), player.getZ());
            double speed = water.length();
            if (speed < 1.0e-4) {
                return moved;
            }
            Vec3 to = water.scale(1.0 / speed);
            double along = moved.dot(to);
            // (a contracorriente se esfuerza más de lo que avanza; muy poco a poco es que el agua lo lleva o está quieto)
            return along < -0.01 ? moved.subtract(water) : moved.subtract(to.scale(Math.max(0.0, Math.min(speed, along))));
        } catch (ReflectiveOperationException | RuntimeException e) {
            current = null;
            return moved;
        }
    }
}
