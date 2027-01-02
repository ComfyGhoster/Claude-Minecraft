package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.FistController.*;
import static com.comfyghoster.comfyscombat.client.ComboPicker.*;
import static com.comfyghoster.comfyscombat.client.AirMoves.*;
import static com.comfyghoster.comfyscombat.client.GuardClient.*;
import static com.comfyghoster.comfyscombat.client.FistInput.*;
import static com.comfyghoster.comfyscombat.client.StrikeSteps.*;

import com.comfyghoster.comfyscombat.FistTargets;
import com.comfyghoster.comfyscombat.Strike;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;

// Adelantar el impacto de tus golpes en tu pantalla (parte de FistController): el golpe se ve llegar al instante en vez de esperar
// la respuesta del servidor; luego, cuando el servidor confirma, no se repite el efecto
final class ImpactPredictor {
    private ImpactPredictor() {
    }

    static long predictedAt = Long.MIN_VALUE / 2;
    static final java.util.Set<Integer> PREDICTED = new java.util.HashSet<>();
    // Ticks durante los que el aviso del servidor se toma como "el mismo golpe" que ya se adelantó
    static final int PREDICTION_MATCH_TICKS = 4;

    // El impacto número "index" de tu golpe llega en tu pantalla: con las mismas reglas que el servidor (FistTargets.forStrike)
    // se mira a quién alcanza y, si le da a alguien, la pausa de impacto, el destello y la sacudida empiezan en este mismo tick.
    // Quien decide el daño sigue siendo el servidor; su aviso (HitPayload) llega un poco después y ya no repite la pausa
    static boolean predictImpact(LocalPlayer player, Strike strike, int index, int aim) {
        // (el bumerán del mazo no golpea al soltarlo: golpea al llegar, MaceToss)
        if (strike == Strike.MACE_TOSS && com.comfyghoster.comfyscombat.Config.MACE_BOOMERANG.get()) {
            return false;
        }
        java.util.List<LivingEntity> targets = FistTargets.forStrike(player, strike, index, aim);
        if (targets.isEmpty()) {
            return false;
        }
        int pause = com.comfyghoster.comfyscombat.HitStopTimes.of(strike, index);
        int strength = com.comfyghoster.comfyscombat.HitStopTimes.strength(strike, index);
        double height = strike.power == Strike.Power.AIR_SMASH ? player.getBbHeight() * 0.3
                : com.comfyghoster.comfyscombat.StrikeShape.impactHeight(player, strike, index, aim);
        if (com.comfyghoster.comfyscombat.StabAim.directed(strike)) {
            // (donde clava la punta)
            LivingEntity stabbed = targets.get(0);
            height = StabGuide.point(strike, stabbed, 1.0f).y - player.getY();
        }
        PREDICTED.clear();
        java.util.List<Integer> ids = new java.util.ArrayList<>();
        for (LivingEntity target : targets) {
            PREDICTED.add(target.getId());
            ids.add(target.getId());
            ImpactFx.hit(target, player, strength, pause, height);
        }
        predictedAt = ticks;
        if (pause > 0) {
            HitStop.freeze(player.getId(), pause);
            FistAnimator.delay(player, pause);
            FistAnimator.impact(player, strength);
            onLocalHitStop(pause);
        }
        CameraShake.kick(strength);
        ReachHighlight.markHit(ids);
        return true;
    }

    // A quién apunta el golpe que estás dando ahora (-1 = a nadie): para que el brazo y la estela vayan a él
    static int currentAim() {
        return state == State.STRIKING ? strikeAim : -1;
    }

    // Con retraso en la conexión, el aviso llega ese tiempo más tarde: se espera también (si no, el golpe se congelaba dos veces). En un
    // mundo tuyo el retraso es 0 y nada cambia
    private static final int MAX_LATENCY_TICKS = 20;

    private static int latencyTicks() {
        LocalPlayer player = net.minecraft.client.Minecraft.getInstance().player;
        net.minecraft.client.multiplayer.PlayerInfo info = player == null ? null : player.connection.getPlayerInfo(player.getUUID());
        return info == null ? 0 : Math.max(0, Math.min(MAX_LATENCY_TICKS, info.getLatency() / 50));
    }

    // ¿El aviso del servidor de que tu golpe acertó es el que ya se adelantó en tu pantalla? (entonces no se repite la pausa)
    static boolean wasPredicted() {
        return ticks - predictedAt <= PREDICTION_MATCH_TICKS + latencyTicks();
    }

    // ¿A este ya se le hizo el destello al adelantar el golpe?
    static boolean wasPredicted(int targetId) {
        return wasPredicted() && PREDICTED.contains(targetId);
    }

    // El aviso del servidor puede llegar un tick ANTES que el impacto en tu pantalla (en los golpes encadenados). Es el mismo impacto: se da ya
    // por hecho. Si no, al llegar el tuyo se repetía la pausa y el golpe se congelaba dos veces
    static final int SERVER_EARLY_TICKS = 2;

    static void serverHitFirst() {
        if (state != State.STRIKING) {
            return;
        }
        Strike strike = Strike.of(combo, step);
        if (nextImpact < strike.impactCount() && ticks - stepStartedAt >= strike.impactTick(nextImpact) - SERVER_EARLY_TICKS) {
            nextImpact++;
            stepConnected = true;
        }
    }

    // Tu golpe acertó y hubo pausa de impacto: el golpe que llevas dura esos ticks más (su animación estuvo congelada), así que
    // el siguiente del combo, la pausa tras el remate y la persecución en el aire también esperan lo mismo (el servidor igual)
    static void onLocalHitStop(int pauseTicks) {
        if (state == State.STRIKING) {
            stepStartedAt += pauseTicks;
        } else if (state == State.SPECIAL) {
            specialStartedAt += pauseTicks;
        }
        if (recoveryUntil > ticks) {
            recoveryUntil += pauseTicks;
        }
        if (chaseUntil > ticks) {
            chaseUntil += pauseTicks;
        }
    }
}
