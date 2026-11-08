package com.comfyghoster.comfysmovements.client;

import org.lwjgl.glfw.GLFW;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;
import com.comfyghoster.comfysmovements.MovePayload;
import com.comfyghoster.comfysmovements.PlayerStates;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// El corazón del mod en el cliente: lee las teclas y empuja al jugador.
// En Minecraft el movimiento del jugador lo calcula su propio ordenador y el servidor lo acepta, así que el impulso se aplica
// aquí (por eso se siente instantáneo, sin esperar al servidor). Luego se avisa al servidor para el sonido, las partículas
// y para que los demás jugadores vean la animación.
@EventBusSubscriber(modid = ComfysMovements.MODID, value = Dist.CLIENT)
public final class MovementController {
    private static final String CATEGORY = "key.categories." + ComfysMovements.MODID;

    // Todas se cambian en Opciones > Controles, categoría "Comfy's Movements"
    // Q = dash
    public static final KeyMapping DASH_KEY = new KeyMapping("key." + ComfysMovements.MODID + ".dash",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Q, CATEGORY);
    // E = esquivar (en el aire, justo antes de aterrizar: voltereta de aterrizaje)
    public static final KeyMapping DODGE_KEY = new KeyMapping("key." + ComfysMovements.MODID + ".dodge",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_E, CATEGORY);
    // Estas dos vienen SIN tecla: mientras estén vacías se usa la tecla de Minecraft equivalente (agacharse y saltar),
    // sea cual sea la que tenga puesta cada jugador. Si se les pone una tecla, se usa esa
    public static final KeyMapping SLIDE_KEY = new KeyMapping("key." + ComfysMovements.MODID + ".slide",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY);
    public static final KeyMapping DOUBLE_JUMP_KEY = new KeyMapping("key." + ComfysMovements.MODID + ".double_jump",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY);
    // Correr por la pared: vacía = la tecla de correr de Minecraft
    public static final KeyMapping WALL_RUN_KEY = new KeyMapping("key." + ComfysMovements.MODID + ".wall_run",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY);
    // Deslizarse pared abajo: vacía = la tecla de agacharse
    public static final KeyMapping WALL_SLIDE_KEY = new KeyMapping("key." + ComfysMovements.MODID + ".wall_slide",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY);
    // V = gatear (tumbarse; cabe por huecos de 1 bloque)
    public static final KeyMapping CRAWL_KEY = new KeyMapping("key." + ComfysMovements.MODID + ".crawl",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, CATEGORY);
    // Agarrarse a la pared: vacía = clic derecho (usar objeto). Soltarse: vacía = la tecla de agacharse
    public static final KeyMapping CLIMB_KEY = new KeyMapping("key." + ComfysMovements.MODID + ".climb",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY);
    public static final KeyMapping CLIMB_DROP_KEY = new KeyMapping("key." + ComfysMovements.MODID + ".climb_drop",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY);

    // Para considerar que el jugador pulsa hacia un lado/delante (las teclas dan 1 o 0; con mando pueden ser valores intermedios)
    private static final float INPUT_THRESHOLD = 0.1f;
    // Ticks en el aire antes de permitir el doble salto (evita que el mismo salto desde el suelo cuente como doble)
    private static final int DOUBLE_JUMP_MIN_AIR_TICKS = 2;
    // Distancias por delante (en bloques) a las que se mira si hay precipicio para el clavado
    private static final double[] CLIFF_PROBES = { 1.5, 3.0 };
    // Voltereta hacia atrás: en este tick las manos tocan el suelo (tiene que coincidir con la animación) y empieza el empujón,
    // que se va frenando un poco cada tick hasta terminar
    private static final int HANDS_DOWN_TICK = 5;
    private static final int HANDSPRING_END_TICK = 11;
    private static final double HANDSPRING_PUSH_DECAY = 0.82;
    // Esquive: dura 10 ticks (medio segundo) frenándose un poco cada tick (unos 3,5 bloques con el impulso por defecto).
    // El saltito atrás (sin dirección) es más corto
    private static final int DODGE_TICKS = 10;
    private static final int BACKSTEP_TICKS = 6;
    private static final double BACKSTEP_SPEED_FACTOR = 0.85;
    private static final double BACKSTEP_HOP = 0.25;
    private static final double DODGE_DECAY = 0.87;
    // Esquive en el aire: velocidad vertical mínima al empezar (frena la caída un instante)
    private static final double AIR_DODGE_LIFT = 0.1;
    // Voltereta de aterrizaje: solo si ya ha caído lo bastante para hacerse daño y el suelo llegará en los próximos ticks
    private static final float BREAKFALL_MIN_FALL = 3.0f;
    private static final int BREAKFALL_WINDOW_TICKS = 5;
    private static final int BREAKFALL_GIVE_UP_TICKS = 20;
    // Deslizamiento: se frena un poco cada tick y termina al bajar de esta velocidad
    private static final double SLIDE_DECAY = 0.93;
    private static final double SLIDE_MIN_SPEED = 0.2;

