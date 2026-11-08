package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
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

// Escalar al estilo Assassin's Creed (lo llama MovementController cada tick):
// - agarrarse: clic derecho mientras sube corriendo por una pared (o justo después, antes de tocar el suelo), o en el aire
//   delante de la orilla de un bloque al alcance de las manos (se queda colgando de ella). Solo ahí: el resto del tiempo
//   el clic derecho sigue sirviendo para comer, poner bloques...
// - agarrado: A/D para moverse a los lados y S para bajar. Mientras se mueve, el agarre (la línea con dos marcas bajo la
//   mira) se va gastando; quieto, se recupera despacio. Si las marcas llegan al centro, se cae
// - escalar: espacio saca la barra del minijuego; espacio otra vez con el cursor dentro de la zona buena = impulso hacia
//   arriba (y se vuelve a agarrar al llegar arriba del impulso). Cada acierto estrecha la zona (hasta un mínimo). Fallar,
//   o dejar que el cursor llegue al final, = caer
// - colgado de una orilla (o con la cima de la pared al alcance), espacio sube a ella directamente, sin minijuego
// - soltarse: la tecla de agacharse. Si al subir se acaba la pared, se sube al borde
@EventBusSubscriber(modid = ComfysMovements.MODID, value = Dist.CLIENT)
public final class ClimbController {
    // Alturas (sobre los pies) a las que se busca la pared: las manos/pecho y los pies
    private static final double HANDS_HEIGHT = 1.0;
    private static final double FEET_HEIGHT = 0.2;
    // Cuánto más arriba de esa altura aún llegan las manos (colgado de una losa, la losa queda por encima)
    private static final double HANDS_REACH_UP = 0.6;
    // Para agarrarse hay que mirar más o menos hacia la pared (1 = de frente)
    private static final double GRAB_FACING = 0.5;
    // Tras terminar de subir corriendo, ticks en los que aún se puede agarrar
    private static final int GRAB_WINDOW_TICKS = 15;
    // Empujón suave hacia la pared para seguir pegado
    private static final double STICK = 0.05;
    // Distancias de la comprobación de pared al moverse de lado: hacia el lado y hacia la pared
    private static final double SIDE_PROBE = 0.45;
    private static final double WALL_PROBE = 0.65;
    // Orillas: dónde se buscan (altura sobre los pies) para agarrarse, cuánto queda colgando por debajo de la orilla,
    // hasta qué distancia de la cima puede subirse directamente y no mirar más abajo de esto (grados) para agarrarse
    private static final double LEDGE_MIN_HEIGHT = 1.2;
    private static final double LEDGE_MAX_HEIGHT = 2.6;
    private static final double LEDGE_HANG_DEPTH = 2.0;
    private static final double LEDGE_REACH = 2.1;
    private static final float MAX_LOOK_DOWN_FOR_LEDGE = 45.0f;
    // Subirse a la orilla: velocidad de subida, empujón final hacia dentro y tiempo máximo (ticks)
    private static final double MANTLE_SPEED = 0.3;
    private static final double MANTLE_FORWARD = 0.3;
    private static final int MANTLE_MAX_TICKS = 15;
    // Agarre que gasta cada salto del minijuego y lo que tarda en llenarse del todo en el suelo (ticks)
    private static final float JUMP_GRIP_COST = 0.08f;
    private static final float GROUND_REGEN_TICKS = 40.0f;
    // La zona buena empieza como pronto aquí (parte de la barra) y termina como tarde aquí
    private static final float ZONE_EARLIEST = 0.35f;
    private static final float ZONE_LATEST = 0.95f;
    private static final float INPUT_THRESHOLD = 0.1f;

    private enum Mode { NONE, HANG, JUMP, MANTLE }

