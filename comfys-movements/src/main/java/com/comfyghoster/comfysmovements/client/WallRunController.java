package com.comfyghoster.comfysmovements.client;

import java.util.HashSet;
import java.util.Set;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.Tags;

// Correr por la pared (lo llama MovementController cada tick). Se activa en el aire, manteniendo la tecla de correr y
// hacia delante:
// - con una pared a un lado: corre a lo largo de ella hasta 1,5 s (al principio casi sin caer, al final resbalando)
// - de frente a una pared: sube corriendo unos 3 bloques (una vez por salto); si llega arriba del todo, se sube al borde
// Saltar mientras corre impulsa hacia arriba (y hacia delante en la horizontal), nunca hacia atrás.
// La misma pared no se puede repetir hasta tocar el suelo; otra sí, para ir saltando de pared en pared.
@EventBusSubscriber(modid = ComfysMovements.MODID, value = Dist.CLIENT)
public final class WallRunController {
    // Para considerar que pulsa hacia delante
    private static final float INPUT_THRESHOLD = 0.1f;
    // Distancia (desde el centro del jugador) a la que se busca la pared, y altura (sobre los pies) a la que se mira
    private static final double WALL_PROBE = 0.65;
    private static final double WALL_PROBE_HEIGHT = 1.0;
    // Altura de los pies para ver si queda borde al llegar arriba en vertical
    private static final double LEDGE_PROBE_HEIGHT = 0.2;
    // Mirando a menos de 45° de la pared cuenta como "de frente" (vertical); si no, de lado (horizontal)
    private static final double FACING_WALL = 0.707;
    // Primera parte de la carrera horizontal en la que casi no cae (fracción de la duración)
    private static final double HOLD_FRACTION = 0.6;
    // Empujón suave hacia la pared para seguir pegado
    private static final double STICK = 0.05;
    private static final double VERTICAL_SPEED = 0.2;
    // Saltos desde la pared: horizontal (adelante, arriba y un poco hacia fuera), vertical (arriba) y subida al borde
    private static final double WALL_JUMP_FORWARD = 0.45;
    private static final double WALL_JUMP_UP = 0.55;
    private static final double WALL_JUMP_OUT = 0.2;
    private static final double VERTICAL_JUMP_UP = 0.55;
    private static final double LEDGE_HOP_UP = 0.45;
    private static final double LEDGE_HOP_FORWARD = 0.25;
    // La cámara se inclina como mucho estos grados por tick
    private static final float TILT_STEP = 2.0f;
    // Salto "hacia fuera": mirando a otro lado, Espacio te despega de la pared hacia donde miras. Velocidad y altura del salto, y lo
    // mínimo que debe alejarse de la pared (componente hacia fuera de la dirección de salto, aunque mires casi a lo largo de ella)
    static final double AWAY_JUMP_SPEED = 0.5;
    static final double AWAY_JUMP_UP = 0.58;
    private static final double AWAY_MIN_OUT = 0.35;
    // Cuánto hay que mirar fuera de la pared para que cuente (producto escalar de la vista con la cara de la pared: -1 = de
    // frente a ella, 0 = de lado, 1 = de espaldas). Subiendo o colgado de frente basta con no mirarla (>-0,4, unos 66° a un lado);
    // corriendo a lo largo de ella se mira de lado de normal, así que hay que mirar claramente hacia fuera
    static final double AWAY_LOOK_FRONT = -0.4;
    private static final double AWAY_LOOK_SIDE = 0.35;
    // Tras saltar de una pared, ticks antes de poder engancharse a otra (o a la misma): si no, se pegaría al instante
    private static final int REATTACH_TICKS = 5;
    // Salto de pared desde el aire (sin correr ni engancharse): hasta esta distancia del centro del jugador se busca la pared
    private static final double AIR_KICK_PROBE = 0.95;

    private enum Mode { NONE, HORIZONTAL, VERTICAL }