    // Voltereta del final de la zambullida: lo que dura (igual que su animación), velocidad mínima con la que rueda y cuánto
    // se frena cada tick (rueda unos 1,5-2 bloques)
    private static final int DIVE_ROLL_TICKS = 10;
    private static final double DIVE_ROLL_MIN_SPEED = 0.3;
    private static final double DIVE_ROLL_DECAY = 0.82;
    // Caída fuerte: grados que baja la cámara con el golpe y ticks que tarda en volver
    private static final float LANDING_DIP_DEGREES = 7.0f;
    private static final double LANDING_DIP_TICKS = 10.0;

    // Reloj propio en ticks (se para con el juego en pausa, igual que los cooldowns)
    private static long ticks;
    // Aturdido por una caída fuerte: desde cuándo y hasta cuándo (0 = nunca)
    private static long stunStartedAt;
    private static long stunUntil;
    private static final Cooldown DASH = new Cooldown();
    private static final Cooldown DODGE = new Cooldown();

    private static LocalPlayer lastPlayer;
    private static int airTicks;
    private static boolean doubleJumpUsed;
    // Ya esquivó en el aire en este salto (se recupera al tocar el suelo)
    private static boolean airDodgeUsed;
    private static boolean wasJumpDown;
    private static boolean wasVanillaJumpDown;
    private static boolean wasSlideDown;
    private static boolean wasCrawlDown;
    // Diagnóstico (temporal) de gatear: tick en el que comprobar la postura (0 = nada pendiente)
    private static final int CRAWL_CHECK_DELAY = 5;
    private static long crawlCheckAt;
    private static boolean wasSprinting;

    // Voltereta hacia atrás en curso: hacia dónde se desliza y cuándo empezó (null = ninguna)
    private static Vec3 handspringDirection;
    private static long handspringStartedAt;

    // Esquive en curso (null = ninguno)
    private static Vec3 dodgeDirection;
    private static long dodgeStartedAt;
    private static int dodgeLength;
    private static double dodgeSpeed;

    // Voltereta de aterrizaje pulsada, esperando a tocar el suelo
    private static boolean breakfallPending;
    private static long breakfallPressedAt;

    // Deslizamiento en curso (null = ninguno)
    private static Vec3 slideDirection;
    private static long slideStartedAt;
    private static double slideSpeed;
    private static long slideReadyAt;

    // Zambullida en curso (esperando a tocar el suelo) y la voltereta del final: hacia dónde rueda, desde cuándo y a qué velocidad
    private static boolean diving;
    private static Vec3 diveRollDirection;
    private static long diveRollStartedAt = Long.MIN_VALUE / 2;
    private static double diveRollSpeed;
    // Cuándo empezó el giro de 360° de la cámara (voltereta de la zambullida o voltereta de aterrizaje)
    private static long rollCameraStartedAt = Long.MIN_VALUE / 2;

