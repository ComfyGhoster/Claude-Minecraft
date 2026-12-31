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

    // La cara del personaje que se acaba de crear: una vez por cada pantalla de creación que abre el servidor (ServerRaces.openScreen)
    public static void set(ServerPlayer player, Face face) {
        if (!player.getData(ModAttachments.CAN_SET_FACE)) {
            return;
        }
        player.setData(ModAttachments.CAN_SET_FACE, false);
        player.setData(ModAttachments.FACE, face.sanitized());
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, syncOf(player));
    }

    // Entre una frase y la siguiente de un jugador, al menos medio segundo (que un cliente modificado no inunde a los demás de mensajes)
    private static final long SPEAK_EVERY_MS = 500L;
    private static final java.util.Map<java.util.UUID, Long> LAST_SPOKE = new java.util.HashMap<>();

    public static void speak(ServerPlayer player, String text, int durationMs) {
        long now = net.minecraft.Util.getMillis();
        Long last = LAST_SPOKE.get(player.getUUID());
        if (last != null && now - last < SPEAK_EVERY_MS) {
            return;
        }
        LAST_SPOKE.put(player.getUUID(), now);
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
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LAST_SPOKE.remove(event.getEntity().getUUID());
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
