package com.comfyghoster.comfysmovements;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// Caída fuerte en el servidor (lo llama ServerDodge.onFall al tocar el suelo, si no hubo voltereta de aterrizaje).
// Avisa al propio jugador (que se queda aturdido) y a los que le ven (que ven la animación), levanta polvo del suelo y
// pide a Comfy's Voice su voz de caída fuerte
final class HardLanding {
    private HardLanding() {
    }

    static void onLanding(ServerPlayer player, LivingFallEvent event) {
        // En una bala de heno, sin daño (se deja caer de espaldas sobre ella: ver client/JumpController)
        if (Config.HAY_LANDING.get() && player.getBlockStateOn().is(Blocks.HAY_BLOCK)) {
            event.setDamageMultiplier(0.0f);
            return;
        }
        // Un multiplicador menor que 1 es que cae en algo blando (heno, cama...) o que rebota (slime, que da 0): ahí no hay golpe.
        // En el agua, la nieve polvo o con caída lenta no llega a haber caída que contar
        if (!Config.HARD_LANDING.get() || event.getDistance() + Config.SAFE_FALL_EXTRA.get() < Config.HARD_LANDING_BLOCKS.get() || event.getDamageMultiplier() < 1.0f
                || player.isFallFlying() || player.isInWater() || player.isSpectator()) {
            return;
        }
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new MoveAnimPayload(player.getId(), Move.HARD_LANDING.ordinal()));
        // Polvo del bloque donde cae (además del que ya suelta Minecraft) y una nubecilla alrededor
        BlockState ground = player.getBlockStateOn();
        if (!ground.isAir()) {
            player.serverLevel().sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), player.getX(), player.getY() + 0.05,
                    player.getZ(), 40, 0.7, 0.05, 0.7, 0.2);
        }
        player.serverLevel().sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, player.getX(), player.getY() + 0.1, player.getZ(), 4, 0.5, 0.05, 0.5, 0.01);
        VoiceCompat.hardLanding(player);
    }
}