    private static Mode mode = Mode.NONE;
    // Cara de la pared que mira al jugador
    private static Direction wallNormal;
    // Agarre: 1 = lleno, 0 = se cae. El del tick anterior, para suavizar el HUD
    private static float grip = 1.0f;
    private static float gripOld = 1.0f;
    private static long grabWindowUntil = Long.MIN_VALUE;
    // -1 = derecha, 0 = quieto, 1 = izquierda (para cambiar la animación solo cuando cambia)
    private static int shimmy;
    private static boolean wasDropDown;
    // Subiéndose a una orilla: hasta qué altura y desde cuándo
    private static double mantleTop;
    private static long mantleStartedAt;
    // Minijuego
    private static boolean barActive;
    private static long barStartedAt;
    private static float zoneStart;
    private static float zoneWidth;
    private static final RandomSource RANDOM = RandomSource.create();

    private ClimbController() {
    }

    public static boolean isClimbing() {
        return mode != Mode.NONE;
    }

    static void openGrabWindow(long now) {
        grabWindowUntil = now + GRAB_WINDOW_TICKS;
    }

    static void reset() {
        mode = Mode.NONE;
        barActive = false;
        grip = 1.0f;
        gripOld = 1.0f;
        grabWindowUntil = Long.MIN_VALUE;
    }

