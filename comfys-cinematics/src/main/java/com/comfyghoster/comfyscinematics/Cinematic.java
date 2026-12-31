package com.comfyghoster.comfyscinematics;

import java.util.List;

import net.minecraft.world.phys.Vec3;

// Una cinemática: un camino de cámara (los fotogramas clave), su duración y cómo se ve. bars = con franjas negras (tipo 1:
// la de entrar al mundo) o sin ellas (tipo 2: las del juego, como la de la horda). origin y yaw colocan el marco en el mundo
public record Cinematic(String id, List<Keyframe> keys, boolean bars, int fadeInTicks, int fadeOutTicks, boolean skippable,
        Vec3 origin, float yaw) {
    public double lengthTicks() {
        return keys.get(keys.size() - 1).tick();
    }
}