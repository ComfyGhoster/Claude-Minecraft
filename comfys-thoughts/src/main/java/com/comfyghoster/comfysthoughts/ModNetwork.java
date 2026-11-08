package com.comfyghoster.comfysthoughts;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

// Registra los paquetes de red del mod, tanto en cliente como en servidor
@EventBusSubscriber(modid = ComfysThoughts.MODID)
public class ModNetwork {
    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent event) {
        // "1" es la versión del protocolo; cámbiala si algún día cambia el formato de los paquetes.
        // "optional" permite entrar a servidores que no tengan el mod (simplemente no habrá aviso de herramienta rota)
        PayloadRegistrar registrar = event.registrar("1").optional();
        registrar.playToClient(ToolBrokenPayload.TYPE, ToolBrokenPayload.STREAM_CODEC, ClientPayloadHandler::handle);
        registrar.playToClient(KillPayload.TYPE, KillPayload.STREAM_CODEC, ClientPayloadHandler::handleKill);
    }
}
