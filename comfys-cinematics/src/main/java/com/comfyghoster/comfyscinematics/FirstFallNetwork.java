package com.comfyghoster.comfyscinematics;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

// Los mensajes del mod: los de la caída y el del teletransporte. Los manejadores del cliente van dentro de una lambda para que su
// clase solo se cargue en el cliente
public final class FirstFallNetwork {
    private FirstFallNetwork() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToClient(StartFallPayload.TYPE, StartFallPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> FirstFallClient.onStart(payload)));
        registrar.playToClient(FallPosePayload.TYPE, FallPosePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> FirstFallClient.onPose(payload)));
        registrar.playToServer(FallStagePayload.TYPE, FallStagePayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        FirstFallServer.onStage(player, payload.mode());
                    }
                }));
        // Alguien se teletransportó (TeleportWatcher): el efecto de viento, hojas y luz (TeleportFx)
        registrar.playToClient(TeleportPayload.TYPE, TeleportPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> TeleportFx.onPayload(payload)));
    }
}