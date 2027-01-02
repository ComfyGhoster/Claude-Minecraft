package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// VOLANDO EN CREATIVO (abilities.flying; no los élitros), con las mismas teclas que en el suelo:
//  - CORRER y CORRER RÁPIDO (FastSprint): adelante, lo de Minecraft más el multiplicador flightFastMultiplier; y también al subir o bajar
//    en vertical, donde Minecraft no corre
//  - HACIA DONDE SE MIRA (flightFollowsLook): avanzando, el vuelo sube o baja con la mirada, hasta en picado. Saltar y agacharse siguen subiendo y
//    bajando en vertical y mandan sobre la mirada
//  - SUBIR RECTO: mirando muy arriba, adelante + saltar sube en vertical en vez de en diagonal
//  - DASH (Q): un impulso largo hacia donde se mira (también arriba y abajo) o hacia las teclas pulsadas
//  - ESQUIVAR (E): quieto, se aparta con el cuerpo; desplazándose, un tonel sin perder la velocidad que lleva
// Como todo el movimiento del jugador, lo calcula su ordenador; al servidor se le avisa del dash y del esquive (sonido, invulnerabilidad
// y para que los demás vean la animación, que pone FlyMoveLayer, y las estelas, FlyFx)
public final class FlyMoves {
    private static final int DASH_TICKS = 10;
    private static final double DASH_DECAY = 0.87;
    private static final int DODGE_TICKS = 9;
    private static final double DODGE_DECAY = 0.84;
    // Por encima de esta velocidad (bloques por tick) el esquive es el de "desplazándose"
    private static final double MOVING_SPEED = 0.25;
    // Mirando más arriba de estos grados, adelante + saltar empieza a subir recto; a partir de los segundos, del todo
    private static final float STRAIGHT_FROM = 45.0f;
    private static final float STRAIGHT_FULL = 62.0f;
    // Con la mirada casi en horizontal, el dash va recto: no sube ni baja por unos pocos grados
    private static final float LEVEL_DEGREES = 12.0f;
    // Lo que suma Minecraft a la velocidad vertical cada tick, en veces la velocidad de vuelo
    private static final double VANILLA_VERTICAL = 3.0;

    // Corriendo en vertical: igual que FastSprint (mantener = correr; soltar y volver a mantener = correr rápido)
    private static boolean rising;
    private static boolean armed;
    // El impulso en marcha (dash o esquive): hacia dónde, desde cuándo, cuánto dura y a qué velocidad. null = ninguno
    private static Vec3 pushDirection;
    private static long pushStartedAt;
    private static int pushTicks;
    private static double pushSpeed;
    private static double pushDecay;
    private static boolean pushIsDash;
    private static long dashedAt = Long.MIN_VALUE / 2;
    private static boolean rollRight;
    private static boolean pushInWater;
    // En el agua se va más despacio que en el aire: desde esta velocidad ya es "desplazándose", y el esquive llega algo menos lejos
    private static final double MOVING_SPEED_WATER = 0.07;
    private static final double WATER_DODGE = 0.85;
    // Volando hacia donde se mira: la mirada casi horizontal no cuenta (para poder volar recto), y la velocidad vertical que lleva (bloques por tick)
    private static final float LOOK_LEVEL_DEGREES = 6.0f;
    // Lo que tarda en coger y perder velocidad: lo mismo que en horizontal (Minecraft la deja en 0,91 cada tick)
    private static final double AIR_KEEP = 0.91;
    private static double climb;

    private FlyMoves() {
    }

    public static boolean isFlying(LocalPlayer player) {
        return Config.COMMON_SPEC.isLoaded() && Config.FLIGHT_MOVES.get() && player.getAbilities().flying && player.isAlive()
                && !player.isSpectator() && !player.isPassenger() && !player.isFallFlying() && !player.isSleeping();
    }

    static void reset() {
        rising = false;
        armed = false;
        pushDirection = null;
        climb = 0.0;
    }

    // Cuándo fue el último dash volando (para el golpe de campo de visión de MoveCamera)
    static long dashedAt() {
        return dashedAt;
    }

    // Cada tick, después de FastSprint (lo llama MovementController)
    static void tick(Minecraft mc, LocalPlayer player) {
        if (!isFlying(player)) {
            // (esquivando en el agua, el impulso sigue)
            Vec3 kept = pushInWater && SwimController.canSwim(player) ? pushDirection : null;
            reset();
            pushDirection = kept;
            updatePush(player);
            return;
        }
        sprintVertical(mc, player);
        float straight = straightUp(player);
        if (straight > 0.0f) {
            // (la velocidad que ya llevaba hacia delante se apaga: si no, seguiría en diagonal un buen rato)
            Vec3 motion = player.getDeltaMovement();
            double keep = 1.0 - 0.35 * straight;
            player.setDeltaMovement(motion.x * keep, motion.y, motion.z * keep);
        }
        followLook(player);
        updatePush(player);
    }