    private MovementController() {
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            lastPlayer = null;
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        ticks++;
        MoveAnimator.tick();
        // Al reaparecer tras morir el jugador es un objeto nuevo: se reinicia lo que estaba haciendo (los cooldowns se conservan)
        if (player != lastPlayer) {
            lastPlayer = player;
            airTicks = 0;
            doubleJumpUsed = false;
            airDodgeUsed = false;
            wasJumpDown = isDown(DOUBLE_JUMP_KEY, mc.options.keyJump);
            wasVanillaJumpDown = mc.options.keyJump.isDown();
            wasSlideDown = isDown(SLIDE_KEY, mc.options.keyShift);
            wasCrawlDown = CRAWL_KEY.isDown();
            WallRunController.reset();
            ClimbController.reset();
            WallSlideController.reset();
            wasSprinting = false;
            handspringDirection = null;
            dodgeDirection = null;
            breakfallPending = false;
            slideDirection = null;
            stunUntil = 0;
            diving = false;
            diveRollDirection = null;
        }

        updateHandspring(player);
        updateDodge(player);
        updateSlide(player);
        // Antes que la voltereta de aterrizaje: si se pulsó (E), esa tiene prioridad sobre la de la zambullida
        updateDiveLanding(player);
        updateDiveRoll(player);
        updateBreakfall(player);

        if (player.onGround() || player.isInWater() || player.isInLava() || player.onClimbable()) {
            airTicks = 0;
            doubleJumpUsed = false;
            airDodgeUsed = false;
        } else {
            airTicks++;
        }

        // La tecla de saltar de Minecraft, agarrado a la pared, es el minijuego de escalar; corriendo por la pared, un salto
        // desde ella. En los dos casos no cuenta como doble salto
        boolean vanillaJumpDown = mc.options.keyJump.isDown();
        boolean jumpUsed = vanillaJumpDown && !wasVanillaJumpDown && mc.screen == null
                && (ClimbController.onJumpPressed(player) || WallRunController.onJumpPressed(player));
        wasVanillaJumpDown = vanillaJumpDown;

        // El doble salto se activa al PULSAR la tecla en el aire (no por mantenerla pulsada desde el suelo)
        boolean jumpDown = isDown(DOUBLE_JUMP_KEY, mc.options.keyJump);
        if (jumpDown && !wasJumpDown && mc.screen == null && !jumpUsed && !ClimbController.isClimbing()) {
            tryDoubleJump(player);
        }
        wasJumpDown = jumpDown;

        ClimbController.tick(mc, player, ticks);
        WallSlideController.tick(mc, player);
        WallRunController.tick(mc, player, ticks);

        // El deslizamiento, al pulsar la tecla de agacharse mientras corre
        boolean slideDown = isDown(SLIDE_KEY, mc.options.keyShift);
        if (slideDown && !wasSlideDown && mc.screen == null) {
            trySlide(player);
        }
        wasSlideDown = slideDown;

        updateCrawl(mc, player);
        checkCrawl(player);

        // consumeClick() devuelve true una vez por cada pulsación
        while (DASH_KEY.consumeClick()) {
            tryDash(player);
        }
        while (DODGE_KEY.consumeClick()) {
            tryDodge(mc, player);
        }
        wasSprinting = player.isSprinting();
    }

    // La tecla propia del mod si tiene una puesta; si está vacía, la de Minecraft
    static boolean isDown(KeyMapping own, KeyMapping vanilla) {
        return own.isUnbound() ? vanilla.isDown() : own.isDown();
    }

    // ¿Puede hacer movimientos ahora? (no volando, ni nadando, ni en escaleras, ni montado, ni gateando, ni aturdido...)
    static boolean canMove(LocalPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.getAbilities().flying && !player.isFallFlying()
                && !player.isPassenger() && !player.isInWater() && !player.isInLava() && !player.onClimbable()
                && !player.isSleeping() && !player.isSwimming() && !PlayerStates.isCrawling(player) && !isStunned();
    }

    // Caída fuerte (la avisa el servidor): aturdido un momento, sin poder moverse; se corta lo que estuviera haciendo
    public static void startStun(LocalPlayer player) {
        stunStartedAt = ticks;
        stunUntil = ticks + Config.toTicks(Config.HARD_LANDING_SECONDS.get());
        dodgeDirection = null;
        handspringDirection = null;
        endSlide(player);
        WallRunController.stop(player);
        ClimbController.release(player);
        player.setSprinting(false);
        diving = false;
        diveRollDirection = null;
        diveRollStartedAt = Long.MIN_VALUE / 2;
        rollCameraStartedAt = Long.MIN_VALUE / 2;
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(0.0, motion.y, 0.0);
    }

