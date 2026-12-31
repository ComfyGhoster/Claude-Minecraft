package com.comfyghoster.comfyscompanions;

import com.comfyghoster.comfyscompanions.client.ClientPayloadHandler;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetwork {
    private ModNetwork() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("2");
        // Cliente -> servidor: el jugador pulsó G o B
        registrar.playToServer(CommandPayload.TYPE, CommandPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        // Los gestos (G y B) los ven también los demás jugadores que tienen a este a la vista
                        Gesture gesture = payload.command() == CommandPayload.COME_ON ? Gesture.COME_ON
                                : payload.command() == CommandPayload.GO_AWAY ? Gesture.GO_AWAY : null;
                        if (gesture != null && !player.isSpectator()) {
                            net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntity(player,
                                    new GesturePayload(player.getId(), gesture.ordinal()));
                        }
                        CompanionManager.command(player, payload.command());
                    }
                }));
        // Servidor -> cliente: muestra el subtítulo de la frase que acabas de decir.
        // El manejador va dentro de una lambda para que la clase del cliente solo se cargue en el cliente
        registrar.playToClient(VoicePayload.TYPE, VoicePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientPayloadHandler.onVoice(payload)));
        registrar.playToClient(NoticePayload.TYPE, NoticePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientPayloadHandler.onNotice(payload)));
        registrar.playToClient(GesturePayload.TYPE, GesturePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientPayloadHandler.onGesture(payload)));
        registrar.playToClient(AshaLinePayload.TYPE, AshaLinePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientPayloadHandler.onAshaLine(payload)));
    }
}
