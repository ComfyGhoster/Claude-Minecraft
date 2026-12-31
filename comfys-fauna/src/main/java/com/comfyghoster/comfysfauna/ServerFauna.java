package com.comfyghoster.comfysfauna;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// EN EL SERVIDOR: el pisotón (sonido para todos y aviso del bote) y el colchón (caer sobre un animal pisable no hace daño)
@EventBusSubscriber(modid = ComfysFauna.MODID)
public final class ServerFauna {
    private ServerFauna() {
    }

    static void onLand(Player sender, LandPayload payload) {
        if (!(sender instanceof ServerPlayer player) || !Config.standable) {
            return;
        }
        Entity animal = player.level().getEntity(payload.animalId());
        // (comprobaciones: que exista, sea pisable y esté justo debajo del jugador)
        if (animal == null || !Standable.is(animal) || animal.distanceToSqr(player) > 9.0
                || Math.abs(player.getY() - animal.getBoundingBox().maxY) > 1.0) {
            return;
        }
        float strength = Math.min(1.0f, Math.max(0.15f, payload.speed() / 1.2f));
        boolean baby = animal instanceof LivingEntity living && living.isBaby();
        if (Config.PIG_SOUND.get()) {
            // Un "¡oink!" al pisarlo: más agudo si es una cría y algo distinto cada vez; más fuerte cuanto más fuerte el pisotón
            float pitch = (baby ? 1.45f : 1.05f) + player.getRandom().nextFloat() * 0.25f - strength * 0.15f;
            player.level().playSound(null, animal.getX(), animal.getY(), animal.getZ(),
                    strength > 0.6f ? SoundEvents.PIG_HURT : SoundEvents.PIG_AMBIENT, SoundSource.NEUTRAL, 0.6f + strength * 0.5f, pitch);
        }
        if (player.level() instanceof ServerLevel) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(animal, new BouncePayload(animal.getId(), strength));
        }
        // Lo que le quedara de caída se olvida: ha caído en blando
        player.resetFallDistance();
    }

    // Caer encima de un animal pisable no hace daño (lo amortigua)
    @SubscribeEvent
    static void onFall(LivingFallEvent event) {
        if (Config.standable && Standable.below(event.getEntity()) != null) {
            event.setDistance(0.0f);
            event.setDamageMultiplier(0.0f);
        }
    }
}
