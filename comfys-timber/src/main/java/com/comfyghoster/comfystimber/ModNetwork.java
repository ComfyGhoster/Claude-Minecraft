package com.comfyghoster.comfystimber;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetwork {
    private ModNetwork() {
    }

    static void register(RegisterPayloadHandlersEvent event) {
        // Versión del "idioma" de red: cliente y servidor deben llevar la misma
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(ChopHitPayload.TYPE, ChopHitPayload.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                ServerTimber.onHit(player, payload.pos(), payload.face());
            }
        }));
        // (la lambda hace que la clase del cliente solo se cargue en el cliente)
        registrar.playToClient(ChopStatePayload.TYPE, ChopStatePayload.CODEC, (payload, context) -> context.enqueueWork(
                () -> com.comfyghoster.comfystimber.client.ChopClient.onState(payload)));
    }
}