    // Zambullida: al tocar el suelo (no agua, ni escalera...), sigue con una voltereta hacia delante por el suelo.
    // Si se pulsó la voltereta de aterrizaje (E), gana esa; si el servidor avisa de caída fuerte, la corta startStun
    private static void updateDiveLanding(LocalPlayer player) {
        if (!diving) {
            return;
        }
        if (player.isInWater() || player.isInLava() || player.onClimbable() || player.isFallFlying()
                || player.getAbilities().flying || !player.isAlive()) {
            diving = false;
            return;
        }
        if (!player.onGround()) {
            return;
        }
        diving = false;
        if (breakfallPending || isStunned()) {
            return;
        }
        Vec3 motion = player.getDeltaMovement();
        Vec3 horizontal = new Vec3(motion.x, 0.0, motion.z);
        diveRollDirection = horizontal.lengthSqr() > 1.0E-4 ? horizontal.normalize() : forward(player);
        diveRollSpeed = Math.max(DIVE_ROLL_MIN_SPEED, horizontal.length());
        diveRollStartedAt = ticks;
        rollCameraStartedAt = ticks;
        perform(player, Move.DIVE_ROLL);
    }

    // Mientras rueda, sigue avanzando por el suelo frenándose (sin esto, el rozamiento lo pararía de golpe)
    private static void updateDiveRoll(LocalPlayer player) {
        if (diveRollDirection == null) {
            return;
        }
        long elapsed = ticks - diveRollStartedAt;
        if (elapsed >= DIVE_ROLL_TICKS || player.horizontalCollision || !canMove(player)) {
            diveRollDirection = null;
            return;
        }
        double speed = diveRollSpeed * Math.pow(DIVE_ROLL_DECAY, elapsed);
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(diveRollDirection.x * speed, motion.y, diveRollDirection.z * speed);
    }

    public static boolean isStunned() {
        return ticks < stunUntil;
    }

    // Aturdido no se anda ni se salta (mirar alrededor sí)
    @SubscribeEvent
    static void onMovementInput(MovementInputUpdateEvent event) {
        if (isStunned()) {
            Input input = event.getInput();
            input.forwardImpulse = 0.0f;
            input.leftImpulse = 0.0f;
            input.up = false;
            input.down = false;
            input.left = false;
            input.right = false;
            input.jumping = false;
        }
    }

