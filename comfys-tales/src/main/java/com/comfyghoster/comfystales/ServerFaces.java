package com.comfyghoster.comfystales;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// EN EL SERVIDOR: guarda la cara de cada jugador, se la cuenta a quien le ve y reenvía lo que dice (para mover su boca en los demás)
@EventBusSubscriber(modid = ComfysTales.MODID)
public final class ServerFaces {
    private ServerFaces() {
    }

    private static FacePayloads.Sync syncOf(ServerPlayer player) {
        return new FacePayloads.Sync(player.getUUID(), player.getData(ModAttachments.FACE));
    }

    public static void set(ServerPlayer player, Face face) {
        player.setData(ModAttachments.FACE, face.sanitized());
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, syncOf(player));
    }

    public static void speak(ServerPlayer player, String text, int durationMs) {
        String clean = text == null ? "" : text.length() > 200 ? text.substring(0, 200) : text;
        int duration = Math.max(200, Math.min(15000, durationMs));
        PacketDistributor.sendToPlayersTrackingEntity(player, new FacePayloads.Spoke(player.getId(), clean, duration));
    }

    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, syncOf(player));
        }
    }

    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, syncOf(player));
        }
    }

    @SubscribeEvent
    static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer watcher) {
            PacketDistributor.sendToPlayer(watcher, syncOf(target));
        }
    }
}
