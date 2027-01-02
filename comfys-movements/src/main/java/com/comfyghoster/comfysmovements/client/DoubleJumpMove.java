package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

// EL DOBLE SALTO (pulsar saltar en el aire, una vez por salto) y el MORTAL HACIA ATRÁS (el doble salto yendo hacia atrás, y el que pide
// Comfy's Combat). Los saltos normales y la bomba son de JumpController
// (Antes estaba dentro de MovementController)
final class DoubleJumpMove {
    // Ticks en el aire antes de permitir el doble salto (evita que el mismo salto desde el suelo cuente como doble)
    private static final int DOUBLE_JUMP_MIN_AIR_TICKS = 2;
    // El mortal hacia atrás: velocidad hacia atrás (bloques por tick) y lo que se conserva de la que llevaba
    private static final double BACKFLIP_BACK_SPEED = 0.38;
    private static final double BACKFLIP_KEEP = 0.25;

    private static int airTicks;
    private static boolean doubleJumpUsed;
    // Para Comfy's Combat: cuándo fue el doble salto (no el mortal) de este vuelo, para la patada en picado, y si está en pleno mortal
    // hacia atrás (los dos se olvidan al tocar el suelo)
    private static long doubleJumpAt = Long.MIN_VALUE / 2;
    private static boolean backflipping;

    private DoubleJumpMove() {
    }

    static void reset() {
        airTicks = 0;
        doubleJumpUsed = false;
        doubleJumpAt = Long.MIN_VALUE / 2;
        backflipping = false;
    }

    // Cada tick: en el suelo (o en el agua, la lava o una escalera) se recupera todo; en el aire se cuentan los ticks
    static void tickAir(LocalPlayer player) {
        if (player.onGround() || player.isInWater() || player.isInLava() || player.onClimbable()) {
            airTicks = 0;
            doubleJumpUsed = false;
            doubleJumpAt = Long.MIN_VALUE / 2;
            backflipping = false;
            DodgeMove.onGround();
            DashMove.onGround();
        } else {
            airTicks++;
        }
    }

    static boolean isUsed() {
        return doubleJumpUsed;
    }

    static void tryDoubleJump(LocalPlayer player) {
        if (!Config.DOUBLE_JUMP.get() || player.onGround() || airTicks < DOUBLE_JUMP_MIN_AIR_TICKS || doubleJumpUsed
                || !MovementController.canMove(player)) {
            return;
        }
        doubleJumpUsed = true;
        Vec3 motion = player.getDeltaMovement();
        player.resetFallDistance();
        // Yendo hacia atrás (S), el doble salto es un mortal hacia atrás, saliendo despedido hacia atrás (también tras saltar de
        // una pared). La cámara da la vuelta con él (hacia atrás) en primera persona
        if (Config.WALL_BACKFLIP.get() && player.input.forwardImpulse < -MovementController.INPUT_THRESHOLD) {
            Vec3 back = MovementController.forward(player).scale(-BACKFLIP_BACK_SPEED);
            player.setDeltaMovement(motion.x * BACKFLIP_KEEP + back.x, Config.DOUBLE_JUMP_POWER.get(),
                    motion.z * BACKFLIP_KEEP + back.z);
            MoveCamera.startSpin(MoveAnimations.lengthTicks(Move.WALL_BACKFLIP), false, -1);
            MovementController.perform(player, Move.WALL_BACKFLIP);
            backflipping = true;
            return;
        }
        player.setDeltaMovement(motion.x, Config.DOUBLE_JUMP_POWER.get(), motion.z);
        // (este arco no flota en su cima, al revés que el salto normal: ver JumpHang)
        JumpHang.onDoubleJump();
        doubleJumpAt = MovementController.now();
        MovementController.perform(player, Move.DOUBLE_JUMP);
        if (TridentJump.holds(player)) {
            MoveCamera.lookDown();
        }
    }

    // Al terminar de correr por la pared se recupera el doble salto
    static void restore() {
        doubleJumpUsed = false;
        doubleJumpAt = Long.MIN_VALUE / 2;
    }

    // Al caerse de la pared escalando se pierde
    static void consume() {
        doubleJumpUsed = true;
    }

    // ---- Para Comfy's Combat (a través de MovementController)

    // ¿Hizo un doble salto hace poco y sigue en el aire? (vale mientras siga en ese vuelo: se olvida al tocar el suelo, no por tiempo)
    static boolean attackReady() {
        return doubleJumpUsed && doubleJumpAt > Long.MIN_VALUE / 4;
    }

    static void consumeAttack() {
        doubleJumpAt = Long.MIN_VALUE / 2;
    }

    static boolean isBackflipping() {
        return backflipping;
    }

    static void consumeBackflip() {
        backflipping = false;
    }

    // Al soltar la patada giratoria saltando hacia atrás: un mortal hacia atrás con un pequeño impulso hacia atrás (el ataque lo hace
    // Combat; aquí solo el salto y la animación)
    static void startBackflip(double back, double up) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !MovementController.canMove(player)) {
            return;
        }
        SlideMove.end(player);
        Vec3 motion = player.getDeltaMovement();
        Vec3 away = MovementController.forward(player).scale(-back);
        player.resetFallDistance();
        player.setDeltaMovement(motion.x * BACKFLIP_KEEP + away.x, Math.max(motion.y, up), motion.z * BACKFLIP_KEEP + away.z);
        MoveCamera.startSpin(MoveAnimations.lengthTicks(Move.WALL_BACKFLIP), false, -1);
        MovementController.perform(player, Move.WALL_BACKFLIP);
    }

    // El rebote de la pisada en diagonal y de los martillazos: el mismo mortal, pero mientras dura no se puede andar, saltar, hacer
    // dash ni esquivar. Devuelve cuántos ticks dura (0 si no se pudo hacer), para que Combat tampoco deje atacar hasta entonces
    static int startBounceFlip(double back, double up) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !MovementController.canMove(player)) {
            return 0;
        }
        startBackflip(back, up);
        int length = MoveAnimations.lengthTicks(Move.WALL_BACKFLIP);
        StunState.startBounceFlip(length);
        player.setSprinting(false);
        return length;
    }
}
