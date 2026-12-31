package com.comfyghoster.comfyscombat.client;

import dev.kosmx.playerAnim.api.layered.modifier.SpeedModifier;
import net.minecraft.world.entity.Entity;

// Un "modificador" de Player Animator que va por fuera de las capas de los golpes y del giro: mientras el jugador está
// congelado por la pausa de impacto (HitStop), su animación no avanza (velocidad 0); después sigue a velocidad normal
final class HitStopModifier extends SpeedModifier {
    private final Entity player;

    HitStopModifier(Entity player) {
        this.player = player;
    }

    @Override
    protected void step(float delta) {
        speed = HitStop.isFrozen(player.getId()) ? 0.0f : 1.0f;
        super.step(delta);
    }
}
