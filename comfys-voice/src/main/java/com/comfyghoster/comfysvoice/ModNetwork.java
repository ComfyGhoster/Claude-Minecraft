package com.comfyghoster.comfysvoice;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

// Registra los paquetes de red del mod, tanto en cliente como en servidor
@EventBusSubscriber(modid = ComfysVoice.MODID)
public class ModNetwork {
    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent event) {
        // "1" es la versión del protocolo; cámbiala si algún día cambia el formato de los paquetes
        // optional(): sin esto, NeoForge no deja entrar a un servidor si el mod está solo en uno de los dos lados. Antes de mandar un
        // paquete hay que mirar si el servidor lo entiende (ver ClientVoiceApi.send)
        PayloadRegistrar registrar = event.registrar("1").optional();
        registrar.playToServer(AttackPayload.TYPE, AttackPayload.STREAM_CODEC,
                (payload, context) -> VoiceEvents.onAttackClick(context.player()));
        registrar.playToServer(StrikePayload.TYPE, StrikePayload.STREAM_CODEC,
                (payload, context) -> VoiceEvents.onStrike(context.player()));
    }
}
