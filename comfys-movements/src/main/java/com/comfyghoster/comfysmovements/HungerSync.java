package com.comfyghoster.comfysmovements;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// EN EL SERVIDOR: avisa a quien ve a un jugador de cuándo empieza y deja de tener hambre (6 muslos o menos), para que todos vean su
// cojera. Solo se manda al cambiar (y a quien empieza a verlo), así que casi no gasta red
@EventBusSubscriber(modid = ComfysMovements.MODID)
public final class HungerSync {
    public static final int HUNGRY_FOOD = 6;
    private static final Set<UUID> HUNGRY = ConcurrentHashMap.newKeySet();

    private HungerSync() {
    }

    private static boolean isHungry(ServerPlayer player) {
        return !player.isCreative() && !player.isSpectator() && player.getFoodData().getFoodLevel() <= HUNGRY_FOOD;
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 10 != 0) {
            return;
        }
        boolean now = isHungry(player);
        boolean was = HUNGRY.contains(player.getUUID());
        if (now != was) {
            if (now) {
                HUNGRY.add(player.getUUID());
            } else {
                HUNGRY.remove(player.getUUID());
            }
            PacketDistributor.sendToPlayersTrackingEntity(player, new HungerPayload(player.getId(), now));
        }
    }

    // Alguien empieza a ver a un jugador (se acerca, entra al servidor...): se le cuenta si tiene hambre. También si NO la tiene: pudo comer
    // mientras no lo veía, y seguiría viéndolo cojear
    @SubscribeEvent
    static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer watcher) {
            PacketDistributor.sendToPlayer(watcher, new HungerPayload(target.getId(), HUNGRY.contains(target.getUUID())));
        }
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        HUNGRY.remove(event.getEntity().getUUID());
    }
}
