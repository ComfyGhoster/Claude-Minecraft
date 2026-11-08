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
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(AttackPayload.TYPE, AttackPayload.STREAM_CODEC,
                (payload, context) -> VoiceEvents.onAttackClick(context.player()));
    }
}
