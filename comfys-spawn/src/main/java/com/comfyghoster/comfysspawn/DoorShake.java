package com.comfyghoster.comfysspawn;

import net.minecraft.world.phys.Vec3;

// El "buzón" de la sacudida de cámara: la puerta (en el cliente) deja aquí cuánto tiembla y desde dónde, y
// client/DoorCameraShake lo lee para mover la cámara. Está en una clase común (sin nada del cliente) para que el
// servidor dedicado no se encuentre con clases de pantalla que no tiene
public final class DoorShake {
    // Cuánto tiembla ahora (se va apagando sola) y dónde está la puerta que tiembla
    public static float strength;
    public static Vec3 source = Vec3.ZERO;

    private DoorShake() {
    }

    public static void request(Vec3 where, float amount) {
        if (amount >= strength * 0.8f) {
            source = where;
        }
        strength = Math.max(strength, amount);
    }
}
