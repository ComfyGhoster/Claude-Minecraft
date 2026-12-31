package com.comfyghoster.comfyscinematics;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;

// Lo que hace el cliente al recibir los mensajes de la caída (solo se carga en el cliente)
final class FirstFallClient {
    private FirstFallClient() {
    }

    // Eres tú: el servidor te subió al cielo, empieza la cinemática en cuanto el terreno esté cargado
    static void onStart(StartFallPayload payload) {
        CinematicDirector.onFallStart(payload);
    }

    // Otro jugador cae, está tumbado o se levanta: se le pone la pose (la tuya la lleva la cinemática)
    static void onPose(FallPosePayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getEntity(payload.entityId()) instanceof AbstractClientPlayer player && player != mc.player) {
            FallPose.apply(player, payload.mode());
        }
    }
}