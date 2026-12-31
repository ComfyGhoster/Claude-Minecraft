package com.comfyghoster.comfystales;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// EN EL SERVIDOR: guarda los tatuajes de cada jugador y se los cuenta a quien le ve (al entrar, al reaparecer y al empezar a verle)
@EventBusSubscriber(modid = ComfysTales.MODID)
public final class ServerTattoos {
    private ServerTattoos() {
    }

    private static TattooPayloads.Sync syncOf(ServerPlayer player) {
        return new TattooPayloads.Sync(player.getUUID(), player.getData(ModAttachments.TATTOOS));
    }

    // Los tatuajes del personaje que se acaba de crear: una vez por cada pantalla de creación que abre el servidor (ServerRaces.openScreen)
    public static void set(ServerPlayer player, Tattoos tattoos) {
        if (!player.getData(ModAttachments.CAN_SET_TATTOOS)) {
            return;
        }
        player.setData(ModAttachments.CAN_SET_TATTOOS, false);
        player.setData(ModAttachments.TATTOOS, tattoos.sanitized());
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, syncOf(player));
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
