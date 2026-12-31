package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

// DESLIZARSE PARED ABAJO (lo llama MovementController cada tick). Desde noviembre de 2026:
// - CLIC DERECHO en el aire junto a una pared (de frente o a un lado) = empieza a deslizarse, con una mano apoyada arriba en la pared.
//   Sigue mientras se mantiene el clic (o la tecla propia "Deslizarse por la pared", si tiene una). Baja despacio, sin daño de caída
// - mientras se desliza: CLIC IZQUIERDO = engancharse (ClimbController.grabFromSlide); ESPACIO = salto de pared hacia donde mira
// - termina al soltar el clic, al acabarse la pared o al tocar el suelo
final class WallSlideController {
    // Altura (sobre los pies) a la que se busca la pared: la de las manos
    private static final double HANDS_HEIGHT = 1.2;
    // De frente: hay que mirar más o menos hacia la pared (1 = de frente). Si no, vale una pared a un lado
    private static final double FACING = 0.3;
    // Empujón suave hacia la pared y cuánto se frena lo que llevaba de lado al pegarse
    private static final double STICK = 0.03;
    private static final double SIDE_DAMPING = 0.5;
    // Subiendo más deprisa que esto (de un salto) aún no se pega
    private static final double MAX_RISE_TO_START = 0.25;
    // Hasta dónde (desde el centro del jugador) cuenta una pared como "junto a ella": generoso, no hace falta estar tocándola
    private static final double REACH = 0.95;

    private static boolean sliding;
    private static Direction wallNormal;

    private WallSlideController() {
    }

    static boolean isSliding() {
        return sliding;
    }

    static Direction wall() {
        return wallNormal;
    }

    static void reset() {
        sliding = false;
    }

    // ¿Mantiene pulsado lo que hace deslizarse? (el clic derecho, o la tecla propia si tiene una)
    private static boolean held(Minecraft mc) {
        return MovementController.isDown(MovementController.WALL_SLIDE_KEY, mc.options.keyUse);
    }

    private static boolean free(LocalPlayer player) {
        return !player.onGround() && MovementController.canMove(player) && !ClimbController.isClimbing() && !WallRunController.isRunning();
    }

    // La pared junto a la que puede deslizarse: delante (mirándola) o a un lado
    private static Direction findWall(LocalPlayer player) {
        Vec3 forward = MovementController.forward(player);
        Direction wall = WallRunController.wallAtDistance(player.level(), player, forward, HANDS_HEIGHT, REACH);
        if (wall != null && WallRunController.facing(forward, wall) >= FACING) {
            return wall;
        }
        for (int side : new int[] { 1, -1 }) {
            wall = WallRunController.wallAtDistance(player.level(), player, MovementController.left(player).scale(side), HANDS_HEIGHT, REACH);
            if (wall != null) {
                return wall;
            }
        }
        return null;
    }

    // Al pulsar el clic derecho: empieza a deslizarse si hay pared. Devuelve true si empezó (el clic no hace nada más)
    static boolean tryStart(LocalPlayer player) {
        if (!Config.WALL_SLIDE.get() || sliding || !free(player) || player.getDeltaMovement().y > MAX_RISE_TO_START) {
            return false;
        }
        Direction wall = findWall(player);
        if (wall == null) {
            return false;
        }
        begin(player, wall);
        return true;
    }

    private static void begin(LocalPlayer player, Direction wall) {
        sliding = true;
        wallNormal = wall;
        player.resetFallDistance();
        MovementController.perform(player, Move.WALL_SLIDE);
    }

    static void tick(Minecraft mc, LocalPlayer player) {
        if (!sliding) {
            // Manteniendo la tecla propia (si tiene una) también empieza solo al llegar a una pared
            if (!MovementController.WALL_SLIDE_KEY.isUnbound() && held(mc) && mc.screen == null) {
                tryStart(player);
            }
            return;
        }
        boolean wants = held(mc) && mc.screen == null;
        Vec3 into = Vec3.atLowerCornerOf(wallNormal.getOpposite().getNormal());
        if (!wants || !free(player) || WallRunController.wallAtDistance(player.level(), player, into, HANDS_HEIGHT, REACH) != wallNormal) {
            stop(player);
            return;
        }
        Vec3 motion = player.getDeltaMovement();
        double vertical = Math.max(motion.y, -Config.WALL_SLIDE_SPEED.get());
        player.setDeltaMovement(motion.x * SIDE_DAMPING + into.x * STICK, vertical, motion.z * SIDE_DAMPING + into.z * STICK);
        player.resetFallDistance();
    }

    // ESPACIO deslizándose: salto de pared hacia donde mira (se separa de la pared aunque mire a lo largo). True si era para esto
    static boolean onJumpPressed(LocalPlayer player) {
        if (!sliding) {
            return false;
        }
        Direction wall = wallNormal;
        stop(player);
        WallRunController.jumpAway(player, wall);
        return true;
    }

    static void stop(LocalPlayer player) {
        if (!sliding) {
            return;
        }
        sliding = false;
        MovementController.perform(player, Move.WALL_SLIDE_END);
    }

    // Termina sin mandar WALL_SLIDE_END (otro movimiento, el enganche o un salto, ya pone su pose)
    static void stopSilently() {
        sliding = false;
    }
}