    // El clic derecho (si "Agarrarse" no tiene tecla propia): agarrarse, o no hacer nada mientras se está agarrado
    @SubscribeEvent
    static void onInteraction(InputEvent.InteractionKeyMappingTriggered event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (!event.isUseItem() || player == null) {
            return;
        }
        if (isClimbing() || (MovementController.CLIMB_KEY.isUnbound() && tryGrab(player))) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    static boolean tryGrab(LocalPlayer player) {
        if (!Config.CLIMB.get() || isClimbing() || player.onGround() || !MovementController.canMove(player)) {
            return false;
        }
        Vec3 forward = MovementController.forward(player);
        // 1) El borde de un bloque al alcance de las manos (en cualquier momento en el aire, sin mirar muy hacia abajo:
        //    así no estorba al poner bloques bajo los pies)
        if (player.getXRot() < MAX_LOOK_DOWN_FOR_LEDGE) {
            BlockPos ledge = findLedge(player, forward);
            if (ledge != null) {
                Direction face = faceToward(ledge, player.position());
                if (WallRunController.facing(forward, face) >= GRAB_FACING) {
                    // Se coloca colgando con las manos en la orilla (si cabe ahí). La cima real: en una losa de abajo, a
                    // media altura
                    double hangY = topOf(player.level(), ledge) - LEDGE_HANG_DEPTH;
                    if (player.level().noCollision(player, player.getBoundingBox().move(0.0, hangY - player.getY(), 0.0))) {
                        player.setPos(player.getX(), hangY, player.getZ());
                    }
                    grab(player, face);
                    return true;
                }
            }
        }
        // 2) La pared, mientras sube corriendo por ella o justo después
        if (!WallRunController.isRunningUp() && MovementController.now() >= grabWindowUntil) {
            return false;
        }
        Direction wall = WallRunController.wallAt(player.level(), player, forward, HANDS_HEIGHT);
        if (wall == null || WallRunController.facing(forward, wall) < GRAB_FACING) {
            return false;
        }
        grab(player, wall);
        return true;
    }

    // Busca, delante y a la altura de las manos, un bloque al que agarrarse con hueco libre encima (una orilla). El más bajo
    private static BlockPos findLedge(LocalPlayer player, Vec3 forward) {
        Level level = player.level();
        for (double height = LEDGE_MIN_HEIGHT; height <= LEDGE_MAX_HEIGHT; height += 0.25) {
            BlockPos pos = BlockPos.containing(player.getX() + forward.x * WALL_PROBE, player.getY() + height,
                    player.getZ() + forward.z * WALL_PROBE);
            if (isGripBlock(level, pos) && isOpen(level, pos.above())) {
                return pos;
            }
        }
        return null;
    }

    // Bloques a los que agarrarse: los de pared (completos y sólidos) y además losas y escaleras, que tienen borde aunque
    // no ocupen el bloque entero (correr por la pared sigue necesitando bloques completos)
    private static boolean isGripBlock(Level level, BlockPos pos) {
        if (WallRunController.isWallBlock(level, pos)) {
            return true;
        }
        BlockState state = level.getBlockState(pos);
        return (state.getBlock() instanceof SlabBlock || state.getBlock() instanceof StairBlock)
                && !state.getCollisionShape(level, pos).isEmpty();
    }

    // Altura de la cima de un bloque: 1 en los completos, 0,5 en una losa de abajo...
    private static double topOf(Level level, BlockPos pos) {
        VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
        return pos.getY() + (shape.isEmpty() ? 1.0 : shape.max(Direction.Axis.Y));
    }

    // El bloque al que se agarran las manos: a la altura de las manos o un poco más arriba (colgado de una losa suelta, por
    // debajo de las manos no hay nada). null si no hay ninguno
    private static BlockPos handsBlock(LocalPlayer player, Vec3 into) {
        for (double height : new double[] { HANDS_HEIGHT, HANDS_HEIGHT + HANDS_REACH_UP }) {
            BlockPos pos = blockAt(player, into, height);
            if (isGripBlock(player.level(), pos)) {
                return pos;
            }
        }
        return null;
    }

    // La cara del bloque que mira hacia ese punto (el eje en el que el punto queda más "fuera" del bloque)
    private static Direction faceToward(BlockPos pos, Vec3 point) {
        double dx = point.x - (pos.getX() + 0.5);
        double dz = point.z - (pos.getZ() + 0.5);
        if (Math.abs(dx) > Math.abs(dz)) {
            return dx > 0 ? Direction.EAST : Direction.WEST;
        }
        return dz > 0 ? Direction.SOUTH : Direction.NORTH;
    }

    // Sin nada con lo que chocar (aire, hierba, flores...)
    private static boolean isOpen(Level level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private static void grab(LocalPlayer player, Direction wall) {
        WallRunController.stop(player);
        grabWindowUntil = Long.MIN_VALUE;
        wallNormal = wall;
        mode = Mode.HANG;
        barActive = false;
        shimmy = 0;
        zoneWidth = Config.CLIMB_ZONE_START.get().floatValue();
        // El cuerpo se pone de cara a la pared. La vista solo se gira si se permiten los efectos de cámara (apagados por
        // defecto, para no pelear con mods de cámara): A/D van a lo largo de la pared de todas formas, mire donde mire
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
        MovementController.perform(player, Move.CLIMB_HANG);
    }

    // Cada tick
    static void tick(Minecraft mc, LocalPlayer player, long now) {
        gripOld = grip;
        boolean dropDown = MovementController.isDown(MovementController.CLIMB_DROP_KEY, mc.options.keyShift);
        boolean dropPressed = dropDown && !wasDropDown && mc.screen == null;
        wasDropDown = dropDown;
        if (!MovementController.CLIMB_KEY.isUnbound()) {
            while (MovementController.CLIMB_KEY.consumeClick()) {
                tryGrab(player);
            }
        }
        if (mode == Mode.NONE) {
            // Fuera de la pared también se recupera (en el suelo, en un par de segundos)
            grip = Math.min(1.0f, grip + (player.onGround() ? 1.0f / GROUND_REGEN_TICKS : regenPerTick()));
            if (player.onGround()) {
                grabWindowUntil = Long.MIN_VALUE;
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
        BlockPos hands = handsBlock(player, into);
        if (hands == null || faceToward(hands, player.position()) != wallNormal) {
            // Las manos ya no tienen pared: si los pies aún la tienen, es el borde de arriba y se sube; si no, se cae
            BlockPos feet = blockAt(player, into, FEET_HEIGHT);
            if (!isGripBlock(player.level(), feet) || !startMantle(player, feet, now)) {
                release(player);
            }
            return;
        }
        if (mode == Mode.JUMP) {
            updateJump(player, into);
            return;
        }
        if (barActive && barProgress(now, 0.0f) > 1.0f) {
            // El cursor llegó al final sin pulsar: se cae
            release(player);
            return;
        }

        // Moverse agarrado (no mientras está la barra del minijuego: está preparando el salto)
        Vec3 lateral = Vec3.ZERO;
        double vertical = 0.0;
        int newShimmy = 0;
        if (!barActive) {
            float side = player.input.leftImpulse;
            if (Math.abs(side) > INPUT_THRESHOLD) {
                // Hacia la izquierda de quien mira a la pared
                Vec3 direction = new Vec3(into.z, 0.0, -into.x).scale(Math.signum(side));
                if (hasWallBeside(player, into, direction)) {
                    lateral = direction.scale(Config.CLIMB_SHIMMY_SPEED.get());
                    newShimmy = side > 0 ? 1 : -1;
                }
            }
            if (player.input.forwardImpulse < -INPUT_THRESHOLD) {
                vertical = -Config.CLIMB_SHIMMY_SPEED.get();
            }
        }
        if (newShimmy != shimmy) {
            shimmy = newShimmy;
            MovementController.perform(player, shimmy > 0 ? Move.CLIMB_SHIMMY_LEFT : shimmy < 0 ? Move.CLIMB_SHIMMY_RIGHT : Move.CLIMB_HANG);
        }
        boolean moving = newShimmy != 0 || vertical != 0.0;
        if (moving) {
            grip -= drainPerTick();
        } else {
            grip = Math.min(1.0f, grip + regenPerTick());
        }
        if (grip <= 0.0f) {
            grip = 0.0f;
            release(player);
            return;
        }
        player.setDeltaMovement(lateral.x + into.x * STICK, vertical, lateral.z + into.z * STICK);
        player.resetFallDistance();
    }

    // Espacio mientras está agarrado: la primera vez saca la barra; la segunda, salta si acierta o se cae si falla.
    // Devuelve true si el salto era para esto (así no cuenta como doble salto ni salto desde la pared)
    static boolean onJumpPressed(LocalPlayer player) {
        if (mode == Mode.NONE) {
            return false;
        }
        if (mode == Mode.JUMP) {
            return true;
        }
        long now = MovementController.now();
        // Colgado y mirando a otro lado (no a la pared): Espacio despega hacia donde mira, sin minijuego. Cuenta como salto de
        // pared (WallRunController); el servidor se entera de que ya no escala con CLIMB_END. Con la barra ya sacada, sigue el minijuego
        if (mode == Mode.HANG && !barActive && WallRunController.wantsJumpAway(player, wallNormal, WallRunController.AWAY_LOOK_FRONT)) {
            mode = Mode.NONE;
            barActive = false;
            shimmy = 0;
            MovementController.perform(player, Move.CLIMB_END);
            WallRunController.jumpAway(player, wallNormal);
            return true;
        }
        // Colgado de una orilla (o con la cima de la pared al alcance): se sube directamente, sin minijuego
        if (!barActive && isAtLedge(player)) {
            startMantle(player, handsBlock(player, intoWall()), now);
            return true;
        }
        if (!barActive) {
            barActive = true;
            barStartedAt = now;
            float latestStart = Math.max(ZONE_EARLIEST, ZONE_LATEST - zoneWidth);
            zoneStart = ZONE_EARLIEST + RANDOM.nextFloat() * (latestStart - ZONE_EARLIEST);
            return true;
        }
        // El juego comprueba las teclas tick a tick (20 veces por segundo) y el cursor se dibuja más suave: se perdona
        // medio tick a cada lado para que lo que ves coincida con lo que cuenta
        float progress = barProgress(now, 0.0f);
        float tolerance = 0.5f / barTicks();
        if (progress >= zoneStart - tolerance && progress <= zoneStart + zoneWidth + tolerance) {
            jump(player);
        } else {
            release(player);
        }
        return true;
    }

    private static void jump(LocalPlayer player) {
        barActive = false;
        mode = Mode.JUMP;
        shimmy = 0;
        zoneWidth = Math.max(Config.CLIMB_ZONE_MIN.get().floatValue(), zoneWidth * Config.CLIMB_ZONE_SHRINK.get().floatValue());
        grip = Math.max(0.01f, grip - JUMP_GRIP_COST);
        Vec3 into = intoWall();
        player.setDeltaMovement(into.x * STICK, Config.CLIMB_JUMP_POWER.get(), into.z * STICK);
        player.resetFallDistance();
        MovementController.perform(player, Move.CLIMB_UP);
    }

    // Subiendo tras un acierto: al llegar arriba del impulso (o chocar con un techo) se vuelve a agarrar
    private static void updateJump(LocalPlayer player, Vec3 into) {
        Vec3 motion = player.getDeltaMovement();
        if (motion.y <= 0.0 || player.verticalCollision) {
            mode = Mode.HANG;
            player.setDeltaMovement(into.x * STICK, 0.0, into.z * STICK);
            MovementController.perform(player, Move.CLIMB_HANG);
            return;
        }
        player.setDeltaMovement(into.x * STICK, motion.y, into.z * STICK);
        player.resetFallDistance();
    }

    // ¿La cima del bloque que tiene en las manos está tan cerca que puede subirse a ella?
    private static boolean isAtLedge(LocalPlayer player) {
        BlockPos hands = handsBlock(player, intoWall());
        if (hands == null) {
            return false;
        }
        double top = ledgeTop(player.level(), hands);
        return !Double.isNaN(top) && top - player.getY() <= LEDGE_REACH;
    }

    // La altura de la cima de la columna de bloques que empieza en "pos" (NaN si es más alta que unos pocos bloques).
    // Si arriba del todo hay una losa o una escalera, cuenta su altura real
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

    // Empieza a subirse a la orilla de la columna de bloques de "from". Devuelve false si arriba no cabe
    private static boolean startMantle(LocalPlayer player, BlockPos from, long now) {
        double top = ledgeTop(player.level(), from);
        if (Double.isNaN(top)) {
            return false;
        }
        Vec3 into = intoWall();
        // ¿Cabe de pie encima de la orilla, un poco hacia dentro?
        if (!player.level().noCollision(player, player.getBoundingBox().move(into.x * 0.6, top - player.getY() + 0.01, into.z * 0.6))) {
            return false;
        }
        mode = Mode.MANTLE;
        mantleTop = top;
        mantleStartedAt = now;
        barActive = false;
        shimmy = 0;
        MovementController.perform(player, Move.CLIMB_UP);
        return true;
    }

    // Subiéndose: sube pegado a la pared hasta tener los pies por encima de la orilla y entonces se echa hacia dentro
    private static void updateMantle(LocalPlayer player, Vec3 into, long now) {
        if (player.getY() >= mantleTop + 0.05 || (player.onGround() && player.getY() >= mantleTop - 0.01)) {
            player.setDeltaMovement(into.x * MANTLE_FORWARD, 0.0, into.z * MANTLE_FORWARD);
            mode = Mode.NONE;
            MovementController.restoreDoubleJump();
            MovementController.perform(player, Move.CLIMB_END);
            return;
        }
        // Atascado o con un techo encima: se suelta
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
        barActive = false;
        shimmy = 0;
        MovementController.consumeDoubleJump();
        MovementController.perform(player, Move.CLIMB_END);
    }

    private static Vec3 intoWall() {
        return Vec3.atLowerCornerOf(wallNormal.getOpposite().getNormal());
    }

    private static Direction wallAt(LocalPlayer player, Vec3 into, double height) {
        return WallRunController.wallAt(player.level(), player, into, height);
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

    private static float drainPerTick() {
        return 1.0f / Config.toTicks(Config.CLIMB_GRIP_SECONDS.get());
    }

    private static float regenPerTick() {
        return 1.0f / Config.toTicks(Config.CLIMB_GRIP_REGEN_SECONDS.get());
    }

    private static float barTicks() {
        return Config.toTicks(Config.CLIMB_BAR_SECONDS.get());
    }

    // Para el HUD
    static float barProgress(long now, float partialTick) {
        return (now + partialTick - barStartedAt) / barTicks();
    }

    static boolean isBarActive() {
        return barActive && mode == Mode.HANG;
    }

    static float zoneStart() {
        return zoneStart;
    }

    static float zoneWidth() {
        return zoneWidth;
    }

    static float grip(float partialTick) {
        return Mth.lerp(partialTick, gripOld, grip);
    }
}
