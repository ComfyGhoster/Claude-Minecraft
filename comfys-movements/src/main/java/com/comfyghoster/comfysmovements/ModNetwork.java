package com.comfyghoster.comfysmovements;

import com.comfyghoster.comfysmovements.client.ClientPayloadHandler;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetwork {
    private ModNetwork() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        // Versión del "idioma" de red: cliente y servidor tienen que llevar la misma. "2": movimientos nuevos (subirse a la
        // orilla y abrir puertas de un golpe). "3": correr rápido. "4": hambre de los demás (cojera). "5": salto de valla (FENCE_VAULT). "6": salto libre desde la pared (CLING_JUMP)
        // "8": tropezar corriendo con hambre (TRIP). "9": el trasero al suelo y la bola del esquive
        PayloadRegistrar registrar = event.registrar("9");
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
        // Servidor -> quien ve a un jugador: si tiene hambre (para que Comfy's Animations dibuje su cojera)
        registrar.playToClient(HungerPayload.TYPE, HungerPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfysmovements.client.OtherPlayersHunger.set(payload.playerId(), payload.hungry())));
    }
}
