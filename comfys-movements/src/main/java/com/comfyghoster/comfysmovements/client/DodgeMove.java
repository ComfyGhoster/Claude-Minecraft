package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;
import com.comfyghoster.comfysmovements.MovePayload;
import com.comfyghoster.comfysmovements.MovementsApi;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

// ESQUIVAR (E), según la dirección que se pulse: delante = voltereta en plancha, lado = rodar, atrás = deslizarse hacia atrás,
// nada = saltito atrás. En el aire, lo mismo (una vez por salto), salvo si va cayendo con el suelo ya encima: entonces
// E es la VOLTERETA DE ATERRIZAJE (breakfall), que además quita daño
// (Antes estaba dentro de MovementController)
final class DodgeMove {
    // Esquive: dura 10 ticks (medio segundo) frenándose un poco cada tick (unos 3,5 bloques con el impulso por defecto).
    // El saltito atrás (sin dirección) es más corto
    private static final int DODGE_TICKS = 10;
    private static final int BACKSTEP_TICKS = 6;
    private static final double BACKSTEP_SPEED_FACTOR = 0.85;
    private static final double BACKSTEP_HOP = 0.25;
    private static final double DODGE_DECAY = 0.87;
    // Esquive en el aire: velocidad vertical mínima al empezar (frena la caída un instante)
    private static final double AIR_DODGE_LIFT = 0.1;
    // La voltereta en plancha del esquive hacia delante dura más que las de aterrizaje (ver MoveAnimations)
    private static final int DODGE_ROLL_TICKS = 16;
    // Voltereta de aterrizaje: solo si ya ha caído lo bastante para hacerse daño y el suelo llegará en los próximos ticks
    private static final float BREAKFALL_MIN_FALL = 3.0f;
    private static final int BREAKFALL_WINDOW_TICKS = 5;
    private static final int BREAKFALL_GIVE_UP_TICKS = 20;

    // Esquive en curso (null = ninguno)
    private static Vec3 dodgeDirection;
    private static long dodgeStartedAt;
    private static int dodgeLength;
    private static double dodgeSpeed;
    // El último esquive (también un poco después de acabar): saltar entonces lo convierte en una bola (DodgeBall)
    private static final int BALL_MARGIN_TICKS = 4;
    private static Vec3 lastDirection;
    // Ya esquivó en el aire en este salto (se recupera al tocar el suelo)
    private static boolean airDodgeUsed;
    // Voltereta de aterrizaje pulsada, esperando a tocar el suelo
    private static boolean breakfallPending;
    private static long breakfallPressedAt;

    private DodgeMove() {
    }

    static void reset() {
        airDodgeUsed = false;
        dodgeDirection = null;
        lastDirection = null;
        breakfallPending = false;
    }

    static void onGround() {
        airDodgeUsed = false;
    }

    static boolean isDodging() {
        return dodgeDirection != null;
    }

    static void cancel() {
        dodgeDirection = null;
        lastDirection = null;
    }

    // Hacia dónde va el esquive en curso o recién terminado (null = ninguno)
    static Vec3 recentDirection() {
        return lastDirection != null && MovementController.now() - dodgeStartedAt <= dodgeLength + BALL_MARGIN_TICKS ? lastDirection : null;
    }

    // La velocidad que lleva ahora el esquive
    static double speedNow() {
        return dodgeSpeed * Math.pow(DODGE_DECAY, Math.min(dodgeLength, MovementController.now() - dodgeStartedAt));
    }

    static boolean isBreakfallPending() {
        return breakfallPending;
    }

    // Un esquive perfecto devuelve el esquive al instante (se puede encadenar sin fin si cada pulsación llega justo a tiempo)
    static void refresh() {
        MovementController.DODGE.start(MovementController.now(), 0);
        airDodgeUsed = false;
    }

