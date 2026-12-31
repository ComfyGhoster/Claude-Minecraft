package com.comfyghoster.comfysscarymonsters;

import com.comfyghoster.comfysscarymonsters.attack.GrabManager;
import com.comfyghoster.comfysscarymonsters.client.GrabClient;
import com.comfyghoster.comfysscarymonsters.client.MobAnimClient;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

// Mensajes entre servidor y clientes. Cliente y servidor tienen que llevar la misma "versión" de mensajes
public final class ModNetwork {
    private ModNetwork() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        // Versión 5: la 1 solo tenía el rugido; la 2, sin el arco a la espalda; la 3, sin el indicador del sigilo; la 4, sin la luna zombie
        PayloadRegistrar registrar = event.registrar("5");
        // Servidor -> clientes: el evento lunar de esta noche (la luna zombie depende de la semilla, que el cliente no tiene).
        // Solo guarda dos números en una clase común: no hace falta separar el cliente
        registrar.playToClient(com.comfyghoster.comfysscarymonsters.moon.MoonSyncPayload.TYPE,
                com.comfyghoster.comfysscarymonsters.moon.MoonSyncPayload.CODEC,
                (payload, context) -> context.enqueueWork(
                        () -> com.comfyghoster.comfysscarymonsters.moon.MoonClientState.set(payload.night(), payload.event())));
        // Servidor -> un jugador: los monstruos que le han notado (el indicador de detección del sigilo)
        registrar.playToClient(com.comfyghoster.comfysscarymonsters.stealth.StealthPayload.TYPE,
                com.comfyghoster.comfysscarymonsters.stealth.StealthPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfysscarymonsters.client.StealthClient.onPayload(payload)));
        // Servidor -> clientes: un mob empieza una animación (rugir, abalanzarse, agarrar, tambalearse).
        // Los manejadores del cliente van dentro de lambdas para que esas clases solo se carguen en el cliente
        registrar.playToClient(MobAnimPayload.TYPE, MobAnimPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> MobAnimClient.onAnim(payload)));
        // Servidor -> el jugador agarrado: estado del agarre y progreso de la barra
        registrar.playToClient(GrabStatePayload.TYPE, GrabStatePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> GrabClient.onGrabState(payload)));
        // Servidor -> clientes: un esqueleto se echa el arco a la espalda o lo vuelve a sacar
        registrar.playToClient(BowStatePayload.TYPE, BowStatePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfysscarymonsters.client.BowClient.onBowState(payload)));
        // Cliente -> servidor: pulsaciones de saltar para soltarse
        registrar.playToServer(EscapePayload.TYPE, EscapePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        GrabManager.onEscapePresses(player, payload.presses());
                    }
                }));
    }
}
