package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.Move;
import com.comfyghoster.comfysmovements.MoveAnimPayload;
import com.comfyghoster.comfysmovements.PerfectDodgePayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;

// Lo que hace el cliente al recibir mensajes del servidor
public final class ClientPayloadHandler {
    private ClientPayloadHandler() {
    }

    // Otro jugador ha hecho un movimiento: se anima su personaje en tu pantalla
    public static void onMoveAnim(MoveAnimPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Move move = Move.byId(payload.move());
        Entity entity = mc.level.getEntity(payload.entityId());
        // Un mob que se mueve como el jugador (MobMoves: Asha, de Comfy's Companions). Movimiento -1 = quitar el que tenga
        if (entity instanceof net.minecraft.world.entity.Mob mob) {
            if (move == null) {
                MobMoveAnimator.stop(mob);
            } else {
                MobMoveAnimator.play(mob, move);
            }
            return;
        }
        if (move == null) {
            return;
        }
        if (!(entity instanceof AbstractClientPlayer player)) {
            return;
        }
        if (player == mc.player) {
            // Lo tuyo ya se animó al pulsar la tecla. Lo único que decide el servidor es la caída fuerte: te deja aturdido
            if (move == Move.HARD_LANDING) {
                MovementController.startStun(mc.player);
                MoveAnimator.play(player, move);
            }
            return;
        }
        // Otro jugador empieza o deja de correr rápido: sus brazos de dibujo animado (StepAnimator)
        if (move == Move.FAST_SPRINT_START || move == Move.FAST_SPRINT_END) {
            FastSprint.onRemote(player, move == Move.FAST_SPRINT_START);
            return;
        }
        // Otro jugador empieza o deja de remar rápido: sus remos (y sus brazos) van más rápido
        if (move == Move.FAST_ROW_START || move == Move.FAST_ROW_END) {
            com.comfyghoster.comfysmovements.BoatRowing.setRemote(player, move == Move.FAST_ROW_START);
            return;
        }
        MoveAnimator.play(player, move);
    }

    // Alguien (tú u otro jugador cercano) hizo un esquive perfecto
    public static void onPerfectDodge(PerfectDodgePayload payload) {
        // El "¡Esquivado!" que flota sobre quien esquivó (Core)
        if (payload.text() && com.comfyghoster.comfysmovements.Config.SHOW_DODGED_TEXT.get()) {
            com.comfyghoster.comfyscore.api.client.FloatingText.add(payload.dodgerId(),
                    net.minecraft.network.chat.Component.translatable("comfysmovements.dodged"), 0xFFFFFF);
        }
        SlowMotionFx.onPerfectDodge(payload);
    }
}
