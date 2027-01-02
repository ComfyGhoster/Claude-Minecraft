package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.BlockedPayload;
import com.comfyghoster.comfyscombat.FistAction;
import com.comfyghoster.comfyscombat.FistAnimPayload;
import com.comfyghoster.comfyscombat.FistBouncePayload;
import com.comfyghoster.comfyscombat.HitPayload;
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

    // Cómo está un jugador derribado (tú u otro)
    public static void onDowned(com.comfyghoster.comfyscombat.DownedPayload payload) {
        DownedClient.onPayload(payload);
    }

    // Otro jugador derribado se dio un empujón: su voltereta
    public static void onShoveAnim(com.comfyghoster.comfyscombat.ShoveAnimPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getEntity(payload.entityId()) instanceof AbstractClientPlayer player && player != mc.player) {
            DownedRoll.play(player);
        }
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
        if (action.isUpSpin()) {
            LegSweepEvents.fire(player);
        }
        if (action.isCleave()) {
            AxeCleaveFx.start(player, action);
        }
        // La ráfaga ascendente: sus tres estelas hacia arriba
        if (action.isFlurry()) {
            SwingTrails.upFlurry(player, action.isGreat());
        }
        // El tajazo a la carrera: su estela hacia delante
        if (action.isRunSlash()) {
            SwingTrails.runSlash(player, action.isGreat());
        }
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
        // Avisos para ti mismo: acabas de bloquear (ventana del contraataque) o te han roto la guardia
        if (entity != null && entity == mc.player) {
            if (action == FistAction.BLOCKED) {
                GuardClient.onBlocked();
            } else if (action == FistAction.GUARD_STOP) {
                GuardClient.serverBrokeGuard();
            } else if (action == FistAction.STRIKE && payload.combo() == com.comfyghoster.comfyscombat.Combo.SHAKE_OFF.id) {
                // (quitarse al zombi de encima lo decide el servidor: el propio jugador también lo recibe)
                Strike strike = Strike.of(payload.combo(), payload.step());
                if (strike != null) {
                    FistAnimator.playStrike(mc.player, strike, payload.combo(), payload.step());
                }
            }
            return;
        }
        if (!(entity instanceof AbstractClientPlayer player) || player == mc.player) {
            return;
        }
        switch (action) {
            case STRIKE -> {
                Strike strike = Strike.of(payload.combo(), payload.step());
                if (strike != null) {
                    FistAnimator.playRemoteStrike(player, strike, payload.combo(), payload.step(), payload.target());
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
            case MACE_DIVE -> MaceDive.playAir(player);
            case MACE_DIVE_SWING -> MaceDive.playHit(player);
            case MACE_DIVE_LAND -> MaceDive.playLand(player);
            case MACE_DIVE_TURN -> MaceDive.playTurn(player);
            case MACE_DIVE_CUSHION -> MaceDive.playCushion(player, payload.combo() == 1);
            case PLUNGE_START -> FistAnimator.playPlungeAir(player);
            case PLUNGE_LAND -> FistAnimator.playPlungeLand(player);
            // (en el combo va qué golpe es: puñetazo, patada, martillazo o pisotón)
            case BLOCK_STRIKE -> MiningSwing.playRemote(player, payload.combo());
            // (en el combo va el brazo: 1 = el izquierdo)
            case BLOCK_PLACE -> PlaceSwing.playRemote(player, payload.combo() == 1);
            case SLIDE_KICK -> FistAnimator.playStrike(player, Strike.SLIDE_KICK);
            case DIVE_KICK -> FistAnimator.playStrike(player, Strike.DIVE_KICK, payload.combo() == Strike.DIAGONAL_STOMP_VARIANT ? Strike.DIAGONAL_STOMP_VARIANT : -1, 0);
            // Otro jugador disparó con el arco en el aire: su voltereta hacia atrás y la ráfaga de viento del disparo
            case AIR_BOW_FLIP -> {
                FistAnimator.playAirBowFlip(player);
                player.level().addParticle(net.minecraft.core.particles.ParticleTypes.SMALL_GUST, player.getX(), player.getY() + 1.0,
                        player.getZ(), 0.0, 0.0, 0.0);
                player.level().playLocalSound(player.getX(), player.getY(), player.getZ(), net.minecraft.sounds.SoundEvents.BREEZE_JUMP,
                        net.minecraft.sounds.SoundSource.PLAYERS, 0.45f, 1.3f, false);
            }
        }
    }

    // A un jugador (tú también) se le agotó el escudo y empuja con él: se anima su personaje
    // El "¡Bloqueado!" que flota en el aire sobre quien paró un filo con los puños
    public static void onBlocked(BlockedPayload payload) {
        if (com.comfyghoster.comfyscombat.Config.BLOCKED_TEXT.get()) {
            com.comfyghoster.comfyscore.api.client.FloatingText.add(payload.entityId(),
                    net.minecraft.network.chat.Component.translatable("comfyscombat.blocked"), 0xFFD98A);
        }
    }

    public static void onShieldBash(ShieldBashPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getEntity(payload.entityId()) instanceof AbstractClientPlayer player) {
            FistAnimator.playBash(player, payload.leftArm());
        }
    }

    // Tu martillazo o tu patada voladora acertó: rebotas
    public static void onDuelFx(com.comfyghoster.comfyscombat.DuelFxPayload payload) {
        DuelClient.onFx(payload);
    }

    public static void onTangle(com.comfyghoster.comfyscombat.TanglePayload payload) {
        TangleClient.onTangle(payload);
    }

    public static void onLatch(com.comfyghoster.comfyscombat.LatchPayload payload) {
        WaterLatch.onLatch(payload.target(), payload.state());
    }

    public static void onFistBounce(FistBouncePayload payload) {
        AirMoves.onBounce(payload.x(), payload.y(), payload.z());
    }

    // Un golpe acertó (tuyo o de otro jugador que ves): la pausa de impacto, el destello y el temblor de los golpeados y, si es
    // tuyo, la sacudida de cámara y los tiempos de tu combo (esperan lo mismo que la pausa, como en el servidor)
    public static void onHit(HitPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Entity attacker = mc.level.getEntity(payload.attackerId());
        int ticks = payload.ticks();
        boolean mine = attacker != null && attacker == mc.player;
        // Tu golpe ya se adelantó en tu pantalla (ImpactPredictor.predictImpact): la pausa, el destello y la sacudida ya se
        // hicieron justo en el impacto. Solo falta el destello de los golpeados que no se vieron venir
        boolean predicted = mine && payload.freezeAttacker() && ImpactPredictor.wasPredicted();
        if (com.comfyghoster.comfyscombat.ComfysCombat.LOGGER.isDebugEnabled()) {
            // (cuándo llega el aviso, para medir el retraso respecto a la animación)
            com.comfyghoster.comfyscombat.ComfysCombat.LOGGER.debug("[hit] tick {} pause {} strength {} targets {} predicted {}",
                    FxClock.ticks(), ticks, payload.strength(), payload.targets(), predicted);
        }
        if (predicted) {
            for (int id : payload.targets()) {
                ScaryMonstersCompat.hit(id, payload.strength());
                Entity target = mc.level.getEntity(id);
                if (target != null && !ImpactPredictor.wasPredicted(id)) {
                    ImpactFx.hit(target, attacker, payload.strength(), ticks, payload.height());
                }
            }
            ReachHighlight.markHit(payload.targets());
            return;
        }
        if (ticks > 0 && payload.freezeAttacker()) {
            HitStop.freeze(payload.attackerId(), ticks);
            if (attacker instanceof AbstractClientPlayer player) {
                FistAnimator.delay(player, ticks);
                FistAnimator.impact(player, payload.strength());
                SpinAnimator.delay(player, ticks);
                RushAnimator.delay(player, ticks);
            }
        }
        for (int id : payload.targets()) {
            Entity target = mc.level.getEntity(id);
            if (target != null) {
                ImpactFx.hit(target, attacker, payload.strength(), ticks, payload.height());
                // (Scary Monsters: la reacción del golpeado, a juego con la fuerza del golpe)
                ScaryMonstersCompat.hit(id, payload.strength());
            }
        }
        if (mine) {
            // Un golpe de tu ataque giratorio: su impact frame en pantalla
            if (!payload.targets().isEmpty() && attacker instanceof AbstractClientPlayer spinner && SpinAnimator.isAnimating(spinner)) {
                SpinImpactFrame.trigger(payload.strength());
            }
            if (payload.freezeAttacker()) {
                // (antes de alargar el golpe: mira por dónde va)
                ImpactPredictor.serverHitFirst();
            }
            if (ticks > 0 && payload.freezeAttacker()) {
                ImpactPredictor.onLocalHitStop(ticks);
            }
            CameraShake.kick(payload.strength());
            ReachHighlight.markHit(payload.targets());
        }
    }
}
