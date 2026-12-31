package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.Config;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

// SIN PODER MOVERSE un momento (solo el jugador propio):
//  - aturdido por una caída fuerte (lo avisa el servidor): se corta lo que estuviera haciendo
//  - bloqueado al caer en una bala de heno (lockFor): igual, pero sin cortar nada más
//  - la pirueta del rebote de Comfy's Combat (mortal hacia atrás tras la pisada en diagonal o el martillazo): no se anda, ni se salta, ni
//    hay dash, esquive ni nada de Movements hasta que acabe (como el aturdimiento, pero sin cortar nada ni bajar la cámara)
// (Antes estaba dentro de MovementController; Combat sigue llamando a los métodos de allí, que pasan aquí)
final class StunState {
    // Aturdido: desde cuándo y hasta cuándo (0 = nunca). La cámara (MoveCamera) baja con el golpe desde stunStartedAt
    private static long stunStartedAt;
    private static long stunUntil;
    private static long bounceFlipUntil = Long.MIN_VALUE / 2;

    private StunState() {
    }

    static void reset() {
        stunUntil = 0;
        bounceFlipUntil = Long.MIN_VALUE / 2;
    }

    static void startStun(LocalPlayer player) {
        long now = MovementController.now();
        stunStartedAt = now;
        stunUntil = now + Config.toTicks(Config.HARD_LANDING_SECONDS.get());
        DodgeMove.cancel();
        DashMove.cancelHandspring();
        SlideMove.end(player);
        WallRunController.stop(player);
        ClimbController.release(player);
        player.setSprinting(false);
        DashMove.cancelDive();
        MoveCamera.cancelSpin();
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(0.0, motion.y, 0.0);
    }

    static void lockFor(LocalPlayer player, int lockTicks) {
        long now = MovementController.now();
        stunStartedAt = now;
        stunUntil = Math.max(stunUntil, now + lockTicks);
        player.setSprinting(false);
    }

    static void startBounceFlip(int lengthTicks) {
        bounceFlipUntil = MovementController.now() + lengthTicks;
    }

    static boolean isStunned() {
        return MovementController.now() < stunUntil;
    }

    static boolean isBounceFlipping() {
        return MovementController.now() < bounceFlipUntil;
    }

    // Para la bajada de cámara del golpe: desde cuándo (y si alguna vez hubo)
    static long stunStartedAt() {
        return stunStartedAt;
    }

    static boolean everStunned() {
        return stunUntil != 0;
    }
}
