package com.comfyghoster.comfysmovements;

import com.comfyghoster.comfysmovements.client.ClientPayloadHandler;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetwork {
    private ModNetwork() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        // Cliente -> servidor: el jugador hizo un movimiento (dash, doble salto, esquive, deslizamiento...)
        registrar.playToServer(MovePayload.TYPE, MovePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    Move move = Move.byId(payload.move());
                    if (move != null && context.player() instanceof ServerPlayer player) {
                        ServerMoves.handle(player, move);
                    }
                }));
        // Servidor -> cliente: otro jugador hizo un movimiento; se anima su personaje.
        // El manejador va dentro de una lambda para que la clase del cliente solo se cargue en el cliente
        registrar.playToClient(MoveAnimPayload.TYPE, MoveAnimPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientPayloadHandler.onMoveAnim(payload)));
        // Servidor -> jugadores cercanos: alguien hizo un esquive perfecto (texto flotante, zona lenta y efecto de pantalla)
        registrar.playToClient(PerfectDodgePayload.TYPE, PerfectDodgePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> ClientPayloadHandler.onPerfectDodge(payload)));
    }
}