    static void tryDodge(Minecraft mc, LocalPlayer player) {
        if (FlyMoves.tryDodge(player)) {
            return;
        }
        long ticks = MovementController.now();
        if (!MovementController.DODGE.isReady(ticks) || dodgeDirection != null || !MovementController.canMove(player)) {
            return;
        }
        boolean inAir = !player.onGround();
        if (inAir) {
            if (tryBreakfall(player) || !Config.AIR_DODGE.get() || airDodgeUsed) {
                return;
            }
            airDodgeUsed = true;
        }
        float forwardInput = player.input.forwardImpulse;
        float leftInput = player.input.leftImpulse;
        Vec3 forward = MovementController.forward(player);
        Vec3 left = MovementController.left(player);
        Vec3 input = forward.scale(forwardInput).add(left.scale(leftInput));
        boolean sideways = Math.abs(leftInput) > MovementController.INPUT_THRESHOLD && Math.abs(forwardInput) < MovementController.INPUT_THRESHOLD;

        Move move;
        Vec3 direction;
        if (sideways) {
            move = leftInput > 0 ? Move.DODGE_LEFT : Move.DODGE_RIGHT;
            direction = input.normalize();
        } else if (forwardInput < -MovementController.INPUT_THRESHOLD) {
            move = Move.DODGE_BACK;
            direction = input.normalize();
        } else if (forwardInput > MovementController.INPUT_THRESHOLD) {
            move = Move.DODGE_FORWARD;
            direction = input.normalize();
        } else {
            move = Move.BACKSTEP;
            direction = forward.scale(-1.0);
        }
        boolean backstep = move == Move.BACKSTEP;
        dodgeDirection = direction;
        lastDirection = direction;
        dodgeStartedAt = ticks;
        dodgeLength = backstep ? BACKSTEP_TICKS : DODGE_TICKS;
        dodgeSpeed = Config.DODGE_SPEED.get() * (backstep ? BACKSTEP_SPEED_FACTOR : 1.0) * WaterPush.factor(player, direction);

        // Baja el escudo (o deja de comer...) y corta lo que estuviera haciendo. El arco y la ballesta no: siguen tensándose
        if (player.isUsingItem() && mc.gameMode != null && !MovementsApi.isDrawing(player)) {
            mc.gameMode.releaseUsingItem(player);
        }
        DashMove.cancelHandspring();
        SlideMove.end(player);
        Vec3 motion = player.getDeltaMovement();
        double vertical;
        if (inAir) {
            // En el aire frena la caída un instante (una pequeña "flotada"); el saltito atrás sube algo más
            vertical = Math.max(motion.y, backstep ? AIR_DODGE_LIFT * 1.5 : AIR_DODGE_LIFT);
        } else {
            vertical = backstep ? BACKSTEP_HOP : motion.y;
        }
        player.setDeltaMovement(direction.x * dodgeSpeed, vertical, direction.z * dodgeSpeed);
        MovementController.DODGE.start(ticks, Config.dodgeCooldownTicks());
        if (move == Move.DODGE_FORWARD) {
            // La voltereta en plancha: la cámara da la vuelta con ella (en primera persona)
            MoveCamera.startSpin(DODGE_ROLL_TICKS, false, 1);
        } else if (move == Move.DODGE_LEFT || move == Move.DODGE_RIGHT) {
            // La misma voltereta hacia un lado: la cámara gira de lado, hacia ese lado (la cabeza va hacia allí)
            MoveCamera.startSpin(DODGE_ROLL_TICKS, true, move == Move.DODGE_LEFT ? -1 : 1);
        }
        MovementController.perform(player, move);
    }

    // Mientras dura el esquive, mantiene la velocidad (el rozamiento del suelo lo pararía en un par de ticks), frenándola un
    // poco cada tick. Se corta si choca con una pared
    static void updateDodge(LocalPlayer player) {
        if (dodgeDirection == null) {
            return;
        }
        long elapsed = MovementController.now() - dodgeStartedAt;
        if (elapsed >= dodgeLength || player.horizontalCollision || !MovementController.canMove(player)) {
            dodgeDirection = null;
            return;
        }
        double speed = dodgeSpeed * Math.pow(DODGE_DECAY, elapsed);
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(dodgeDirection.x * speed, motion.y, dodgeDirection.z * speed);
    }

    // Voltereta de aterrizaje: E cayendo, cuando el suelo está a punto de llegar. El daño lo reduce el servidor al aterrizar;
    // aquí se gasta el cooldown y se espera a tocar el suelo para animarla. Si aún está muy alto, no pasa nada (ni gasta
    // cooldown) y devuelve false: entonces E hace el esquive aéreo
    private static boolean tryBreakfall(LocalPlayer player) {
        if (!Config.BREAKFALL.get() || breakfallPending) {
            return breakfallPending;
        }
        Vec3 motion = player.getDeltaMovement();
        if (motion.y >= -0.1 || player.fallDistance < BREAKFALL_MIN_FALL) {
            return false;
        }
        // Lo que va a caer en los próximos ticks (más un bloque de margen)
        double reach = -motion.y * BREAKFALL_WINDOW_TICKS + 1.0;
        Vec3 start = player.position();
        HitResult hit = player.level().clip(new ClipContext(start, start.add(0.0, -reach, 0.0), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        if (hit.getType() == HitResult.Type.MISS) {
            return false;
        }
        long ticks = MovementController.now();
        breakfallPending = true;
        breakfallPressedAt = ticks;
        MovementController.DODGE.start(ticks, Config.dodgeCooldownTicks());
        PacketDistributor.sendToServer(new MovePayload(Move.BREAKFALL.ordinal()));
        return true;
    }

    static void updateBreakfall(LocalPlayer player) {
        if (!breakfallPending) {
            return;
        }
        if (player.onGround()) {
            breakfallPending = false;
            MoveAnimator.play(player, Move.BREAKFALL);
            // La misma vuelta de cámara que la voltereta de la zambullida (el sonido lo pone el servidor al reducir el daño)
            MoveCamera.startSpin(DashMove.DIVE_ROLL_TICKS, false, 1);
        } else if (MovementController.now() - breakfallPressedAt > BREAKFALL_GIVE_UP_TICKS || player.isInWater()
                || !MovementController.canMove(player)) {
            // Cayó al agua, se agarró a una escalera... ya no hay aterrizaje que amortiguar
            breakfallPending = false;
        }
    }
}
