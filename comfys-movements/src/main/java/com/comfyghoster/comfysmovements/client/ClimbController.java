package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;

// ENGANCHARSE A LA PARED (lo llama MovementController cada tick). Desde noviembre de 2026 funciona así:
// - CLIC DERECHO en el aire junto a una pared = deslizarse por ella (WallSlideController), con una mano arriba apoyada
// - mientras se desliza, CLIC IZQUIERDO = engancharse (aquí). Ya NO se agarra con clic derecho
// - enganchado: A/D para moverse a lo largo de la pared (S para bajar). Se aguanta sin límite (la barra de agarre se quitó en
//   diciembre de 2026: la escalada se rehará más adelante)
// - ESPACIO enganchado = salto libre en cualquier dirección (arriba, a los lados, en diagonal, o hacia fuera mirando a otro lado),
//   con su animación (CLING_JUMP). Si el salto va a lo largo de la pared, al llegar
//   arriba del impulso se vuelve a enganchar solo
// - colgado de una orilla (o con la cima al alcance), Espacio hacia arriba sube a ella. La subida rápida de cara a un muro sigue igual
// - soltarse: la tecla de agacharse
@EventBusSubscriber(modid = ComfysMovements.MODID, value = Dist.CLIENT)
public final class ClimbController {
    // Alturas (sobre los pies) a las que se busca la pared: las manos/pecho y los pies
    private static final double HANDS_HEIGHT = 1.0;
    private static final double FEET_HEIGHT = 0.2;
    // Cuánto más arriba de esa altura aún llegan las manos (colgado de una losa, la losa queda por encima)
    private static final double HANDS_REACH_UP = 0.6;
    // Empujón suave hacia la pared para seguir pegado
    private static final double STICK = 0.05;
    // Distancias de la comprobación de pared al moverse de lado: hacia el lado y hacia la pared
    private static final double SIDE_PROBE = 0.45;
    private static final double WALL_PROBE = 0.65;
    // Orillas: dónde se buscan (altura sobre los pies) y cuánto queda colgando por debajo de la orilla
    private static final double LEDGE_MIN_HEIGHT = 1.2;
    private static final double LEDGE_MAX_HEIGHT = 2.6;
    private static final double LEDGE_HANG_DEPTH = 2.0;
    // Colgado, hasta esta distancia de la cima (de los pies a la orilla) Espacio sube directamente
    private static final double LEDGE_REACH = 2.8;
    // Subida rápida (Espacio de cara a un muro, sin estar agarrado): alturas de la orilla sobre los pies
    private static final double QUICK_MANTLE_MIN = 1.3;
    private static final double QUICK_MANTLE_MAX = 2.6;
    private static final double GRAB_FACING = 0.5;
    // No mirar más abajo de esto (grados) para colgarse de una orilla, y cuánto vale un clic derecho pulsado ANTES de llegar al borde
    // (ticks: 4 = 200 ms)
    private static final float MAX_LOOK_DOWN_FOR_LEDGE = 45.0f;
    private static final long LEDGE_BUFFER_TICKS = 4;
    // Subirse a la orilla: velocidad de subida, empujón final hacia dentro y tiempo máximo (ticks)
    private static final double MANTLE_SPEED = 0.3;
    private static final double MANTLE_FORWARD = 0.3;
    private static final int MANTLE_MAX_TICKS = 15;
    private static final float INPUT_THRESHOLD = 0.1f;
    // SALTO LIBRE desde la pared: velocidad a lo largo de la pared (A/D) y hacia fuera (S o mirando a otro lado). La subida es
    // Config.CLIMB_JUMP_POWER. Mirando hacia fuera de la pared (producto escalar de la vista con la cara > este valor, unos 66° a un
    // lado) el salto despega hacia donde mira, como el salto de pared
    private static final double CLING_JUMP_SIDE = 0.38;
    private static final double CLING_JUMP_OUT = 0.42;
    private static final double CLING_LOOK_AWAY = -0.4;
    // Tras un salto libre, ticks mínimos antes de volver a engancharse solo (para que dé tiempo a despegarse un poco)
    private static final int CLING_REGRAB_MIN_TICKS = 3;

    private enum Mode { NONE, HANG, JUMP, MANTLE }

