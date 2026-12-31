package com.comfyghoster.comfysmelodies.net;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

// Los mensajes de red de Melodies. "optional": un servidor o un cliente sin Melodies puede conectarse igual (entonces la elección de
// canción solo suena para quien la eligió)
public final class MelodiesNetwork {
    private MelodiesNetwork() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1").optional();
        registrar.playToServer(ChooseTrackPayload.TYPE, ChooseTrackPayload.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player && canChoose(player)) {
                // A todos los que tengan Melodies (los que no lo tienen no entienden el mensaje)
                for (ServerPlayer other : player.server.getPlayerList().getPlayers()) {
                    if (other.connection.hasChannel(PlayTrackPayload.TYPE)) {
                        PacketDistributor.sendToPlayer(other, new PlayTrackPayload(payload.trackId()));
                    }
                }
            }
        }));
        // (la clase del cliente va dentro de la lambda: así en un servidor dedicado nunca se carga)
        registrar.playToClient(PlayTrackPayload.TYPE, PlayTrackPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfysmelodies.MusicDirector.playChosen(payload.trackId())));
    }

    // Solo el "trovador del cuento" cambia la música: un operador (nivel 2 o más) o el anfitrión de la partida (un jugador o LAN)
    public static boolean canChoose(ServerPlayer player) {
        MinecraftServer server = player.server;
        return player.hasPermissions(2) || server.isSingleplayerOwner(player.getGameProfile());
    }
}