    private static Mode mode = Mode.NONE;
    // Hacia fuera de la pared (la cara del bloque que mira al jugador) y hacia dónde corre a lo largo de ella
    private static Direction wallNormal;
    private static Vec3 runDirection;
    // 1 = pared a la izquierda, -1 = a la derecha (solo en horizontal)
    private static int wallSide;
    private static long startedAt;
    // Paredes ya usadas desde el último aterrizaje: la cara y la coordenada de su plano
    private static final Set<Long> USED_WALLS = new HashSet<>();
    private static boolean verticalUsed;
    // Saltos desde la pared dados en este vuelo (límite: Config.WALL_JUMPS; se reinicia al tocar el suelo) y hasta qué tick no se
    // puede volver a engancharse
    private static int wallJumpsUsed;
    private static long reattachAt;
    // Cámara estable antes de correr por la pared: la pared candidata y cuántos ticks seguidos lleva mirando a lo largo de ella
    private static long steadyWall = Long.MIN_VALUE;
    private static int steadyTicks;
    // Inclinación de la cámara (grados), la del tick anterior y la de este, para suavizar entre fotogramas
    private static float tiltOld;
    private static float tilt;

    private WallRunController() {
    }

    public static boolean isRunning() {
        return mode != Mode.NONE;
    }

    static void reset() {
        mode = Mode.NONE;
        USED_WALLS.clear();
        verticalUsed = false;
        wallJumpsUsed = 0;
        reattachAt = 0;
        tiltOld = 0.0f;
        tilt = 0.0f;
    }

    // GIRO BRUSCO DE CÁMARA: el salto de pared "suelto" (en el aire junto a una pared, sin correr ni deslizarse) solo vale si en el último
    // instante se movió la cámara de golpe (como al girarse para saltar a otro lado). Así, al andar por terreno con cuestas, saltar cerca
    // de un desnivel ya no hace el salto de pared sin querer. Historial de la orientación de la cámara de los últimos FLICK_WINDOW ticks
    // (un cuarto de segundo: más despacio es mover la cámara para mirar, no para saltar)
    private static final int FLICK_WINDOW = 6;
    // Para que sea intención de saltar a otro sitio: antes del giro miraba a la pared o a lo largo de ella, y ahora claramente hacia fuera (coseno
    // entre la vista y la cara de la pared). Y separado del suelo: al menos estos bloques de aire bajo los pies
    private static final double FLICK_FROM = 0.35;
    private static final double FLICK_TO = 0.5;
    private static final double FLICK_AIR = 0.6;
    // Alturas (sobre los pies) a las que tiene que haber pared: un escalón o una cuesta no lo son
    private static final double[] KICK_HEIGHTS = { LEDGE_PROBE_HEIGHT, 1.2 };
    // Corriendo por la pared: recién empezado, Espacio es todavía el salto de antes, no un salto desde ella
    private static final int SETTLED_RUN_TICKS = 4;
    private static final float[] YAW_HISTORY = new float[FLICK_WINDOW];
    private static int yawIndex;
    private static boolean yawFilled;

    private static void recordYaw(LocalPlayer player) {
        YAW_HISTORY[yawIndex] = player.getYRot();
        yawIndex = (yawIndex + 1) % FLICK_WINDOW;
        if (yawIndex == 0) {
            yawFilled = true;
        }
    }

    // ¿Acaba de girar la cámara de golpe, de esa pared hacia fuera?
    private static boolean flickedAway(LocalPlayer player, Direction wall) {
        float threshold = Config.WALL_JUMP_FLICK_ANGLE.get().floatValue();
        if (threshold <= 0.0f) {
            return true;
        }
        int count = yawFilled ? FLICK_WINDOW : yawIndex;
        float now = player.getYRot();
        Vec3 normal = Vec3.atLowerCornerOf(wall.getNormal());
        if (Vec3.directionFromRotation(0.0f, now).dot(normal) < FLICK_TO) {
            return false;
        }
        for (int i = 0; i < count; i++) {
            if (Math.abs(net.minecraft.util.Mth.wrapDegrees(now - YAW_HISTORY[i])) >= threshold
                    && Vec3.directionFromRotation(0.0f, YAW_HISTORY[i]).dot(normal) <= FLICK_FROM) {
                return true;
            }
        }
        return false;
    }

