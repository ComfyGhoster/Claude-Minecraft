package com.comfyghoster.comfyscombat;

import static com.comfyghoster.comfyscombat.ServerFists.*;
import static com.comfyghoster.comfyscombat.ServerStrikes.*;
import static com.comfyghoster.comfyscombat.ServerGuard.*;
import static com.comfyghoster.comfyscombat.Juggle.*;
import static com.comfyghoster.comfyscombat.AirBounce.*;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;

// El enganche en el agua (parte de ServerFists; en tu ordenador lo lleva client.WaterLatch)
@EventBusSubscriber(modid = ComfysCombat.MODID)
final class ServerWaterLatch {
    private ServerWaterLatch() {
    }

    // ---- Enganche en el agua: tras un dash nadando, el primer golpe engancha al enemigo; mientras se le sigue golpeando no se mueve ni se
    // le empuja, y quien lo golpea se queda pegado a él (su ordenador lo lleva: WaterLatch). Se suelta si pasa un rato sin golpear, si se
    // sale del agua, si se aleja, si muere o a petición del jugador
    static final int LATCH_ARM_TICKS = 40;
    static final int LATCH_IDLE_TICKS = 50;
    static final int LATCH_MAX_TICKS = 400;
    static final double LATCH_MAX_DISTANCE = 6.0;

    static void releaseLatch(ServerPlayer player) {
        FightState.Latch latch = FightState.of(player).latch;
        FightState.of(player).latch = null;
        if (latch != null) {
            PacketDistributor.sendToPlayer(player, new LatchPayload(latch.targetId(), 0));
        }
    }

    @SubscribeEvent
    static void onLatchTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || FightState.peek(player) == null) {
            return;
        }
        FightState.Latch latch = FightState.of(player).latch;
        if (latch == null) {
            return;
        }
        int now = player.server.getTickCount();
        Entity entity = player.serverLevel().getEntity(latch.targetId());
        if (!(entity instanceof LivingEntity held) || !held.isAlive() || !player.isAlive() || !player.isInWater()
                || now - latch.lastHit() > LATCH_IDLE_TICKS || now - latch.startedAt() > LATCH_MAX_TICKS
                || player.distanceTo(held) > LATCH_MAX_DISTANCE) {
            releaseLatch(player);
        }
    }

    // Lo que está enganchado no sale empujado
    @SubscribeEvent
    static void onLatchKnockBack(net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent event) {
        // (en el cliente también hay empujones: lo de aquí es del servidor)
        if (event.getEntity().level().isClientSide) {
            return;
        }
        if (IN_HIT) {
            event.setStrength(event.getStrength() * Config.KNOCKBACK_SCALE.get().floatValue());
        }
        for (FightState fight : FightState.all()) {
            if (fight.latch != null && fight.latch.targetId() == event.getEntity().getId()) {
                event.setCanceled(true);
                return;
            }
        }
    }
}
