package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.FistController.*;
import static com.comfyghoster.comfyscombat.client.ComboPicker.*;
import static com.comfyghoster.comfyscombat.client.AirMoves.*;
import static com.comfyghoster.comfyscombat.client.FistInput.*;
import static com.comfyghoster.comfyscombat.client.ImpactPredictor.*;
import static com.comfyghoster.comfyscombat.client.StrikeSteps.*;

import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.FistAction;
import com.comfyghoster.comfyscombat.Strike;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.ItemStack;

// La guardia en tu ordenador (parte de FistController): levantarla y bajarla, el boxeo cubierto, el bloqueo que avisa el servidor
// (y el contraataque que deja preparado) y la guardia rota
final class GuardClient {
    private GuardClient() {
    }

    // Cubrirse con el clic derecho: a puñetazos (la guardia de boxeo) y con espada (el parry: la espada por delante)
    static boolean wantsGuard(LocalPlayer player, boolean canGuard, boolean useDown) {
        // (en el suelo o en el aire. Con la espada y sin cargas de parry también se levanta: sigue valiendo para el parry; lo que no para
        // es un golpe fuera de la ventana, y eso lo decide y lo avisa el servidor)
        return canGuard && useDown && guardAllowed && useHeldTicks >= GUARD_DELAY_TICKS && !evading && ticks >= bounceFlipUntil;
    }

    static void startGuard(LocalPlayer player) {
        state = State.GUARDING;
        queued = false;
        stepDistance = 0.0;
        FistAnimator.playGuard(player);
        send(FistAction.GUARD_START, 0, 0);
    }

    // Boxeo: un clic cubierto empieza un combo de boxeo (uno al azar, distinto del anterior) o sigue el que va
    // (con espada: los combos de la guardia con espada; justo tras bloquear un golpe, el contraataque)
    static void boxingClick(LocalPlayer player) {
        boolean sword = currentKind(player) == Strike.Kind.SWORD;
        // (con los dos estilos de espada, desde la guardia sale la esgrima: vale aunque los combos de la guardia estén apagados)
        boolean fencing = sword && SwordStyle.on(player);
        if (sword ? !Config.SWORD_GUARD_COMBOS.get() && !fencing : !Config.BOXING.get()) {
            return;
        }
        switch (state) {
            case GUARDING -> {
                boxing = true;
                int pick;
                if (!sword) {
                    pick = pickBoxingCombo();
                } else if (fencing && !(Config.SWORD_GUARD_COMBOS.get() && riposteReady())) {
                    pick = SwordStyle.pickFromGuard();
                } else {
                    pick = pickSwordGuardCombo();
                }
                startStep(player, pick, 0);
            }
            case STRIKING -> {
                if (!boxing || comboBroken || Strike.isLast(combo, step)) {
                    return;
                }
                if (ticks - stepStartedAt >= chainOf(Strike.of(combo, step))) {
                    startStep(player, combo, step + 1);
                } else {
                    queued = true;
                    queuedCombo = -1;
                }
            }
            default -> {
            }
        }
    }

    // ---- Guardia con espada, contraataque y escudo
    // Hasta qué tick (de este reloj) el siguiente ataque es un contraataque (lo abre el servidor al bloquear: FistAction.BLOCKED)
    static long riposteUntil;

    // El servidor dice que acabas de bloquear un golpe (con la guardia o el escudo)
    public static void onBlocked() {
        riposteUntil = ticks + Math.max(1, Math.round(Config.RIPOSTE_WINDOW_SECONDS.get() * 20.0));
    }

    // El servidor te ha roto la guardia (un rompeguardias o un golpe de escudo enemigo): se bajan los brazos sin avisarle (ya la bajó)
    public static void serverBrokeGuard() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && state == State.GUARDING) {
            boxing = false;
            state = State.IDLE;
            FistAnimator.stop(player);
        }
    }

    static boolean riposteReady() {
        return ticks < riposteUntil;
    }

    // ¿Lleva un escudo en la otra mano (y no está en espera)?
    static boolean hasShield(LocalPlayer player) {
        net.minecraft.world.item.ItemStack off = player.getOffhandItem();
        return !off.isEmpty() && (off.getItem() instanceof net.minecraft.world.item.ShieldItem
                || off.canPerformAction(net.neoforged.neoforge.common.ItemAbilities.SHIELD_BLOCK))
                && !player.getCooldowns().isOnCooldown(off.getItem());
    }

    // Acabó el combo de boxeo: si se sigue cubriendo, vuelve la guardia (sin avisar al servidor: nunca la bajó); si no, se baja
    static void finishBoxing(LocalPlayer player, boolean stillHolding) {
        boxing = false;
        if (stillHolding && canFight(player) && !evading) {
            state = State.GUARDING;
            FistAnimator.playGuard(player);
        } else {
            stopGuard(player);
        }
    }

    static void stopGuard(LocalPlayer player) {
        state = State.IDLE;
        FistAnimator.stop(player);
        send(FistAction.GUARD_STOP, 0, 0);
    }
}