    // Cada tick, después de los demás movimientos
    static void tick(Minecraft mc, LocalPlayer player, long ticks) {
        recordYaw(player);
        if (player.onGround() || player.isInWater() || player.isInLava() || player.onClimbable()) {
            if (isRunning()) {
                stop(player);
            }
            USED_WALLS.clear();
            verticalUsed = false;
            wallJumpsUsed = 0;
        }
        boolean wantsRun = MovementController.isDown(MovementController.WALL_RUN_KEY, mc.options.keySprint)
                && player.input.forwardImpulse > INPUT_THRESHOLD && mc.screen == null;
        if (mode == Mode.NONE) {
            if (wantsRun && !player.onGround() && MovementController.canMove(player) && !ClimbController.isClimbing()
                    && !WallSlideController.isSliding()) {
                tryStart(player, ticks);
            }
        } else if (!wantsRun || !MovementController.canMove(player)) {
            stop(player);
        } else if (mode == Mode.HORIZONTAL) {
            updateHorizontal(player, ticks);
        } else {
            updateVertical(player, ticks);
        }
        updateTilt();
    }

    private static void tryStart(LocalPlayer player, long ticks) {
        // Sin saltos de pared por gastar, o recién despegado de una: no se engancha
        if (jumpsExhausted() || ticks < reattachAt) {
            return;
        }
        Vec3 forward = MovementController.forward(player);
        Level level = player.level();
        // De frente a una pared: subir por ella
        Direction front = wallAt(level, player, forward, WALL_PROBE_HEIGHT);
        if (front != null && facing(forward, front) > FACING_WALL) {
            if (Config.VERTICAL_WALL_RUN.get() && !verticalUsed && player.getDeltaMovement().y > -0.3) {
                verticalUsed = true;
                begin(player, Mode.VERTICAL, front, Vec3.ZERO, 0, ticks, Move.WALL_RUN_UP);
            }
            return;
        }
        if (!Config.WALL_RUN.get()) {
            return;
        }
        // Con una pared a un lado: correr a lo largo de ella
        for (int side : new int[] { 1, -1 }) {
            Vec3 probe = MovementController.left(player).scale(side);
            Direction wall = wallAt(level, player, probe, WALL_PROBE_HEIGHT);
            if (wall == null || facing(forward, wall) > FACING_WALL || USED_WALLS.contains(wallKey(player, wall))) {
                continue;
            }
            // CÁMARA ESTABLE: solo empieza a correr si la vista va a lo largo de la pared (desvío <= wallRunSteadyAngle) durante
            // wallRunSteadySeconds seguidos al tocarla. Si al llegar mira hacia fuera (a donde quiere ir), no corre: se queda en el aire
            // junto a la pared y ESPACIO salta en esa dirección (tryAirWallJump). La cámara nunca hace saltar por sí sola, solo decide
            double maxOff = Math.sin(Math.toRadians(Config.WALL_RUN_STEADY_ANGLE.get()));
            if (Math.abs(forward.dot(Vec3.atLowerCornerOf(wall.getNormal()))) > maxOff) {
                steadyTicks = 0;
                continue;
            }
            long key = wallKey(player, wall);
            if (key != steadyWall) {
                steadyWall = key;
                steadyTicks = 0;
            }
            if (++steadyTicks < Config.toTicks(Config.WALL_RUN_STEADY_SECONDS.get())) {
                return;
            }
            steadyTicks = 0;
            // A lo largo de la pared, en el sentido en que iba (o hacia donde mira)
            Vec3 normal = Vec3.atLowerCornerOf(wall.getNormal());
            Vec3 motion = player.getDeltaMovement();
            Vec3 along = alongWall(new Vec3(motion.x, 0.0, motion.z), normal);
            if (along.lengthSqr() < 1.0E-3) {
                along = alongWall(forward, normal);
            }
            if (along.lengthSqr() < 1.0E-3) {
                continue;
            }
            USED_WALLS.add(wallKey(player, wall));
            begin(player, Mode.HORIZONTAL, wall, along.normalize(), side, ticks, side > 0 ? Move.WALL_RUN_LEFT : Move.WALL_RUN_RIGHT);
            return;
        }
    }

    private static void begin(LocalPlayer player, Mode newMode, Direction wall, Vec3 direction, int side, long ticks, Move move) {
        mode = newMode;
        wallNormal = wall;
        runDirection = direction;
        wallSide = side;
        startedAt = ticks;
        player.resetFallDistance();
        MovementController.perform(player, move);
    }