    private static Mode mode = Mode.NONE;
    // Cara de la pared que mira al jugador
    private static Direction wallNormal;
    // -1 = derecha, 0 = quieto, 1 = izquierda (para cambiar la animación solo cuando cambia)
    private static int shimmy;
    private static boolean wasDropDown;
    // Subiéndose a una orilla: hasta qué altura y desde cuándo
    private static double mantleTop;
    private static long mantleStartedAt;
    // Saltando desde la pared: velocidad a lo largo de ella que conserva y desde cuándo
    private static Vec3 jumpLateral = Vec3.ZERO;
    private static long jumpStartedAt;
    // Cuándo se pulsó por última vez el clic derecho en el aire (búfer de la orilla)
    private static long usePressedAt = Long.MIN_VALUE / 2;

    private ClimbController() {
    }

    public static boolean isClimbing() {
        return mode != Mode.NONE;
    }

    static void reset() {
        mode = Mode.NONE;
    }

    // Los clics:
    // - enganchado: ni el derecho ni el izquierdo hacen nada más (no come, no pone bloques, no golpea)
    // - CLIC DERECHO en el aire: 1) delante de una ORILLA al alcance de las manos → colgarse de ella; 2) junto a una pared →
    //   deslizarse. Si no hay nada aún, el clic queda "apuntado" LEDGE_BUFFER_TICKS por si llega al borde justo después
    // - CLIC IZQUIERDO deslizándose: engancharse
    @SubscribeEvent
    static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        if (isClimbing() && (event.isUseItem() || event.isAttack())) {
            cancel(event);
            return;
        }
        if (event.isUseItem() && !player.onGround()) {
            usePressedAt = MovementController.now();
            if (tryLedgeGrab(player) || WallSlideController.isSliding() || WallSlideController.tryStart(player)) {
                cancel(event);
            }
            return;
        }
        if (event.isAttack() && WallSlideController.isSliding()) {
            cancel(event);
            grabFromSlide(player, WallSlideController.wall());
        }
    }

    private static void cancel(InputEvent.InteractionKeyMappingTriggered event) {
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    // COLGARSE DE LA ORILLA con clic derecho: en el aire, mirando a un borde que queda al alcance de las manos (entre 1,2 y 2,6 bloques
    // sobre los pies) con hueco encima, y sin mirar muy abajo. Vale pulsando justo al llegar, manteniéndolo pulsado, o hasta
    // LEDGE_BUFFER_TICKS (200 ms) ANTES de llegar
    static boolean tryLedgeGrab(LocalPlayer player) {
        if (!Config.CLIMB.get() || isClimbing() || player.onGround() || !MovementController.canMove(player)
                || player.getXRot() > MAX_LOOK_DOWN_FOR_LEDGE) {
            return false;
        }
        Vec3 forward = MovementController.forward(player);
        BlockPos ledge = findLedge(player, forward);
        if (ledge == null) {
            return false;
        }
        Direction face = faceToward(ledge, player.position());
        if (WallRunController.facing(forward, face) < GRAB_FACING) {
            return false;
        }
        double hangY = topOf(player.level(), ledge) - LEDGE_HANG_DEPTH;
        if (player.level().noCollision(player, player.getBoundingBox().move(0.0, hangY - player.getY(), 0.0))) {
            player.setPos(player.getX(), hangY, player.getZ());
        }
        usePressedAt = Long.MIN_VALUE / 2;
        grab(player, face);
        return true;
    }

    // CLIC IZQUIERDO mientras se desliza por la pared (lo llama WallSlideController): engancharse. Si hay una orilla al alcance de
    // las manos, se cuelga de ella; si no, se queda enganchado a la pared donde está
    static boolean grabFromSlide(LocalPlayer player, Direction wall) {
        if (!Config.CLIMB.get() || isClimbing() || player.onGround() || !MovementController.canMove(player)) {
            return false;
        }
        Vec3 into = Vec3.atLowerCornerOf(wall.getOpposite().getNormal());
        BlockPos ledge = findLedge(player, into);
        if (ledge != null && faceToward(ledge, player.position()) == wall) {
            double hangY = topOf(player.level(), ledge) - LEDGE_HANG_DEPTH;
            if (player.level().noCollision(player, player.getBoundingBox().move(0.0, hangY - player.getY(), 0.0))) {
                player.setPos(player.getX(), hangY, player.getZ());
            }
        }
        wallNormal = wall;
        if (handsBlock(player, into) == null) {
            return false;
        }
        grab(player, wall);
        return true;
    }

    // Busca, hacia la pared y a la altura de las manos, un bloque al que agarrarse con hueco libre encima (una orilla). El más bajo
    private static BlockPos findLedge(LocalPlayer player, Vec3 into) {
        Level level = player.level();
        for (double height = LEDGE_MIN_HEIGHT; height <= LEDGE_MAX_HEIGHT; height += 0.25) {
            BlockPos pos = BlockPos.containing(player.getX() + into.x * WALL_PROBE, player.getY() + height, player.getZ() + into.z * WALL_PROBE);
            if (isGripBlock(level, pos) && isOpen(level, pos.above())) {
                return pos;
            }
        }
        return null;
    }

    // Bloques a los que agarrarse: los de pared (completos y sólidos) y además losas y escaleras
    private static boolean isGripBlock(Level level, BlockPos pos) {
        if (WallRunController.isWallBlock(level, pos)) {
            return true;
        }
        BlockState state = level.getBlockState(pos);
        return (state.getBlock() instanceof SlabBlock || state.getBlock() instanceof StairBlock)
                && !state.getCollisionShape(level, pos).isEmpty();
    }

    private static double topOf(Level level, BlockPos pos) {
        VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
        return pos.getY() + (shape.isEmpty() ? 1.0 : shape.max(Direction.Axis.Y));
    }

    // El bloque al que se agarran las manos (a la altura de las manos o un poco más arriba). null si no hay ninguno
    private static BlockPos handsBlock(LocalPlayer player, Vec3 into) {
        for (double height : new double[] { HANDS_HEIGHT, HANDS_HEIGHT + HANDS_REACH_UP }) {
            BlockPos pos = blockAt(player, into, height);
            if (isGripBlock(player.level(), pos)) {
                return pos;
            }
        }
        return null;
    }

    private static Direction faceToward(BlockPos pos, Vec3 point) {
        double dx = point.x - (pos.getX() + 0.5);
        double dz = point.z - (pos.getZ() + 0.5);
        if (Math.abs(dx) > Math.abs(dz)) {
            return dx > 0 ? Direction.EAST : Direction.WEST;
        }
        return dz > 0 ? Direction.SOUTH : Direction.NORTH;
    }

    private static boolean isOpen(Level level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private static void grab(LocalPlayer player, Direction wall) {
        WallRunController.stop(player);
        WallSlideController.stopSilently();
        wallNormal = wall;
        mode = Mode.HANG;
        shimmy = 0;
        float yaw = wall.getOpposite().toYRot();
        if (Config.CAMERA_EFFECTS.get()) {
            player.setYRot(yaw);
            player.yRotO = yaw;
            player.setYHeadRot(yaw);
        }
        player.yBodyRot = yaw;
        player.yBodyRotO = yaw;
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        MovementController.perform(player, hangMove(player, Vec3.atLowerCornerOf(wall.getOpposite().getNormal()), 0));
    }

    // La animación de estar agarrado: colgado de una ORILLA (hay borde al alcance de las manos) = brazos estirados arriba en V sobre el
    // borde (LEDGE_*); enganchado a una pared lisa = la de siempre (CLIMB_*). dir: 1 izquierda, -1 derecha, 0 quieto
    private static boolean ledgeAnim;

    private static Move hangMove(LocalPlayer player, Vec3 into, int dir) {
        ledgeAnim = findLedge(player, into) != null;
        if (ledgeAnim) {
            return dir > 0 ? Move.LEDGE_SHIMMY_LEFT : dir < 0 ? Move.LEDGE_SHIMMY_RIGHT : Move.LEDGE_HANG;
        }
        return dir > 0 ? Move.CLIMB_SHIMMY_LEFT : dir < 0 ? Move.CLIMB_SHIMMY_RIGHT : Move.CLIMB_HANG;
    }

    // Cada tick
    static void tick(Minecraft mc, LocalPlayer player, long now) {
        boolean dropDown = MovementController.isDown(MovementController.CLIMB_DROP_KEY, mc.options.keyShift);
        boolean dropPressed = dropDown && !wasDropDown && mc.screen == null;
        wasDropDown = dropDown;
        if (mode == Mode.NONE) {
            // Orilla con el clic derecho pulsado un poco antes (búfer) o mantenido
            boolean useHeld = mc.options.keyUse.isDown() && mc.screen == null;
            if (!player.onGround() && (useHeld || now - usePressedAt <= LEDGE_BUFFER_TICKS) && tryLedgeGrab(player)) {
                return;
            }
            // LLEGAR CORRIENDO a un borde alto (su cima entre QUICK_MANTLE_MIN y QUICK_MANTLE_MAX = 1,3 y 2,6 bloques sobre los pies,
            // es decir, hasta unos 1,7 por encima de la cintura): sube directamente, sin pulsar nada. Lo más bajo (≤ 1,25) es el
            // salto de valla de MovementController
            if (player.isSprinting() && player.input.forwardImpulse > INPUT_THRESHOLD && player.horizontalCollision && mc.screen == null) {
                tryQuickMantle(player);
            }
            return;
        }
        Vec3 into = intoWall();
        if (mode == Mode.MANTLE) {
            updateMantle(player, into, now);
            return;
        }
        if (player.onGround() || !MovementController.canMove(player)) {
            release(player);
            return;
        }
        if (dropPressed) {
            release(player);
            return;
        }
        if (mode == Mode.JUMP) {
            updateJump(player, into, now);
            return;
        }
        BlockPos hands = handsBlock(player, into);
        if (hands == null || faceToward(hands, player.position()) != wallNormal) {
            // Las manos ya no tienen pared: si los pies aún la tienen, es el borde de arriba y se sube; si no, se cae
            BlockPos feet = blockAt(player, into, FEET_HEIGHT);
            if (!isGripBlock(player.level(), feet) || !startMantle(player, feet, now)) {
                release(player);
            }
            return;
        }

        // Moverse enganchado: A/D a lo largo de la pared, S hacia abajo
        Vec3 lateral = Vec3.ZERO;
        double vertical = 0.0;
        int newShimmy = 0;
        float side = player.input.leftImpulse;
        if (Math.abs(side) > INPUT_THRESHOLD) {
            Vec3 direction = new Vec3(into.z, 0.0, -into.x).scale(Math.signum(side));
            if (hasWallBeside(player, into, direction)) {
                lateral = direction.scale(Config.CLIMB_SHIMMY_SPEED.get());
                newShimmy = side > 0 ? 1 : -1;
            }
        }
        if (player.input.forwardImpulse < -INPUT_THRESHOLD) {
            vertical = -Config.CLIMB_SHIMMY_SPEED.get();
        }
        // (también al pasar de pared lisa a orilla o al revés mientras se mueve de lado)
        if (newShimmy != shimmy || (findLedge(player, into) != null) != ledgeAnim) {
            shimmy = newShimmy;
            MovementController.perform(player, hangMove(player, into, shimmy));
        }
        player.setDeltaMovement(lateral.x + into.x * STICK, vertical, lateral.z + into.z * STICK);
        player.resetFallDistance();
    }

    // ESPACIO enganchado: salto libre. Devuelve true si el salto era para esto (así no cuenta como doble salto)
    static boolean onJumpPressed(LocalPlayer player) {
        if (mode == Mode.NONE) {
            return false;
        }
        if (mode == Mode.JUMP || mode == Mode.MANTLE) {
            return true;
        }
        long now = MovementController.now();
        Vec3 into = intoWall();
        Vec3 normal = into.scale(-1.0);
        float side = player.input.leftImpulse;
        float forward = player.input.forwardImpulse;
        // Hacia arriba (W o sin teclas) colgado de una orilla: sube a ella directamente
        if (forward >= -INPUT_THRESHOLD && Math.abs(side) <= INPUT_THRESHOLD && isAtLedge(player)) {
            startMantle(player, handsBlock(player, into), now);
            return true;
        }
        Vec3 look = MovementController.forward(player);
        boolean lookAway = look.dot(normal) > CLING_LOOK_AWAY;
        boolean back = forward < -INPUT_THRESHOLD;
        if (lookAway || back) {
            // HACIA FUERA: despega de la pared (hacia donde mira, o hacia atrás con S) y queda libre; puede saltar a otra pared
            mode = Mode.NONE;
            shimmy = 0;
            MovementController.perform(player, Move.CLIMB_END);
            if (lookAway) {
                WallRunController.jumpAway(player, wallNormal);
            } else {
                Vec3 lat = new Vec3(into.z, 0.0, -into.x).scale(Math.signum(side) * (Math.abs(side) > INPUT_THRESHOLD ? CLING_JUMP_SIDE : 0.0));
                player.setDeltaMovement(normal.x * CLING_JUMP_OUT + lat.x, Config.CLIMB_JUMP_POWER.get() * 0.9, normal.z * CLING_JUMP_OUT + lat.z);
                MovementController.restoreDoubleJump();
                MovementController.perform(player, Move.CLING_JUMP);
            }
            player.resetFallDistance();
            return true;
        }
        // A LO LARGO DE LA PARED: arriba, a un lado o en diagonal; al llegar arriba del impulso se vuelve a enganchar
        double up = Config.CLIMB_JUMP_POWER.get();
        Vec3 lateral = Vec3.ZERO;
        if (Math.abs(side) > INPUT_THRESHOLD) {
            lateral = new Vec3(into.z, 0.0, -into.x).scale(Math.signum(side) * CLING_JUMP_SIDE);
            // Solo de lado (sin W): sube menos, va más de lado
            if (forward <= INPUT_THRESHOLD) {
                up *= 0.7;
            }
        }
        mode = Mode.JUMP;
        shimmy = 0;
        jumpLateral = lateral;
        jumpStartedAt = now;
        player.setDeltaMovement(lateral.x + into.x * STICK, up, lateral.z + into.z * STICK);
        player.resetFallDistance();
        MovementController.perform(player, Move.CLING_JUMP);
        return true;
    }

    // Saltando a lo largo de la pared: conserva la velocidad lateral; al llegar arriba del impulso (o chocar) se vuelve a enganchar
    // si hay pared, y si no la hay se suelta
    private static void updateJump(LocalPlayer player, Vec3 into, long now) {
        Vec3 motion = player.getDeltaMovement();
        boolean wallThere = handsBlock(player, into) != null;
        if (now - jumpStartedAt >= CLING_REGRAB_MIN_TICKS && (motion.y <= 0.0 || player.verticalCollision)) {
            if (wallThere) {
                mode = Mode.HANG;
                player.setDeltaMovement(into.x * STICK, 0.0, into.z * STICK);
                MovementController.perform(player, hangMove(player, into, 0));
            } else {
                // Arriba del todo: si los pies aún tienen pared, se sube; si no, queda libre
                BlockPos feet = blockAt(player, into, FEET_HEIGHT);
                if (!isGripBlock(player.level(), feet) || !startMantle(player, feet, now)) {
                    freeFromWall(player);
                }
            }
            return;
        }
        player.setDeltaMovement(jumpLateral.x + into.x * STICK, motion.y, jumpLateral.z + into.z * STICK);
        player.resetFallDistance();
    }

    // Termina el enganche sin "caerse" (tras un salto que se queda sin pared): conserva el doble salto
    private static void freeFromWall(LocalPlayer player) {
        mode = Mode.NONE;
        shimmy = 0;
        MovementController.perform(player, Move.CLIMB_END);
    }

    // Subida rápida, como en Fortnite: Espacio de cara a un muro (en el suelo o saltando) cuya orilla está al alcance
    static boolean tryQuickMantle(LocalPlayer player) {
        if (!Config.CLIMB.get() || isClimbing() || !MovementController.canMove(player) || player.isShiftKeyDown()) {
            return false;
        }
        Vec3 forward = MovementController.forward(player);
        Level level = player.level();
        for (double height = 0.1; height <= QUICK_MANTLE_MAX; height += 0.25) {
            BlockPos pos = BlockPos.containing(player.getX() + forward.x * WALL_PROBE, player.getY() + height,
                    player.getZ() + forward.z * WALL_PROBE);
            if (!isGripBlock(level, pos)) {
                continue;
            }
            if (!isOpen(level, pos.above())) {
                continue;
            }
            double rise = topOf(level, pos) - player.getY();
            Direction face = faceToward(pos, player.position());
            if (rise < QUICK_MANTLE_MIN || rise > QUICK_MANTLE_MAX || WallRunController.facing(forward, face) < GRAB_FACING) {
                return false;
            }
            Direction previous = wallNormal;
            wallNormal = face;
            if (!startMantle(player, pos, MovementController.now())) {
                wallNormal = previous;
                return false;
            }
            WallRunController.stop(player);
            WallSlideController.stopSilently();
            float yaw = face.getOpposite().toYRot();
            player.yBodyRot = yaw;
            player.yBodyRotO = yaw;
            player.resetFallDistance();
            return true;
        }
        return false;
    }

    private static boolean isAtLedge(LocalPlayer player) {
        BlockPos hands = handsBlock(player, intoWall());
        if (hands == null) {
            return false;
        }
        double top = ledgeTop(player.level(), hands);
        return !Double.isNaN(top) && top - player.getY() <= LEDGE_REACH;
    }

    private static double ledgeTop(Level level, BlockPos pos) {
        BlockPos current = pos;
        for (int i = 0; i < 4; i++) {
            if (isOpen(level, current.above())) {
                return topOf(level, current);
            }
            current = current.above();
        }
        return Double.NaN;
    }

    private static boolean startMantle(LocalPlayer player, BlockPos from, long now) {
        if (from == null) {
            return false;
        }
        double top = ledgeTop(player.level(), from);
        if (Double.isNaN(top)) {
            return false;
        }
        Vec3 into = intoWall();
        if (!player.level().noCollision(player, player.getBoundingBox().move(into.x * 0.6, top - player.getY() + 0.01, into.z * 0.6))) {
            return false;
        }
        mode = Mode.MANTLE;
        mantleTop = top;
        mantleStartedAt = now;
        shimmy = 0;
        MovementController.perform(player, Move.LEDGE_MANTLE);
        return true;
    }

    private static void updateMantle(LocalPlayer player, Vec3 into, long now) {
        if (player.getY() >= mantleTop + 0.05 || (player.onGround() && player.getY() >= mantleTop - 0.01)) {
            player.setDeltaMovement(into.x * MANTLE_FORWARD, 0.0, into.z * MANTLE_FORWARD);
            mode = Mode.NONE;
            MovementController.restoreDoubleJump();
            MovementController.perform(player, Move.CLIMB_END);
            return;
        }
        if (now - mantleStartedAt > MANTLE_MAX_TICKS || (player.verticalCollision && !player.onGround())) {
            release(player);
            return;
        }
        player.setDeltaMovement(into.x * STICK, MANTLE_SPEED, into.z * STICK);
        player.resetFallDistance();
    }

    private static BlockPos blockAt(LocalPlayer player, Vec3 into, double height) {
        return BlockPos.containing(player.getX() + into.x * WALL_PROBE, player.getY() + height, player.getZ() + into.z * WALL_PROBE);
    }

    // Se suelta o se cae. Sin doble salto para salvarse: caer de la pared tiene que tener consecuencias
    static void release(LocalPlayer player) {
        if (mode == Mode.NONE) {
            return;
        }
        mode = Mode.NONE;
        shimmy = 0;
        MovementController.consumeDoubleJump();
        MovementController.perform(player, Move.CLIMB_END);
    }

    private static Vec3 intoWall() {
        return Vec3.atLowerCornerOf(wallNormal.getOpposite().getNormal());
    }

    // ¿Hay pared un poco hacia ese lado? (para no salirse de ella al moverse)
    private static boolean hasWallBeside(LocalPlayer player, Vec3 into, Vec3 side) {
        for (double height : new double[] { HANDS_HEIGHT, HANDS_HEIGHT + HANDS_REACH_UP }) {
            BlockPos pos = BlockPos.containing(player.getX() + side.x * SIDE_PROBE + into.x * WALL_PROBE, player.getY() + height,
                    player.getZ() + side.z * SIDE_PROBE + into.z * WALL_PROBE);
            if (isGripBlock(player.level(), pos)) {
                return true;
            }
        }
        return false;
    }
}
