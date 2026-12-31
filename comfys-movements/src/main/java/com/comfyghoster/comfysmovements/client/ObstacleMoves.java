package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.DoorBash;
import com.comfyghoster.comfysmovements.Move;
import com.comfyghoster.comfysmovements.PlayerStates;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// LO QUE SE HACE CORRIENDO CONTRA UN OBSTÁCULO:
//  - ABRIR PUERTAS DE UN GOLPE (doorBash): corriendo hacia una puerta de madera cerrada, la abre con el hombro sin dejar de correr
//    (como en Fortnite). Se abre ya en tu pantalla (si esperara al servidor chocarías con ella y dejarías de correr); el servidor la
//    abre de verdad para todos (ServerMoves). Se mira un bloque por delante: corriendo, son unos 3 ticks antes de llegar. Con un
//    cristal (bloque o panel) en vez de puerta, lo rompe
//  - SALTO DE VALLA (fenceVault): corriendo hacia delante contra una valla, un muro o una puerta de valla (de hasta 1,25 bloques, con
//    sitio libre encima y detrás), la salta sola con un "speed vault" de parkour: una mano sobre el obstáculo y las piernas por encima
//    de lado (animación FENCE_VAULT). La trayectoria es un arco corto: la velocidad hacia delante se mantiene (al menos la de correr)
//    y sube lo justo (VAULT_LIFT). Se mira con la CAJA DE COLISIÓN del jugador: con Comfy's Behaviours las vallas miden 1 para los
//    jugadores y se saltan; sin él miden 1,5 y no se intenta (no cabría)
// (Antes estaba dentro de MovementController)
final class ObstacleMoves {
    // Abrir puertas de un golpe: hasta dónde se mira por delante (bloques) y tiempo mínimo entre golpes
    private static final double DOOR_BASH_REACH = 1.0;
    private static final int DOOR_BASH_COOLDOWN_TICKS = 12;
    // Tras el golpe (el impact frame, parado en seco) sale disparado: velocidad, cuánto frena cada tick y cuántos ticks dura
    private static final double DOOR_PUSH_SPEED = 0.6;
    private static final double DOOR_PUSH_DECAY = 0.82;
    private static final int DOOR_PUSH_TICKS = 5;
    // Salto de valla: tiempo mínimo entre dos, la subida (un salto normal son 0,42) y la velocidad mínima hacia delante
    private static final int VAULT_COOLDOWN_TICKS = 12;
    private static final double VAULT_LIFT = 0.46;
    private static final double VAULT_SPEED = 0.3;

    private static long lastVault = -100L;
    private static long lastDoorBash = Long.MIN_VALUE / 2;
    // Hacia dónde va el golpe en marcha (null = ninguno)
    private static Vec3 doorBashDirection;

    private ObstacleMoves() {
    }

    // Cuándo fue el último golpe a una puerta (para la sacudida de la cámara, MoveCamera)
    static long lastDoorBash() {
        return lastDoorBash;
    }

    static void tryFenceVault(LocalPlayer player) {
        long ticks = MovementController.now();
        if (!Config.FENCE_VAULT.get() || !player.isSprinting() || !player.onGround() || player.isCrouching() || player.isUsingItem()
                || player.input.forwardImpulse < 0.5f || ticks - lastVault < VAULT_COOLDOWN_TICKS || !MovementController.canMove(player)
                || PlayerStates.isSliding(player)) {
            return;
        }
        Vec3 motion = player.getDeltaMovement();
        Vec3 flat = new Vec3(motion.x, 0.0, motion.z);
        Vec3 direction = flat.lengthSqr() > 1.0E-4 ? flat.normalize() : MovementController.forward(player);
        AABB box = player.getBoundingBox();
        for (double d = 0.3; d <= 0.9; d += 0.15) {
            AABB ahead = box.move(direction.x * d, 0.0, direction.z * d);
            if (player.level().noCollision(player, ahead)) {
                continue;
            }
            // SOLO VALLAS, MUROS Y PUERTAS DE VALLA: con bloques normales del terreno (escalones, cuestas) se activaba sin querer al correr
            if (!fenceIn(player, ahead)) {
                return;
            }
            // Hay algo delante a la altura de los pies. Tiene que ser bajo (encima libre a 1,3 bloques: obstáculos de hasta ~1,25), sin
            // nada por encima del jugador en el camino, y con sitio para caer detrás (1,3 bloques más allá)
            boolean lowEnough = player.level().noCollision(player, ahead.move(0.0, 1.3, 0.0));
            boolean headroom = player.level().noCollision(player, box.move(0.0, 1.3, 0.0));
            AABB behind = box.move(direction.x * (d + 1.3), 0.0, direction.z * (d + 1.3));
            boolean landing = player.level().noCollision(player, behind) || player.level().noCollision(player, behind.move(0.0, 1.0, 0.0));
            if (lowEnough && headroom && landing) {
                double speed = Math.max(flat.length(), VAULT_SPEED);
                player.setDeltaMovement(direction.x * speed, VAULT_LIFT, direction.z * speed);
                lastVault = ticks;
                MovementController.perform(player, Move.FENCE_VAULT);
            }
            return;
        }
    }

