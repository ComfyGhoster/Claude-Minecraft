package com.comfyghoster.comfyscinematics;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

// Los mensajes del mod: los de la caída, el del teletransporte y el de dormir. Los manejadores del cliente van dentro de una lambda para que su
// clase solo se cargue en el cliente
public final class FirstFallNetwork {
    private FirstFallNetwork() {
    }

    // Envía un mensaje a un jugador, solo si su juego tiene el mod
    static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (player.connection != null && player.connection.hasChannel(payload.type())) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    // A los demás jugadores de su mundo (quien no lo tenga a la vista lo ignora)
    static void sendToOthers(ServerPlayer player, CustomPacketPayload payload) {
        for (ServerPlayer other : player.serverLevel().players()) {
            if (other != player) {
                send(other, payload);
            }
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        // optional = si el servidor (o el jugador) no tiene el mod, se puede jugar igual: el resto de cinemáticas son solo del cliente
        PayloadRegistrar registrar = event.registrar("1").optional();
        registrar.playToClient(StartFallPayload.TYPE, StartFallPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> FirstFallClient.onStart(payload)));
        registrar.playToClient(FallPosePayload.TYPE, FallPosePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> FirstFallClient.onPose(payload)));
        registrar.playToServer(FallStagePayload.TYPE, FallStagePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        FirstFallServer.onStage(player, payload.mode());
                    }
                }));
        // Alguien se teletransportó (TeleportWatcher): el efecto de viento, hojas y luz (TeleportFx)
        registrar.playToClient(TeleportPayload.TYPE, TeleportPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> TeleportFx.onPayload(payload)));
        // Se durmió y la hora ha saltado (NightSkipServer): la cinemática de dormir o el cielo acelerado
        registrar.playToClient(NightSkipPayload.TYPE, NightSkipPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> SleepClient.onPayload(payload)));
    }
}