package com.comfyghoster.comfyscinematics;

import java.util.List;

import net.minecraft.world.phys.Vec3;

// Una cinemática: un camino de cámara (los fotogramas clave), su duración y cómo se ve. bars = con franjas negras o
// sin ellas (el velo del teletransporte). origin y yaw colocan el marco en el mundo
public record Cinematic(String id, List<Keyframe> keys, boolean bars, int fadeInTicks, int fadeOutTicks, boolean skippable,
        Vec3 origin, float yaw, boolean eyes) {
    // (eyes = vivida desde tus ojos: ver Scenes)
    public Cinematic(String id, List<Keyframe> keys, boolean bars, int fadeInTicks, int fadeOutTicks, boolean skippable, Vec3 origin, float yaw) {
        this(id, keys, bars, fadeInTicks, fadeOutTicks, skippable, origin, yaw, false);
    }

    public double lengthTicks() {
        return keys.get(keys.size() - 1).tick();
    }
}