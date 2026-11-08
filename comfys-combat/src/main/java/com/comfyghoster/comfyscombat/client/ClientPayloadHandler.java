package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.FistAction;
import com.comfyghoster.comfyscombat.FistAnimPayload;
import com.comfyghoster.comfyscombat.FistBouncePayload;
import com.comfyghoster.comfyscombat.ShieldBashPayload;
import com.comfyghoster.comfyscombat.SpinAction;
import com.comfyghoster.comfyscombat.SpinAnimPayload;
import com.comfyghoster.comfyscombat.Strike;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;

// Lo que hace el cliente al recibir mensajes del servidor
public final class ClientPayloadHandler {
    private ClientPayloadHandler() {
    }

    // Otro jugador carga, cancela o gira: se anima su personaje en tu pantalla (con destellos y "ding" al cargar)
    public static void onSpinAnim(SpinAnimPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        SpinAction action = SpinAction.byId(payload.action());
        if (mc.level == null || action == null) {
            return;
        }
        Entity entity = mc.level.getEntity(payload.entityId());
        // El tuyo ya se animó al pulsar
        if (!(entity instanceof AbstractClientPlayer player) || player == mc.player) {
            return;
        }
        if (action.isChargeStart()) {
            ChargeFx.start(player);
        } else {
            ChargeFx.stop(player);
        }
        SpinAnimator.play(player, action);
        if (action.isSpin()) {
            SpinTrail.start(player, action);
            if (action.isKick()) {
                // Las hojas del elfo (Comfy's Tales) y demás avisos de barrido de pierna
                LegSweepEvents.fire(player);
            }
        }
    }

    // Otro jugador golpea con las manos o se cubre: se anima su personaje en tu pantalla
    public static void onFistAnim(FistAnimPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        FistAction action = FistAction.byId(payload.action());
        if (mc.level == null || action == null) {
            return;
        }
        Entity entity = mc.level.getEntity(payload.entityId());
        if (!(entity instanceof AbstractClientPlayer player) || player == mc.player) {
            return;
        }
        switch (action) {
            case STRIKE -> {
                Strike strike = Strike.of(payload.combo(), payload.step());
                if (strike != null) {
                    FistAnimator.playStrike(player, strike, payload.combo(), payload.step());
                }
            }
            case GUARD_START -> FistAnimator.playGuard(player);
            case GUARD_STOP -> FistAnimator.stop(player);
            // (en el combo viaja el estilo: el ágil lo hace con las dos piernas)
            case AIR_SMASH -> FistAnimator.playStrike(player,
                    Strike.Style.byOrdinal(payload.combo()) == Strike.Style.AGILE ? Strike.AIR_STOMP : Strike.AIR_SMASH);
            case DROPKICK -> FistAnimator.playStrike(player, Strike.DROPKICK);
            case JUMP_STAB_START -> FistAnimator.playJumpStabAir(player);
            case JUMP_STAB_LAND -> FistAnimator.playJumpStabLand(player);
        }
    }

    // A un jugador (tú también) se le agotó el escudo y empuja con él: se anima su personaje
    public static void onShieldBash(ShieldBashPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getEntity(payload.entityId()) instanceof AbstractClientPlayer player) {
            FistAnimator.playBash(player, payload.leftArm());
        }
    }

    // Tu martillazo o tu patada voladora acertó: rebotas
    public static void onFistBounce(FistBouncePayload payload) {
        FistController.onBounce(payload.x(), payload.y(), payload.z());
    }
}
