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
        Move move = Move.byId(payload.move());
        if (mc.level == null || move == null) {
            return;
        }
        Entity entity = mc.level.getEntity(payload.entityId());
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
        MoveAnimator.play(player, move);
    }

    // Alguien (tú u otro jugador cercano) hizo un esquive perfecto
    public static void onPerfectDodge(PerfectDodgePayload payload) {
        DodgedText.add(payload.dodgerId());
        SlowMotionFx.onPerfectDodge(payload);
    }
}