    private static void updateHorizontal(LocalPlayer player, long ticks) {
        long elapsed = ticks - startedAt;
        int duration = Config.toTicks(Config.WALL_RUN_SECONDS.get());
        // ¿Sigue habiendo pared al lado? ¿Se ha chocado de frente con algo (una esquina)?
        Vec3 normal = Vec3.atLowerCornerOf(wallNormal.getNormal());
        if (elapsed >= duration || wallAt(player.level(), player, normal.scale(-1.0), WALL_PROBE_HEIGHT) != wallNormal
                || hitsFront(player)) {
            stop(player);
            return;
        }
        Vec3 motion = player.getDeltaMovement();
        double vertical;
        long hold = Math.round(duration * HOLD_FRACTION);
        if (elapsed < hold) {
            // Al principio casi no cae: conserva algo de la subida del salto y luego se queda a la misma altura
            vertical = Math.max(motion.y * 0.6, 0.0);
        } else {
            // Al final va resbalando cada vez más deprisa
            vertical = -0.05 - 0.01 * (elapsed - hold);
        }
        double speed = Config.WALL_RUN_SPEED.get();
        player.setDeltaMovement(runDirection.x * speed - normal.x * STICK, vertical, runDirection.z * speed - normal.z * STICK);
        player.resetFallDistance();
    }

    private static void updateVertical(LocalPlayer player, long ticks) {
        long elapsed = ticks - startedAt;
        int duration = (int) Math.round(Config.VERTICAL_WALL_RUN_BLOCKS.get() / VERTICAL_SPEED);
        Vec3 normal = Vec3.atLowerCornerOf(wallNormal.getNormal());
        Vec3 intoWall = normal.scale(-1.0);
        if (wallAt(player.level(), player, intoWall, WALL_PROBE_HEIGHT) != wallNormal) {
            // Ya no hay pared a la altura del cuerpo: si aún la hay a la de los pies, es el borde de arriba y se sube a él
            if (wallAt(player.level(), player, intoWall, LEDGE_PROBE_HEIGHT) == wallNormal) {
                player.setDeltaMovement(intoWall.x * LEDGE_HOP_FORWARD, LEDGE_HOP_UP, intoWall.z * LEDGE_HOP_FORWARD);
            }
            stop(player);
            return;
        }
        if (elapsed >= duration) {
            stop(player);
            return;
        }
        player.setDeltaMovement(intoWall.x * STICK, VERTICAL_SPEED, intoWall.z * STICK);
        player.resetFallDistance();
    }

    // La animación del salto de pared: alterna lado si se encadenan (uno con la pierna derecha y giro a un lado, el otro al revés)
    private static boolean mirrorNext;

    static Move nextWallJumpMove() {
        mirrorNext = !mirrorNext;
        return mirrorNext ? Move.WALL_JUMP : Move.WALL_JUMP_ALT;
    }

    // ¿Ya no le quedan saltos de pared en este vuelo? Con wallJumpLimit = 0 (por defecto) nunca: son infinitos
    private static boolean jumpsExhausted() {
        int limit = Config.WALL_JUMP_LIMIT.get();
        return limit > 0 && wallJumpsUsed >= limit;
    }

