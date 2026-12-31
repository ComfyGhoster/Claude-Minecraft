package com.comfyghoster.comfysmovements.client;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

// Efectos de los saltos y caídas que dibuja cada ordenador por su cuenta. Solo existe en el cliente
final class JumpFx {
    private JumpFx() {
    }

    // La bomba al llegar al agua: una corona de agua que sale hacia arriba y hacia fuera, gotas que caen alrededor y burbujas que bajan
    // con él. El sonido lo pone el servidor (ServerMoves), para que lo oigan todos
    static void splash(Player player) {
        Level level = player.level();
        var random = level.random;
        double x = player.getX();
        double y = player.getY() + 0.2;
        double z = player.getZ();
        for (int i = 0; i < 48; i++) {
            float angle = random.nextFloat() * Mth.TWO_PI;
            double out = 0.15 + random.nextDouble() * 0.25;
            level.addParticle(ParticleTypes.SPLASH, x + Mth.cos(angle) * 0.6, y + 0.6, z + Mth.sin(angle) * 0.6,
                    Mth.cos(angle) * out, 0.35 + random.nextDouble() * 0.35, Mth.sin(angle) * out);
        }
        for (int i = 0; i < 30; i++) {
            level.addParticle(ParticleTypes.FALLING_WATER, x + (random.nextDouble() - 0.5) * 3.0, y + 1.2 + random.nextDouble() * 1.5,
                    z + (random.nextDouble() - 0.5) * 3.0, 0.0, 0.0, 0.0);
        }
        for (int i = 0; i < 24; i++) {
            level.addParticle(ParticleTypes.BUBBLE, x + (random.nextDouble() - 0.5) * 1.2, y - 0.4 - random.nextDouble() * 1.2,
                    z + (random.nextDouble() - 0.5) * 1.2, 0.0, -0.05, 0.0);
        }
    }
}
