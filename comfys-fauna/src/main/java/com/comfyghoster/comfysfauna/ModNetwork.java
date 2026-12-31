package com.comfyghoster.comfysfauna;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetwork {
    private ModNetwork() {
    }

    static void register(RegisterPayloadHandlersEvent event) {
        // Versión del "idioma" de red: cliente y servidor deben llevar la misma
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(LandPayload.TYPE, LandPayload.CODEC, (payload, context) -> context.enqueueWork(
                () -> ServerFauna.onLand(context.player(), payload)));
        // (la lambda hace que la clase del cliente solo se cargue en el cliente)
        registrar.playToClient(BouncePayload.TYPE, BouncePayload.CODEC, (payload, context) -> context.enqueueWork(
                () -> com.comfyghoster.comfysfauna.client.ClientFauna.onBounce(payload)));
    }
}