    // La inclinación con la que vuela hacia donde mira (grados, hacia abajo positivos). 0 = en horizontal: sin avanzar, subiendo o bajando con las
    // teclas, o con la cámara desde arriba de Comfy's Camera (ahí la mirada apunta siempre al suelo)
    private static float lookSlope(LocalPlayer player) {
        if (!Config.FLIGHT_FOLLOWS_LOOK.get() || player.input.forwardImpulse <= 0.0f || vertical(player) != 0 || CameraBridge.fromAbove()) {
            return 0.0f;
        }
        float pitch = player.getXRot();
        float over = Math.max(0.0f, Math.abs(pitch) - LOOK_LEVEL_DEGREES);
        return Math.signum(pitch) * over * 90.0f / (90.0f - LOOK_LEVEL_DEGREES);
    }

    // La parte vertical del vuelo hacia donde se mira (la horizontal la reduce speedFactor: la velocidad total es la misma en cualquier dirección)
    private static void followLook(LocalPlayer player) {
        if (vertical(player) != 0 || pushDirection != null) {
            climb = 0.0;
            return;
        }
        float slope = lookSlope(player);
        double push = 0.0;
        if (slope != 0.0f) {
            double fast = FastSprint.isFast(player) ? Config.FLIGHT_FAST_MULTIPLIER.get() : 1.0;
            push = -Math.sin(Math.toRadians(slope)) * player.input.forwardImpulse * 0.98 * player.getAbilities().getFlyingSpeed() * (player.isSprinting() ? 2.0 : 1.0) * fast;
        }
        climb = climb * AIR_KEEP + push;
        if (Math.abs(climb) > 0.003) {
            Vec3 motion = player.getDeltaMovement();
            player.setDeltaMovement(motion.x, climb, motion.z);
        } else {
            climb = 0.0;
        }
    }

    private static int vertical(LocalPlayer player) {
        return (player.input.jumping ? 1 : 0) - (player.input.shiftKeyDown ? 1 : 0);
    }

    // Minecraft solo corre hacia delante: subiendo o bajando, aquí se suma lo que falta
    private static void sprintVertical(Minecraft mc, LocalPlayer player) {
        int direction = vertical(player);
        boolean held = FastSprint.held(mc);
        boolean fast;
        if (player.isSprinting()) {
            rising = direction != 0;
            armed = false;
            fast = FastSprint.isFast(player);
        } else {
            rising = direction != 0 && (rising || held);
            armed = rising && (armed || !held);
            fast = armed && held && Config.FAST_SPRINT.get();
        }
        if (!rising || pushDirection != null) {
            return;
        }
        // (correr dobla la velocidad de vuelo, como hace Minecraft en horizontal)
        double times = 2.0 * (fast ? Config.FLIGHT_FAST_MULTIPLIER.get() : 1.0) - 1.0;
        player.setDeltaMovement(player.getDeltaMovement().add(0.0, direction * times * VANILLA_VERTICAL * player.getAbilities().getFlyingSpeed(), 0.0));
    }

    // Cuánto sube recto (0 a 1): saltar mantenido y mirando muy arriba
    private static float straightUp(LocalPlayer player) {
        return vertical(player) <= 0 ? 0.0f : Mth.clamp((-player.getXRot() - STRAIGHT_FROM) / (STRAIGHT_FULL - STRAIGHT_FROM), 0.0f, 1.0f);
    }

    // Por cuánto se multiplica la velocidad de vuelo en horizontal (lo pregunta PlayerFlySpeedMixin)
    public static float speedFactor(LocalPlayer player) {
        if (!isFlying(player)) {
            return 1.0f;
        }
        float fast = FastSprint.isFast(player) ? Config.FLIGHT_FAST_MULTIPLIER.get().floatValue() : 1.0f;
        return fast * (1.0f - straightUp(player)) * Mth.cos(lookSlope(player) * Mth.DEG_TO_RAD);
    }

    // ---- DASH Y ESQUIVE. Devuelven true si está volando: entonces el dash o el esquive de siempre no hacen nada

    static boolean tryDash(LocalPlayer player) {
        if (!isFlying(player)) {
            return false;
        }
        long now = MovementController.now();
        if (pushDirection != null || !MovementController.DASH.isReady(now)) {
            return true;
        }
        Vec3 direction = wantedDirection(player);
        double speed = Config.FLIGHT_DASH_SPEED.get() * (FastSprint.isFast(player) ? Config.FAST_SPRINT_DASH_MULTIPLIER.get() : 1.0);
        push(player, direction, DASH_TICKS, speed, DASH_DECAY, true);
        dashedAt = now;
        MovementController.DASH.start(now, Config.dashCooldownTicks());
        MovementController.perform(player, Move.FLY_DASH);
        return true;
    }