    static void tryDoorBash(LocalPlayer player) {
        long ticks = MovementController.now();
        if (!Config.DOOR_BASH.get() || !player.isSprinting() || ticks - lastDoorBash < DOOR_BASH_COOLDOWN_TICKS
                || !MovementController.canMove(player) || ClimbController.isClimbing()) {
            return;
        }
        Vec3 forward = MovementController.forward(player);
        BlockPos door = DoorBash.findDoor(player.level(), player.position(), forward, DOOR_BASH_REACH);
        // Si no es una puerta, puede ser una ventana: cualquier cristal (bloque o panel) se rompe igual de un golpe
        // (en modo aventura no se pueden romper bloques: el servidor lo rechazaría y el cristal volvería a aparecer)
        BlockPos glass = door == null && player.mayBuild() ? DoorBash.findGlass(player.level(), player.position(), forward, DOOR_BASH_REACH) : null;
        if (door == null && glass == null) {
            return;
        }
        lastDoorBash = ticks;
        doorBashDirection = forward;
        if (door != null) {
            DoorBash.open(player, player.level(), door);
        } else {
            DoorBash.breakGlass(player, player.level(), glass);
        }
        MovementController.perform(player, Move.DOOR_BASH);
    }

    // El golpe a la puerta en tres partes: sigue corriendo hasta que el hombro llega a ella, se para en seco un instante
    // (el impact frame: la animación también se congela, MoveAnimator) y sale disparado hacia delante, frenando poco a poco
    static void updateDoorBash(LocalPlayer player) {
        if (doorBashDirection == null) {
            return;
        }
        long elapsed = MovementController.now() - lastDoorBash;
        Vec3 motion = player.getDeltaMovement();
        if (elapsed < MoveAnimator.DOOR_IMPACT_DELAY_TICKS) {
            return;
        }
        long afterImpact = elapsed - MoveAnimator.DOOR_IMPACT_DELAY_TICKS;
        if (afterImpact < MoveAnimator.DOOR_IMPACT_FREEZE_TICKS) {
            player.setDeltaMovement(0.0, motion.y, 0.0);
            return;
        }
        long pushing = afterImpact - MoveAnimator.DOOR_IMPACT_FREEZE_TICKS;
        if (pushing >= DOOR_PUSH_TICKS || (pushing > 0 && player.horizontalCollision) || !MovementController.canMove(player)) {
            doorBashDirection = null;
            return;
        }
        double speed = DOOR_PUSH_SPEED * Math.pow(DOOR_PUSH_DECAY, pushing);
        player.setDeltaMovement(doorBashDirection.x * speed, motion.y, doorBashDirection.z * speed);
    }

    // ¿Hay una valla, un muro o una puerta de valla en esa caja (a la altura de los pies)? (también lo usa el saltito del dash)
    static boolean fenceIn(LocalPlayer player, AABB area) {
        Level level = player.level();
        int y0 = Mth.floor(area.minY);
        int y1 = Mth.floor(area.minY + 0.9);
        for (BlockPos pos : BlockPos.betweenClosed(Mth.floor(area.minX), y0, Mth.floor(area.minZ), Mth.floor(area.maxX), y1,
                Mth.floor(area.maxZ))) {
            BlockState state = level.getBlockState(pos);
            if (state.is(BlockTags.FENCES) || state.is(BlockTags.WALLS) || state.is(BlockTags.FENCE_GATES)) {
                return true;
            }
        }
        return false;
    }
}
