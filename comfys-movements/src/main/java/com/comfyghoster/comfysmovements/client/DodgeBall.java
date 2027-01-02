package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// LA BOLA (saltar en pleno esquive): el esquive no se corta, se convierte en un salto hecho una bola que gira (BallAnimator). Conserva parte del
// impulso del esquive y lo va perdiendo en el aire, se puede ir curvando con las teclas y, al caer, sale rodando un poco. No gasta el doble salto
final class DodgeBall {
    // Lo mínimo que lleva al empezar y lo que añade el salto (bloques por tick)
    private static final double MIN_SPEED = 0.3;
    private static final double BOOST = 0.85;
    private static final double AIR_DECAY = 0.97;
    // Grados por tick que se puede girar el rumbo con las teclas
    private static final double STEER = 4.0;
    // Al caer: los ticks que sigue rodando y lo que se frena en cada uno
    private static final int ROLL_OUT_TICKS = 4;
    private static final double ROLL_OUT_DECAY = 0.78;
    private static final int GRACE_TICKS = 3;
    private static final int MAX_TICKS = 80;

    private static Vec3 direction;
    private static double speed;
    private static long startedAt;
    private static int rollOut;

    private DodgeBall() {
    }

    static boolean isActive() {
        return direction != null;
    }

    static void cancel() {
        direction = null;
    }

    // Espacio (se llama solo al PULSARLO). true = era para esto
    static boolean tryStart(LocalPlayer player) {
        Vec3 dodge = DodgeMove.recentDirection();
        if (!Config.DODGE_BALL.get() || dodge == null || isActive() || !MovementController.canMove(player)) {
            return false;
        }
        direction = dodge;
        speed = Math.max(MIN_SPEED, DodgeMove.speedNow()) * BOOST;
        startedAt = MovementController.now();
        rollOut = 0;
        DodgeMove.cancel();
        player.resetFallDistance();
        player.setDeltaMovement(direction.x * speed, Config.DODGE_BALL_LIFT.get(), direction.z * speed);
        MovementController.perform(player, Move.DODGE_BALL);
        return true;
    }

    // Cualquier otro movimiento (dash, doble salto, paredes...) toma el relevo; los aterrizajes y las caídas, no
    static void onOtherMove(Move move) {
        if (move != Move.DODGE_BALL && !move.isLanding() && move != Move.FALL_GLIDE) {
            cancel();
        }
    }

    static void tick(LocalPlayer player) {
        if (direction == null) {
            return;
        }
        long elapsed = MovementController.now() - startedAt;
        if (player.horizontalCollision || elapsed > MAX_TICKS || !MovementController.canMove(player)) {
            cancel();
            return;
        }
        if (player.onGround() && elapsed >= GRACE_TICKS) {
            if (++rollOut > ROLL_OUT_TICKS) {
                cancel();
                return;
            }
            speed *= ROLL_OUT_DECAY;
        } else {
            speed *= AIR_DECAY;
            steer(player);
        }
        player.setDeltaMovement(direction.x * speed, player.getDeltaMovement().y, direction.z * speed);
    }

    private static void steer(LocalPlayer player) {
        Vec3 wanted = MovementController.forward(player).scale(player.input.forwardImpulse)
                .add(MovementController.left(player).scale(player.input.leftImpulse));
        if (wanted.lengthSqr() < 0.01) {
            return;
        }
        double now = Math.toDegrees(Math.atan2(direction.z, direction.x));
        double target = Math.toDegrees(Math.atan2(wanted.z, wanted.x));
        double angle = Math.toRadians(now + Mth.clamp(Mth.wrapDegrees(target - now), -STEER, STEER));
        direction = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
    }
}