    // SALTO DE PARED SIN ESTAR CORRIENDO NI ENGANCHADO: en el aire, tocando (o casi) una pared de verdad, girar la cámara de golpe hacia fuera y Espacio
    // salta desde ella hacia donde mira. Sin ese gesto (flickedAway) no sale: es el doble salto de siempre. La pared, a menos de AIR_KICK_PROBE del centro.
    // True si saltó (así no cuenta como doble salto)
    static boolean tryAirWallJump(LocalPlayer player) {
        if (!Config.WALL_RUN.get() || player.onGround() || !MovementController.canMove(player) || ClimbController.isClimbing()
                || jumpsExhausted() || MovementController.now() < reattachAt
                || !player.level().noCollision(player, player.getBoundingBox().expandTowards(0.0, -FLICK_AIR, 0.0))) {
            return false;
        }
        Vec3 look = MovementController.forward(player);
        Direction best = null;
        double bestAway = -2.0;
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            Vec3 probe = Vec3.atLowerCornerOf(dir.getNormal());
            Direction wall = null;
            for (double height : KICK_HEIGHTS) {
                wall = wallAtDistance(player.level(), player, probe, height, AIR_KICK_PROBE);
                if (wall == null) {
                    break;
                }
            }
            if (wall != null && flickedAway(player, wall)) {
                // La pared de la que más se aleja mirando hacia donde mira
                double away = look.dot(Vec3.atLowerCornerOf(wall.getNormal()));
                if (away > bestAway) {
                    bestAway = away;
                    best = wall;
                }
            }
        }
        if (best == null) {
            return false;
        }
        jumpAway(player, best);
        return true;
    }

    // Saltar mientras corre por la pared. Devuelve true si el salto era para esto (y así no cuenta como doble salto)
    static boolean onJumpPressed(LocalPlayer player) {
        if (mode == Mode.NONE) {
            return false;
        }
        if (MovementController.now() - startedAt < SETTLED_RUN_TICKS) {
            stop(player);
            return false;
        }
        // Mirando a otro lado (no a la pared): salto hacia fuera, hacia donde mira. Cuenta como salto de pared
        if (wantsJumpAway(player, wallNormal, mode == Mode.HORIZONTAL ? AWAY_LOOK_SIDE : AWAY_LOOK_FRONT)) {
            mode = Mode.NONE;
            jumpAway(player, wallNormal);
            return true;
        }
        Vec3 normal = Vec3.atLowerCornerOf(wallNormal.getNormal());
        if (mode == Mode.HORIZONTAL) {
            // Adelante y arriba, separándose un poco de la pared (hacia el lado, no hacia atrás) para poder saltar a otra
            player.setDeltaMovement(runDirection.x * WALL_JUMP_FORWARD + normal.x * WALL_JUMP_OUT, WALL_JUMP_UP,
                    runDirection.z * WALL_JUMP_FORWARD + normal.z * WALL_JUMP_OUT);
            countWallJump(player);
        } else {
            // Un último empujón hacia arriba, pegado a la pared
            player.setDeltaMovement(-normal.x * STICK, VERTICAL_JUMP_UP, -normal.z * STICK);
        }
        mode = Mode.NONE;
        player.resetFallDistance();
        MovementController.restoreDoubleJump();
        // El salto corta la pose de la pared y pone la suya
        MovementController.perform(player, nextWallJumpMove());
        return true;
    }

    // ¿Quiere despegarse de la pared hacia fuera? Sí si mira lo bastante lejos de ella (lookLimit, ver AWAY_LOOK_*) y aún le
    // quedan saltos de pared en este vuelo
    static boolean wantsJumpAway(LocalPlayer player, Direction wall, double lookLimit) {
        if (jumpsExhausted()) {
            return false;
        }
        return MovementController.forward(player).dot(Vec3.atLowerCornerOf(wall.getNormal())) > lookLimit;
    }

    // Salta de la pared hacia donde mira, separándose de ella aunque mire casi a lo largo. Quien llama deja ya su propio estado
    // (correr, agarrarse) apagado
    static void jumpAway(LocalPlayer player, Direction wall) {
        Vec3 normal = Vec3.atLowerCornerOf(wall.getNormal());
        Vec3 look = MovementController.forward(player);
        double out = look.dot(normal);
        Vec3 direction = out < AWAY_MIN_OUT ? look.add(normal.scale(AWAY_MIN_OUT - out)) : look;
        direction = direction.normalize();
        player.setDeltaMovement(direction.x * AWAY_JUMP_SPEED, AWAY_JUMP_UP, direction.z * AWAY_JUMP_SPEED);
        countWallJump(player);
        // El salto corta la pose de la pared y pone la suya (alternando el lado si se encadenan)
        MovementController.perform(player, nextWallJumpMove());
    }

    // Gasta un salto de pared. Tras él se puede volver a correr por una pared, también la misma y la subida vertical, pasado un
    // momento (REATTACH_TICKS)
    private static void countWallJump(LocalPlayer player) {
        wallJumpsUsed++;
        USED_WALLS.clear();
        verticalUsed = false;
        reattachAt = MovementController.now() + REATTACH_TICKS;
        player.resetFallDistance();
        MovementController.restoreDoubleJump();
    }

    // Deja de correr por la pared (por tiempo, por soltar la tecla, porque se acabó la pared...)
    static void stop(LocalPlayer player) {
        if (mode == Mode.NONE) {
            return;
        }
        mode = Mode.NONE;
        MovementController.restoreDoubleJump();
        MovementController.perform(player, Move.WALL_RUN_END);
    }

    // La cara de la pared (la que mira al jugador) si en esa dirección hay un bloque válido para correr por él
    static Direction wallAt(Level level, LocalPlayer player, Vec3 direction, double height) {
        return wallAtDistance(level, player, direction, height, WALL_PROBE);
    }

    // Igual, buscando a otra distancia
    static Direction wallAtDistance(Level level, LocalPlayer player, Vec3 direction, double height, double distance) {
        Vec3 center = player.position();
        BlockPos pos = BlockPos.containing(center.x + direction.x * distance, center.y + height, center.z + direction.z * distance);
        if (!isWallBlock(level, pos)) {
            return null;
        }
        // La cara que queda entre el jugador y el bloque: el eje en el que el jugador está más "fuera" del bloque
        double dx = center.x - (pos.getX() + 0.5);
        double dz = center.z - (pos.getZ() + 0.5);
        if (Math.abs(dx) > Math.abs(dz)) {
            return dx > 0 ? Direction.EAST : Direction.WEST;
        }
        return dz > 0 ? Direction.SOUTH : Direction.NORTH;
    }

    // Bloques sólidos completos (piedra, madera, troncos...). No: hojas, cristal ni bloques a medias (vallas, paneles, losas)
    static boolean isWallBlock(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !state.isAir() && state.isCollisionShapeFullBlock(level, pos) && !state.is(BlockTags.LEAVES)
                && !state.is(Tags.Blocks.GLASS_BLOCKS);
    }

    // Choca de frente con un bloque mientras corre a lo largo de la pared (una esquina interior)
    private static boolean hitsFront(LocalPlayer player) {
        return wallAt(player.level(), player, runDirection, WALL_PROBE_HEIGHT) != null && player.horizontalCollision;
    }

    // Cuánto mira hacia la pared (1 = de frente, 0 = de lado)
    static double facing(Vec3 forward, Direction wall) {
        return -forward.dot(Vec3.atLowerCornerOf(wall.getNormal()));
    }

    private static Vec3 alongWall(Vec3 vector, Vec3 normal) {
        return vector.subtract(normal.scale(vector.dot(normal)));
    }

    // Identifica una pared: su cara y la coordenada del plano (la X para las caras este/oeste, la Z para norte/sur)
    private static long wallKey(LocalPlayer player, Direction wall) {
        Vec3 normal = Vec3.atLowerCornerOf(wall.getNormal());
        BlockPos pos = BlockPos.containing(player.getX() - normal.x * WALL_PROBE, player.getY() + WALL_PROBE_HEIGHT,
                player.getZ() - normal.z * WALL_PROBE);
        int plane = wall.getAxis() == Direction.Axis.X ? pos.getX() : pos.getZ();
        return ((long) wall.ordinal() << 32) | (plane & 0xFFFFFFFFL);
    }

    // La cámara se inclina hacia el lado contrario a la pared mientras corre en horizontal
    private static void updateTilt() {
        tiltOld = tilt;
        float target = mode == Mode.HORIZONTAL ? -wallSide * Config.WALL_RUN_CAMERA_TILT.get().floatValue() : 0.0f;
        tilt += Mth.clamp(target - tilt, -TILT_STEP, TILT_STEP);
    }

    @SubscribeEvent
    static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        // Apagado por defecto (Config.CAMERA_EFFECTS): no pelear con mods de cámara como Punchy Moves
        if (!Config.CAMERA_EFFECTS.get() || (tilt == 0.0f && tiltOld == 0.0f) || !mc.options.getCameraType().isFirstPerson()) {
            return;
        }
        // Si en el juego se inclina HACIA la pared en vez de alejarse, basta con cambiar el signo en updateTilt
        event.setRoll(event.getRoll() + Mth.lerp((float) event.getPartialTick(), tiltOld, tilt));
    }
}