    // Efectos de cámara, solo en primera persona:
    // - volteretas al aterrizar (la del final de la zambullida y la de aterrizaje con E): una vuelta completa en vertical,
    //   hacia delante, a la vez que la animación (las dos duran 10 ticks). Tiene su propia opción (diveRollCamera, encendida
    //   por defecto)
    // - golpe de la caída fuerte: la cámara cae unos grados hacia abajo y vuelve poco a poco. Va con cameraEffects, apagada
    //   por defecto para no pelear con mods de cámara como Punchy Moves
    @SubscribeEvent
    static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
            return;
        }
        double now = ticks + event.getPartialTick();
        double rollAge = now - rollCameraStartedAt;
        if (Config.DIVE_ROLL_CAMERA.get() && rollAge >= 0.0 && rollAge < DIVE_ROLL_TICKS) {
            // Empieza y termina despacio: así la vuelta enlaza con la vista normal sin tirones
            double eased = 0.5 - 0.5 * Math.cos(Math.PI * rollAge / DIVE_ROLL_TICKS);
            event.setPitch(event.getPitch() + (float) (360.0 * eased));
        }
        double dipAge = now - stunStartedAt;
        if (Config.CAMERA_EFFECTS.get() && stunUntil != 0 && dipAge >= 0.0 && dipAge < LANDING_DIP_TICKS) {
            double left = 1.0 - dipAge / LANDING_DIP_TICKS;
            event.setPitch(event.getPitch() + (float) (LANDING_DIP_DEGREES * left * left));
        }
    }

    // Gatear con V: pulsar para tumbarse y otra vez para levantarse (o solo mientras se mantiene, según la configuración).
    // Si al levantarse hay un techo bajo, Minecraft lo deja gateando hasta que haya sitio. En el agua, volando, montado
    // o durmiendo deja de gatear solo
    private static void updateCrawl(Minecraft mc, LocalPlayer player) {
        boolean crawling = PlayerStates.isCrawling(player);
        boolean keyDown = CRAWL_KEY.isDown();
        boolean wanted = crawling;
        if (mc.screen == null) {
            if (Config.CRAWL_TOGGLE.get()) {
                if (keyDown && !wasCrawlDown) {
                    wanted = !crawling;
                }
            } else {
                wanted = keyDown;
            }
        }
        wasCrawlDown = keyDown;
        if (player.isInWater() || player.isInLava() || player.getAbilities().flying || player.isFallFlying()
                || player.isPassenger() || player.isSleeping() || !player.isAlive() || !Config.CRAWL.get()) {
            wanted = false;
        }
        if (wanted == crawling) {
            return;
        }
        if (wanted) {
            // Tumbarse corta lo que estuviera haciendo
            endSlide(player);
            dodgeDirection = null;
            handspringDirection = null;
            WallRunController.stop(player);
            ClimbController.release(player);
        }
        PlayerStates.setCrawling(player, wanted);
        perform(player, wanted ? Move.CRAWL : Move.CRAWL_END);
        // Diagnóstico (temporal): queda en logs/latest.log, y unos ticks después se comprueba si la postura cambió de verdad
        ComfysMovements.LOGGER.info("[Crawl] {} (pose ahora: {})", wanted ? "ON" : "OFF", player.getPose());
        crawlCheckAt = ticks + CRAWL_CHECK_DELAY;
    }

    // Diagnóstico (temporal) de gatear: postura, postura forzada y altura unos ticks después de pulsar la tecla
    private static void checkCrawl(LocalPlayer player) {
        if (crawlCheckAt != 0 && ticks >= crawlCheckAt) {
            crawlCheckAt = 0;
            ComfysMovements.LOGGER.info("[Crawl] comprobación: gateando={} pose={} forzada={} altura={}",
                    PlayerStates.isCrawling(player), player.getPose(), player.getForcedPose(), player.getBbHeight());
        }
    }

    private static void tryDoubleJump(LocalPlayer player) {
        if (!Config.DOUBLE_JUMP.get() || player.onGround() || airTicks < DOUBLE_JUMP_MIN_AIR_TICKS || doubleJumpUsed
                || !canMove(player)) {
            return;
        }
        doubleJumpUsed = true;
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(motion.x, Config.DOUBLE_JUMP_POWER.get(), motion.z);
        player.resetFallDistance();
        perform(player, Move.DOUBLE_JUMP);
    }

    private static void tryDash(LocalPlayer player) {
        if (!DASH.isReady(ticks) || dodgeDirection != null || !canMove(player)) {
            return;
        }
        float forwardInput = player.input.forwardImpulse;
        float leftInput = player.input.leftImpulse;
        Vec3 forward = forward(player);
        Vec3 left = left(player);
        Vec3 input = forward.scale(forwardInput).add(left.scale(leftInput));
        Vec3 direction = input.lengthSqr() > 1.0E-4 ? input.normalize() : forward;
        boolean sideways = Math.abs(leftInput) > INPUT_THRESHOLD && Math.abs(forwardInput) < INPUT_THRESHOLD;
        boolean backwards = forwardInput < -INPUT_THRESHOLD;
        Vec3 motion = player.getDeltaMovement();

        Move move;
        double speed;
        double lift;
        if (player.onGround()) {
            if (backwards && !sideways && Config.BACK_HANDSPRING.get()) {
                // Hacia atrás: voltereta apoyando las manos. Va pegada al suelo (sin saltito); el resto del deslizamiento
                // y el empujón de las manos los pone updateHandspring en los ticks siguientes
                move = Move.BACK_HANDSPRING;
                speed = Config.HANDSPRING_SPEED.get();
                lift = motion.y;
                handspringDirection = direction;
                handspringStartedAt = ticks;
            } else if (player.isSprinting() && forwardInput > INPUT_THRESHOLD) {
                // Corriendo: salto largo
                move = Move.LONG_JUMP;
                speed = Config.LONG_JUMP_SPEED.get();
                lift = Config.LONG_JUMP_LIFT.get();
            } else {
                // Andando o quieto: dash corto (de lado con giro, o hacia delante/atrás)
                move = sideways ? (leftInput > 0 ? Move.DASH_LEFT : Move.DASH_RIGHT) : (backwards ? Move.DASH_BACK : Move.DASH_FORWARD);
                speed = Config.SIDE_DASH_SPEED.get();
                lift = Config.SIDE_DASH_HOP.get();
            }
        } else if (sideways || backwards) {
            // En el aire hacia un lado o hacia atrás: el mismo dash corto, sin perder la altura que llevaba
            move = sideways ? (leftInput > 0 ? Move.DASH_LEFT : Move.DASH_RIGHT) : Move.DASH_BACK;
            speed = Config.SIDE_DASH_SPEED.get();
            lift = Math.max(motion.y, Config.SIDE_DASH_HOP.get() * 0.5);
        } else if (!isHighEnoughToDive(player)) {
            // En el aire hacia delante pero con el suelo cerca (menos de airDiveMinHeight bloques de vacío debajo): no hay
            // zambullida; hace lo mismo que corriendo + dash en el suelo (el salto largo)
            move = Move.LONG_JUMP;
            speed = Config.LONG_JUMP_SPEED.get();
            lift = Math.max(motion.y, Config.LONG_JUMP_LIFT.get());
        } else {
            // En el aire hacia delante y a buena altura: zambullida, o clavado si delante hay un precipicio (o agua honda)
            move = isCliffAhead(player, direction) ? Move.CLIFF_DIVE : Move.AIR_DIVE;
            speed = Config.AIR_DIVE_SPEED.get();
            lift = Math.max(motion.y, Config.AIR_DIVE_LIFT.get());
        }

        endSlide(player);
        // El dash despega de la pared (por ejemplo, zambullida desde ella), también si estaba agarrado
        WallRunController.stop(player);
        ClimbController.release(player);
        WallSlideController.stop(player);
        player.setDeltaMovement(direction.x * speed, lift, direction.z * speed);
        DASH.start(ticks, Config.dashCooldownTicks());
        // La zambullida termina con una voltereta al tocar el suelo (updateDiveLanding)
        diving = move == Move.AIR_DIVE;
        perform(player, move);
    }

    // Esquivar (E), según la dirección que se pulse: delante = zancada, lado = rodar, atrás = deslizarse hacia atrás,
    // nada = saltito atrás. En el aire, lo mismo (una vez por salto), salvo si va cayendo con el suelo ya encima: entonces
    // E es la voltereta de aterrizaje, que además quita daño
    private static void tryDodge(Minecraft mc, LocalPlayer player) {
        if (!DODGE.isReady(ticks) || dodgeDirection != null || !canMove(player)) {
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
        Vec3 forward = forward(player);
        Vec3 left = left(player);
        Vec3 input = forward.scale(forwardInput).add(left.scale(leftInput));
        boolean sideways = Math.abs(leftInput) > INPUT_THRESHOLD && Math.abs(forwardInput) < INPUT_THRESHOLD;

        Move move;
        Vec3 direction;
        if (sideways) {
            move = leftInput > 0 ? Move.DODGE_LEFT : Move.DODGE_RIGHT;
            direction = input.normalize();
        } else if (forwardInput < -INPUT_THRESHOLD) {
            move = Move.DODGE_BACK;
            direction = input.normalize();
        } else if (forwardInput > INPUT_THRESHOLD) {
            move = Move.DODGE_FORWARD;
            direction = input.normalize();
        } else {
            move = Move.BACKSTEP;
            direction = forward.scale(-1.0);
        }
        boolean backstep = move == Move.BACKSTEP;
        dodgeDirection = direction;
        dodgeStartedAt = ticks;
        dodgeLength = backstep ? BACKSTEP_TICKS : DODGE_TICKS;
        dodgeSpeed = Config.DODGE_SPEED.get() * (backstep ? BACKSTEP_SPEED_FACTOR : 1.0);

        // Baja el escudo (o deja de comer, de tensar el arco...) y corta lo que estuviera haciendo
        if (player.isUsingItem() && mc.gameMode != null) {
            mc.gameMode.releaseUsingItem(player);
        }
        handspringDirection = null;
        endSlide(player);
        Vec3 motion = player.getDeltaMovement();
        double vertical;
        if (inAir) {
            // En el aire frena la caída un instante (una pequeña "flotada"); el saltito atrás sube algo más
            vertical = Math.max(motion.y, backstep ? AIR_DODGE_LIFT * 1.5 : AIR_DODGE_LIFT);
        } else {
            vertical = backstep ? BACKSTEP_HOP : motion.y;
        }
        player.setDeltaMovement(direction.x * dodgeSpeed, vertical, direction.z * dodgeSpeed);
        DODGE.start(ticks, Config.dodgeCooldownTicks());
        perform(player, move);
    }

    // Mientras dura el esquive, mantiene la velocidad (el rozamiento del suelo lo pararía en un par de ticks), frenándola un
    // poco cada tick. Se corta si choca con una pared
    private static void updateDodge(LocalPlayer player) {
        if (dodgeDirection == null) {
            return;
        }
        long elapsed = ticks - dodgeStartedAt;
        if (elapsed >= dodgeLength || player.horizontalCollision || !canMove(player)) {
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
        breakfallPending = true;
        breakfallPressedAt = ticks;
        DODGE.start(ticks, Config.dodgeCooldownTicks());
        PacketDistributor.sendToServer(new MovePayload(Move.BREAKFALL.ordinal()));
        return true;
    }

    private static void updateBreakfall(LocalPlayer player) {
        if (!breakfallPending) {
            return;
        }
        if (player.onGround()) {
            breakfallPending = false;
            MoveAnimator.play(player, Move.BREAKFALL);
            // La misma vuelta de cámara que la voltereta de la zambullida (el sonido lo pone el servidor al reducir el daño)
            rollCameraStartedAt = ticks;
        } else if (ticks - breakfallPressedAt > BREAKFALL_GIVE_UP_TICKS || player.isInWater() || !canMove(player)) {
            // Cayó al agua, se agarró a una escalera... ya no hay aterrizaje que amortiguar
            breakfallPending = false;
        }
    }

    // Deslizarse: al pulsar agacharse mientras corre por el suelo. Sale con la velocidad que llevaba (o la del config, si es
    // mayor) en la dirección en la que iba
    private static void trySlide(LocalPlayer player) {
        if (!Config.SLIDE.get() || slideDirection != null || dodgeDirection != null || ticks < slideReadyAt || !canMove(player)
                || !player.onGround() || !(wasSprinting || player.isSprinting())) {
            return;
        }
        Vec3 motion = player.getDeltaMovement();
        Vec3 horizontal = new Vec3(motion.x, 0.0, motion.z);
        slideDirection = horizontal.lengthSqr() > 1.0E-4 ? horizontal.normalize() : forward(player);
        slideSpeed = Math.max(Config.SLIDE_SPEED.get(), horizontal.length());
        slideStartedAt = ticks;
        handspringDirection = null;
        // Encoge al jugador para que quepa por huecos de 1 bloque mientras se desliza (el servidor hace lo mismo al recibir SLIDE)
        PlayerStates.setSliding(player, true);
        player.setDeltaMovement(slideDirection.x * slideSpeed, motion.y, slideDirection.z * slideSpeed);
        perform(player, Move.SLIDE);
    }

    // Mientras se desliza: mantiene la velocidad frenándola poco a poco. Termina al soltar la tecla, chocar, quedarse sin
    // velocidad o separarse del suelo (si salta, conserva el impulso: salto deslizando)
    private static void updateSlide(LocalPlayer player) {
        if (slideDirection == null) {
            return;
        }
        long elapsed = ticks - slideStartedAt;
        slideSpeed *= SLIDE_DECAY;
        Minecraft mc = Minecraft.getInstance();
        if (elapsed >= Config.toTicks(Config.SLIDE_MAX_SECONDS.get()) || !isDown(SLIDE_KEY, mc.options.keyShift)
                || slideSpeed < SLIDE_MIN_SPEED || player.horizontalCollision || !player.onGround() || !canMove(player)) {
            endSlide(player);
            return;
        }
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(slideDirection.x * slideSpeed, motion.y, slideDirection.z * slideSpeed);
    }

    private static void endSlide(LocalPlayer player) {
        if (slideDirection == null) {
            return;
        }
        slideDirection = null;
        slideReadyAt = ticks + Config.toTicks(Config.SLIDE_COOLDOWN_SECONDS.get());
        // Vuelve a su tamaño (si se ha quedado bajo un hueco, gateando) y avisa al servidor y a los demás
        PlayerStates.setSliding(player, false);
        perform(player, Move.SLIDE_END);
    }

    // Mientras dura la voltereta hacia atrás, mantiene al jugador deslizándose por el suelo (el rozamiento del suelo lo
    // pararía en un par de ticks): primero despacio mientras gira, y al apoyar las manos un empujón fuerte que se va frenando.
    // Se corta si choca con una pared o deja de poder moverse (agua, escalera...)
    private static void updateHandspring(LocalPlayer player) {
        if (handspringDirection == null) {
            return;
        }
        long elapsed = ticks - handspringStartedAt;
        if (elapsed >= HANDSPRING_END_TICK || player.horizontalCollision || !canMove(player)) {
            handspringDirection = null;
            return;
        }
        double speed = elapsed < HANDS_DOWN_TICK ? Config.HANDSPRING_SPEED.get()
                : Config.HANDSPRING_PUSH.get() * Math.pow(HANDSPRING_PUSH_DECAY, elapsed - HANDS_DOWN_TICK);
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(handspringDirection.x * speed, motion.y, handspringDirection.z * speed);
    }

    // Hacia dónde mira (en horizontal) y hacia su izquierda
    static Vec3 forward(LocalPlayer player) {
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
    }

    static Vec3 left(LocalPlayer player) {
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(Mth.cos(yaw), 0.0, Mth.sin(yaw));
    }

    // ¿Está lo bastante alto para la zambullida? Debajo de los pies no hay nada sólido en "airDiveMinHeight" bloques (4). El agua no
    // cuenta como sólido: tirarse de cabeza a un lago desde lo alto también vale
    private static boolean isHighEnoughToDive(LocalPlayer player) {
        Vec3 start = player.position();
        Vec3 end = start.add(0.0, -Config.AIR_DIVE_MIN_HEIGHT.get(), 0.0);
        HitResult hit = player.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.MISS;
    }

    // Hay precipicio si, a 1,5 y a 3 bloques por delante, debajo hay al menos "cliffDiveHeight" bloques sin nada sólido.
    // El agua no cuenta como sólido: tirarse de cabeza a un lago desde lo alto también es un clavado
    private static boolean isCliffAhead(LocalPlayer player, Vec3 direction) {
        int height = Config.CLIFF_DIVE_HEIGHT.get();
        for (double distance : CLIFF_PROBES) {
            Vec3 start = player.position().add(direction.scale(distance));
            Vec3 end = start.add(0.0, -height, 0.0);
            HitResult hit = player.level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (hit.getType() != HitResult.Type.MISS) {
                return false;
            }
        }
        return true;
    }

    // Anima a tu personaje y avisa al servidor
    static void perform(LocalPlayer player, Move move) {
        MoveAnimator.play(player, move);
        PacketDistributor.sendToServer(new MovePayload(move.ordinal()));
    }

    // Al terminar de correr por la pared se recupera el doble salto
    static void restoreDoubleJump() {
        doubleJumpUsed = false;
    }

    // Al caerse de la pared escalando se pierde
    static void consumeDoubleJump() {
        doubleJumpUsed = true;
    }

    // Para el HUD
    public static long now() {
        return ticks;
    }

    public static Cooldown dashCooldown() {
        return DASH;
    }

    public static Cooldown dodgeCooldown() {
        return DODGE;
    }
}