    // Hacia dónde va un dash sin suelo (volando o en el agua): hacia donde se mira, o hacia las teclas pulsadas
    static Vec3 wantedDirection(LocalPlayer player) {
        float forward = player.input.forwardImpulse;
        float left = player.input.leftImpulse;
        float pitch = Math.abs(player.getXRot()) < LEVEL_DEGREES ? 0.0f : player.getXRot();
        Vec3 look = Vec3.directionFromRotation(pitch, player.getYRot());
        int up = vertical(player);
        // (hacia atrás o de lado, en horizontal; con saltar o agacharse, hacia arriba o hacia abajo)
        Vec3 ahead = forward < 0.0f || up != 0 ? MovementController.forward(player) : look;
        Vec3 wanted = ahead.scale(forward).add(MovementController.left(player).scale(left)).add(0.0, up, 0.0);
        return wanted.lengthSqr() > 1.0E-4 ? wanted.normalize() : look;
    }

    static boolean tryDodge(LocalPlayer player) {
        boolean water = !isFlying(player) && Config.SWIM_DODGE.get() && SwimController.canSwim(player);
        if (!isFlying(player) && !water) {
            return false;
        }
        long now = MovementController.now();
        if (pushDirection != null || !MovementController.DODGE.isReady(now)) {
            return true;
        }
        float forward = player.input.forwardImpulse;
        float left = player.input.leftImpulse;
        Vec3 side = MovementController.left(player);
        Vec3 ahead = MovementController.forward(player);
        boolean sideways = Math.abs(left) > MovementController.INPUT_THRESHOLD;
        boolean moving = player.getDeltaMovement().horizontalDistance() > (water ? MOVING_SPEED_WATER : MOVING_SPEED);
        Move move;
        Vec3 direction;
        if (forward < -MovementController.INPUT_THRESHOLD || (!moving && !sideways && forward < MovementController.INPUT_THRESHOLD)) {
            move = Move.FLY_DODGE_BACK;
            direction = ahead.scale(-1.0);
        } else if (moving) {
            // (sin tecla de lado, un tonel a cada lado)
            rollRight = sideways ? left < 0.0f : !rollRight;
            move = rollRight ? Move.FLY_ROLL_RIGHT : Move.FLY_ROLL_LEFT;
            direction = side.scale(rollRight ? -1.0 : 1.0);
        } else if (sideways) {
            move = left > 0.0f ? Move.FLY_DODGE_LEFT : Move.FLY_DODGE_RIGHT;
            direction = side.scale(Math.signum(left));
        } else {
            move = Move.FLY_DODGE_FORWARD;
            direction = ahead;
        }
        // (en el agua, según la corriente o la ola que haya)
        double speed = Config.DODGE_SPEED.get() * 1.3 * (water ? WATER_DODGE * WaterPush.factor(player, direction) : 1.0);
        push(player, direction, DODGE_TICKS, speed, DODGE_DECAY, false);
        pushInWater = water;
        MovementController.DODGE.start(now, Config.dodgeCooldownTicks());
        // (en primera persona, la cámara da la vuelta con el cuerpo, como en los esquives del suelo)
        if (move == Move.FLY_DODGE_FORWARD) {
            MoveCamera.startSpin(FlyMoveLayer.length(move), false, 1);
        } else if (move == Move.FLY_ROLL_LEFT || move == Move.FLY_ROLL_RIGHT) {
            MoveCamera.startSpin(FlyMoveLayer.length(move), true, move == Move.FLY_ROLL_LEFT ? -1 : 1);
        }
        MovementController.perform(player, move);
        return true;
    }

    private static void push(LocalPlayer player, Vec3 direction, int ticks, double speed, double decay, boolean dash) {
        pushDirection = direction;
        pushStartedAt = MovementController.now();
        pushTicks = ticks;
        pushSpeed = speed;
        pushDecay = decay;
        pushIsDash = dash;
        pushInWater = false;
        updatePush(player);
    }

    // Mantiene el impulso (el aire lo frenaría enseguida), cada tick un poco menos. Choca con algo = se acaba
    private static void updatePush(LocalPlayer player) {
        if (pushDirection == null) {
            return;
        }
        long elapsed = MovementController.now() - pushStartedAt;
        if (elapsed >= pushTicks || elapsed > 0 && (player.horizontalCollision || player.verticalCollision)) {
            pushDirection = null;
            return;
        }
        Vec3 push = pushDirection.scale(pushSpeed * Math.pow(pushDecay, elapsed));
        Vec3 motion = player.getDeltaMovement();
        // (el esquive solo manda en su dirección: lo que ya volaba se conserva)
        player.setDeltaMovement(pushIsDash ? push : push.add(motion.subtract(pushDirection.scale(motion.dot(pushDirection)))));
    }

    // EL VIENTO EN LA PANTALLA (lo dibuja SlideWindFx): de 0 a 1, más cuanto más rápido se vuela en cualquier dirección
    static float screenWind() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || !isFlying(player)) {
            return 0.0f;
        }
        double speed = Math.sqrt(player.distanceToSqr(player.xo, player.yo, player.zo));
        return Mth.clamp((float) ((speed - 0.3) / 1.6), 0.0f, 1.0f) * Config.FLIGHT_WIND.get().floatValue();
    }
}
