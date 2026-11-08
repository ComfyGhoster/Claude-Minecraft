package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

// Deslizarse pared abajo con las manos (lo llama MovementController cada tick): en el aire, cayendo y mirando a una pared,
// mantener la tecla de agacharse. Baja despacio pegado a ella, sin hacerse daño de caída. Termina al soltar la tecla, al
// acabarse la pared o al tocar el suelo. Agacharse también suelta la escalada: soltarse y seguir con la tecla pulsada
// pasa directamente a deslizarse
final class WallSlideController {
    // Altura (sobre los pies) a la que se busca la pared: la de las manos
    private static final double HANDS_HEIGHT = 1.2;
    // Hay que mirar más o menos hacia la pared (1 = de frente)
    private static final double FACING = 0.5;
    // Empujón suave hacia la pared y cuánto se frena lo que llevaba de lado al pegarse
    private static final double STICK = 0.03;
    private static final double SIDE_DAMPING = 0.5;

    private static boolean sliding;
    private static Direction wallNormal;

    private WallSlideController() {
    }

    static boolean isSliding() {
        return sliding;
    }

    static void reset() {
        sliding = false;
    }

    static void tick(Minecraft mc, LocalPlayer player) {
        boolean wants = Config.WALL_SLIDE.get() && mc.screen == null
                && MovementController.isDown(MovementController.WALL_SLIDE_KEY, mc.options.keyShift);
        boolean free = !player.onGround() && MovementController.canMove(player) && !ClimbController.isClimbing()
                && !WallRunController.isRunning();
        if (!sliding) {
            // Empieza al ir cayendo (no mientras sube de un salto)
            if (wants && free && player.getDeltaMovement().y < 0.0) {
                Vec3 forward = MovementController.forward(player);
                Direction wall = WallRunController.wallAt(player.level(), player, forward, HANDS_HEIGHT);
                if (wall != null && WallRunController.facing(forward, wall) >= FACING) {
                    sliding = true;
                    wallNormal = wall;
                    player.resetFallDistance();
                    MovementController.perform(player, Move.WALL_SLIDE);
                }
            }
            return;
        }
        Vec3 into = Vec3.atLowerCornerOf(wallNormal.getOpposite().getNormal());
        if (!wants || !free || WallRunController.wallAt(player.level(), player, into, HANDS_HEIGHT) != wallNormal) {
            stop(player);
            return;
        }
        Vec3 motion = player.getDeltaMovement();
        double vertical = Math.max(motion.y, -Config.WALL_SLIDE_SPEED.get());
        player.setDeltaMovement(motion.x * SIDE_DAMPING + into.x * STICK, vertical, motion.z * SIDE_DAMPING + into.z * STICK);
        player.resetFallDistance();
    }

    static void stop(LocalPlayer player) {
        if (!sliding) {
            return;
        }
        sliding = false;
        MovementController.perform(player, Move.WALL_SLIDE_END);
    }
}
