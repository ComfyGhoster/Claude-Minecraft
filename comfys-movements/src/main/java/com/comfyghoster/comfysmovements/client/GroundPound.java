package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// EL TRASERO AL SUELO (agacharse en el aire), como en Mario 64: se para en seco, da una voltereta hecho una bola y cae recto, sentado, hasta el suelo.
// El daño, el empujón y que la caída duela menos los pone el servidor (GroundPoundServer); la onda, WindFx; la sacudida, MoveCamera.
// Para que no salga sin querer hay que PULSAR agacharse ya en el aire (mantenerlo desde el suelo no cuenta), con al menos
// groundPoundMinHeight bloques debajo, sin estar usando nada ni en pleno golpe de Comfy's Combat (el mazo en picado manda)
final class GroundPound {
    // Lo que dura la voltereta quieto en el aire (igual que su animación) y lo que se queda sentado en el suelo sin poder andar
    static final int SPIN_TICKS = 7;
    private static final int SIT_TICKS = 8;
    // Seguridad: no cae más de 15 segundos
    private static final int MAX_TICKS = 300;

    private enum Phase { NONE, SPIN, DROP, SIT }

    private static Phase phase = Phase.NONE;
    private static long phaseAt;
    private static long landedAt = Long.MIN_VALUE / 2;

    private GroundPound() {
    }

    static void reset() {
        phase = Phase.NONE;
    }

    // En la voltereta, cayendo o aún sentado (mientras, ningún otro movimiento: MovementController.canMove)
    static boolean isActive() {
        return phase != Phase.NONE;
    }

    // Cuándo dio contra el suelo (para la sacudida de la cámara)
    static long landedAt() {
        return landedAt;
    }

    static boolean tryStart(LocalPlayer player) {
        if (!Config.GROUND_POUND.get() || isActive() || player.onGround() || !MovementController.canMove(player) || player.isUsingItem()
                || player.hasEffect(MobEffects.LEVITATION) || DodgeMove.isBreakfallPending() || CombatLayers.striking(player)
                || nearGround(player)) {
            return false;
        }
        DodgeMove.cancel();
        DodgeBall.cancel();
        DashMove.cancelHandspring();
        DashMove.cancelDive();
        phase = Phase.SPIN;
        phaseAt = MovementController.now();
        hold(player, 0.14);
        MoveCamera.startSpin(SPIN_TICKS + 3, false, 1);
        MovementController.perform(player, Move.GROUND_POUND);
        return true;
    }

    private static boolean nearGround(LocalPlayer player) {
        Vec3 from = player.position();
        // (con la caja entera, no solo el centro: junto a un borde el centro queda sobre el vacío)
        return player.level().clip(new ClipContext(from, from.add(0.0, -Config.GROUND_POUND_MIN_HEIGHT.get(), 0.0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player)).getType() != HitResult.Type.MISS
                || !player.level().noCollision(player, player.getBoundingBox().move(0.0, -Config.GROUND_POUND_MIN_HEIGHT.get(), 0.0)
                        .expandTowards(0.0, Config.GROUND_POUND_MIN_HEIGHT.get(), 0.0));
    }

    private static void hold(LocalPlayer player, double y) {
        player.setDeltaMovement(0.0, y, 0.0);
    }

    // Cada tick, antes que JumpController (que mientras tanto no pone ni caídas ni aterrizajes)
    static void tick(LocalPlayer player) {
        if (!isActive()) {
            return;
        }
        long elapsed = MovementController.now() - phaseAt;
        // Algo lo interrumpió: el agua, una escalera, élitros, montarse...
        if (!MovementController.isFree(player) || elapsed > MAX_TICKS) {
            if (player.isInWater() && phase == Phase.DROP && Config.CANNONBALL.get()) {
                MovementController.perform(player, Move.CANNONBALL_SPLASH);
            }
            phase = Phase.NONE;
            return;
        }
        switch (phase) {
            case SPIN -> {
                if (elapsed >= SPIN_TICKS) {
                    phase = Phase.DROP;
                    phaseAt = MovementController.now();
                    hold(player, -Config.GROUND_POUND_SPEED.get());
                } else {
                    // (un pelín hacia arriba al empezar, y luego quieto)
                    hold(player, elapsed < 2 ? 0.14 : 0.02);
                }
                if (player.onGround()) {
                    land(player);
                }
            }
            case DROP -> {
                if (player.onGround()) {
                    land(player);
                } else {
                    hold(player, -Config.GROUND_POUND_SPEED.get());
                }
            }
            case SIT -> {
                if (elapsed >= SIT_TICKS || !player.onGround()) {
                    phase = Phase.NONE;
                }
            }
            default -> {
            }
        }
    }

    private static void land(LocalPlayer player) {
        phase = Phase.SIT;
        phaseAt = MovementController.now();
        landedAt = phaseAt;
        // (en el slime rebota un poco, no hasta donde empezó)
        hold(player, Math.min(player.getDeltaMovement().y, 0.5));
        MovementController.perform(player, Move.GROUND_POUND_LAND);
    }
}
