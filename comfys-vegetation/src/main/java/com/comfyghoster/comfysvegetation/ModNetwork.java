package com.comfyghoster.comfysvegetation;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ModNetwork {
    private ModNetwork() {
    }

    static void register(RegisterPayloadHandlersEvent event) {
        // Versión del "idioma" de red: cliente y servidor deben llevar la misma
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(Payloads.GlideRequest.TYPE, Payloads.GlideRequest.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                Glide.request(player, payload.mode());
            }
        }));
        // (las lambdas hacen que las clases del cliente solo se carguen en el cliente)
        registrar.playToClient(Payloads.GlideSync.TYPE, Payloads.GlideSync.CODEC, (payload, context) -> context.enqueueWork(
                () -> com.comfyghoster.comfysvegetation.client.GlideClient.onSync(payload)));
        registrar.playToClient(Payloads.Launch.TYPE, Payloads.Launch.CODEC, (payload, context) -> context.enqueueWork(
                () -> com.comfyghoster.comfysvegetation.client.GlideClient.onLaunch(payload)));
    }
}
