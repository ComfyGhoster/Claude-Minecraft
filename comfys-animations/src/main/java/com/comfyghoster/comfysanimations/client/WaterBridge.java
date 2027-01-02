package com.comfyghoster.comfysanimations.client;

import org.joml.Vector3f;

import net.minecraft.world.phys.Vec3;

// Cuánto se mueve alguien por sí mismo y cuánto lo lleva el agua (WorldWater, de Comfy's Core)
final class WaterBridge {
    private WaterBridge() {
    }

    // Lo que avanzó este tick en horizontal, sin contar lo que lo arrastra el agua
    static Vec3 ownMotion(Vector3f pushing, double dx, double dz) {
        Vec3 moved = new Vec3(dx, 0.0, dz);
        Vec3 water = new Vec3(pushing.x, 0.0, pushing.z);
        double speed = water.length();
        if (speed < 1.0e-4) {
            return moved;
        }
        Vec3 to = water.scale(1.0 / speed);
        double along = moved.dot(to);
        // (a contracorriente se esfuerza más de lo que avanza; muy poco a poco es que el agua lo lleva o está quieto)
        return along < -0.01 ? moved.subtract(water) : moved.subtract(to.scale(Math.max(0.0, Math.min(speed, along))));
    }
}
