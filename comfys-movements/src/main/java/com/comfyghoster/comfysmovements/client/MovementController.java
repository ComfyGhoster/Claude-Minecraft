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
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// El corazón del mod en el cliente: lee las teclas y reparte el trabajo entre las habilidades (DashMove, DodgeMove, SlideMove,
// DoubleJumpMove, CrawlMove, ObstacleMoves; las paredes en WallRunController, WallSlideController y ClimbController; nadar en
// SwimController; los saltos normales en JumpController; la cámara en MoveCamera y el aturdimiento en StunState).
// Para añadir un movimiento nuevo: una clase para él y una llamada desde onClientTick.
// En Minecraft el movimiento del jugador lo calcula su propio ordenador y el servidor lo acepta, así que el impulso se aplica
// aquí (por eso se siente instantáneo, sin esperar al servidor). Luego se avisa al servidor para el sonido, las partículas
// y para que los demás jugadores vean la animación.
@EventBusSubscriber(modid = ComfysMovements.MODID, value = Dist.CLIENT)
public final class MovementController {
    private static final String CATEGORY = "key.categories." + ComfysMovements.MODID;

    // Todas se cambian en Opciones > Controles, categoría "Comfy's Movements"
    // Q = dash. A propósito, aunque Minecraft use Q (tirar) y E (inventario): dan más movilidad; quien quiera las cambia en Controles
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
    // Deslizarse pared abajo: vacía = clic derecho (usar objeto)
    public static final KeyMapping WALL_SLIDE_KEY = new KeyMapping("key." + ComfysMovements.MODID + ".wall_slide",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY);
    // V = gatear (tumbarse; cabe por huecos de 1 bloque)
    public static final KeyMapping CRAWL_KEY = new KeyMapping("key." + ComfysMovements.MODID + ".crawl",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, CATEGORY);
    // Soltarse de la pared: vacía = la tecla de agacharse (agarrarse es siempre con clic izquierdo, deslizándose)
    public static final KeyMapping CLIMB_DROP_KEY = new KeyMapping("key." + ComfysMovements.MODID + ".climb_drop",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATEGORY);

    // Para considerar que el jugador pulsa hacia un lado/delante (las teclas dan 1 o 0; con mando pueden ser valores intermedios)
    static final float INPUT_THRESHOLD = 0.1f;

    // Reloj propio en ticks (se para con el juego en pausa, igual que los cooldowns)
    private static long ticks;
    static final Cooldown DASH = new Cooldown();
    static final Cooldown DODGE = new Cooldown();
    // Zambullida en curso (esperando a tocar el suelo; ver DashMove). OJO: Comfy's Combat lo lee por reflexión con este nombre y en
    // esta clase: no moverlo ni renombrarlo
    static boolean diving;

    private static LocalPlayer lastPlayer;
    private static boolean wasJumpDown;
    private static boolean wasVanillaJumpDown;
    private static boolean wasSlideDown;
    private static boolean wasSprinting;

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
        CrawlAnimator.tick();
        FastSprint.tick(mc, player);
        FlyMoves.tick(mc, player);
        HungrySprint.tick(mc, player);
        FastRow.tick(mc, player);
        SwimAnimator.tick();
        SwimFx.tick();
        // Al reaparecer tras morir el jugador es un objeto nuevo: se reinicia lo que estaba haciendo (los cooldowns se conservan)
        if (player != lastPlayer) {
            lastPlayer = player;
            resetForNewPlayer(mc);
        }

        DashMove.updateHandspring(player);
        DodgeMove.updateDodge(player);
        DodgeBall.tick(player);
        GroundPound.tick(player);
        ObstacleMoves.updateDoorBash(player);
        SlideMove.updateSlide(player);
        // Antes que la voltereta de aterrizaje: si se pulsó (E), esa tiene prioridad sobre la de la zambullida
        DashMove.updateDiveLanding(player);
        DashMove.updateDiveRoll(player);
        DodgeMove.updateBreakfall(player);
        // Saltos, caídas y aterrizajes normales (después de las volteretas de aterrizaje, que mandan)
        JumpController.tick(player);
        DoubleJumpMove.tickAir(player);

        // La tecla de saltar de Minecraft: agarrado a la pared, salto libre; de cara a un muro con la orilla al alcance, subirse a ella;
        // corriendo o resbalando por la pared, un salto desde ella. En todos los casos no cuenta como doble salto
        boolean vanillaJumpDown = mc.options.keyJump.isDown();
        boolean jumpUsed = vanillaJumpDown && !wasVanillaJumpDown && mc.screen == null
                && (ClimbController.onJumpPressed(player) || WallSlideController.onJumpPressed(player) || ClimbController.tryQuickMantle(player)
                        || WallRunController.onJumpPressed(player) || WallRunController.tryAirWallJump(player));
        wasVanillaJumpDown = vanillaJumpDown;

        // El doble salto se activa al PULSAR la tecla en el aire (no por mantenerla pulsada desde el suelo)
        boolean jumpDown = isDown(DOUBLE_JUMP_KEY, mc.options.keyJump);
        if (jumpDown && !wasJumpDown && mc.screen == null && !jumpUsed && !ClimbController.isClimbing() && !DodgeBall.tryStart(player)) {
            // Con el doble salto ya gastado (o desactivado), Espacio cayendo es la bomba
            boolean noDoubleJump = DoubleJumpMove.isUsed() || !Config.DOUBLE_JUMP.get();
            DoubleJumpMove.tryDoubleJump(player);
            if (noDoubleJump) {
                JumpController.tryCannonball(player);
            }
        }
        wasJumpDown = jumpDown;

        // Nadar: nado rápido con una pulsación de correr, dash con Espacio y salto de delfín (en el agua canMove es siempre falso,
        // así que nada de lo de arriba ni de abajo se mezcla con esto)
        SwimController.tick(mc, player, ticks, jumpUsed);
        WaterPush.tick(player);

        // (agacharse también suelta de la pared: esa pulsación no es un trasero al suelo)
        boolean onWall = MovementsClientApi.isOnWall();
        ClimbController.tick(mc, player, ticks);
        WallSlideController.tick(mc, player);
        WallRunController.tick(mc, player, ticks);

        // El deslizamiento, al pulsar la tecla de agacharse mientras corre; en el aire, el trasero al suelo
        boolean slideDown = isDown(SLIDE_KEY, mc.options.keyShift);
        if (slideDown && !wasSlideDown && mc.screen == null) {
            SlideMove.trySlide(player, wasSprinting);
            if (!onWall) {
                GroundPound.tryStart(player);
            }
        }
        wasSlideDown = slideDown;

        CrawlMove.update(mc, player);
        ObstacleMoves.tryDoorBash(player);
        ObstacleMoves.tryFenceVault(player);

        // consumeClick() devuelve true una vez por cada pulsación
        while (DASH_KEY.consumeClick()) {
            DashMove.tryDash(player);
        }
        while (DODGE_KEY.consumeClick()) {
            DodgeMove.tryDodge(mc, player);
        }
        wasSprinting = player.isSprinting();
    }

    private static void resetForNewPlayer(Minecraft mc) {
        FastSprint.reset();
        FlyMoves.reset();
        FastRow.reset();
        DoubleJumpMove.reset();
        DodgeMove.reset();
        DodgeBall.cancel();
        GroundPound.reset();
        wasJumpDown = isDown(DOUBLE_JUMP_KEY, mc.options.keyJump);
        wasVanillaJumpDown = mc.options.keyJump.isDown();
        wasSlideDown = isDown(SLIDE_KEY, mc.options.keyShift);
        CrawlMove.reset();
        WallRunController.reset();
        ClimbController.reset();
        WallSlideController.reset();
        SwimController.reset();
        wasSprinting = false;
        DashMove.reset();
        SlideMove.reset();
        StunState.reset();
        JumpController.reset();
    }

    // La tecla propia del mod si tiene una puesta; si está vacía, la de Minecraft
    static boolean isDown(KeyMapping own, KeyMapping vanilla) {
        return own.isUnbound() ? vanilla.isDown() : own.isDown();
    }

    // ¿Puede hacer movimientos ahora? (no volando, ni nadando, ni en escaleras, ni montado, ni gateando, ni aturdido...)
    static boolean canMove(LocalPlayer player) {
        return isFree(player) && !GroundPound.isActive();
    }

    // Lo mismo, sin contar el trasero al suelo (él también tiene que saber si algo lo interrumpe)
    static boolean isFree(LocalPlayer player) {
        return ticks > heldUntil && player.isAlive() && !player.isSpectator() && !player.getAbilities().flying && !player.isFallFlying()
                && !player.isPassenger() && !player.isInWater() && !player.isInLava() && !player.onClimbable()
                && !player.isSleeping() && !player.isSwimming() && !PlayerStates.isCrawling(player) && !isStunned() && !isBounceFlipping()
                // Gateando por cualquier otro motivo (en un hueco bajo, o derribado con Comfy's Combat): tampoco
                && !player.isVisuallyCrawling();
    }

    // Aturdido (o en la pirueta del rebote) no se anda ni se salta (mirar alrededor sí)
    @SubscribeEvent
    static void onMovementInput(MovementInputUpdateEvent event) {
        if (event.getEntity() instanceof LocalPlayer local) {
            // En el agua, con el dash listo, Espacio no sube nadando (ver SwimController.filterInput)
            SwimController.filterInput(local, event.getInput());
        }
        if (isStunned() || isBounceFlipping() || GroundPound.isActive()) {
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

    // Hacia dónde mira (en horizontal) y hacia su izquierda
    static Vec3 forward(LocalPlayer player) {
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
    }

    static Vec3 left(LocalPlayer player) {
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(Mth.cos(yaw), 0.0, Mth.sin(yaw));
    }

    // Anima a tu personaje y avisa al servidor
    static void perform(LocalPlayer player, Move move) {
        DodgeBall.onOtherMove(move);
        MoveAnimator.play(player, move);
        PacketDistributor.sendToServer(new MovePayload(move.ordinal()));
    }

    // Sin poder moverse un rato (al caer en una bala de heno), como el aturdimiento de la caída fuerte pero sin cortar nada más
    static void lockFor(LocalPlayer player, int lockTicks) {
        StunState.lockFor(player, lockTicks);
    }

    // ¿Pulsó E cayendo y espera a tocar el suelo para la voltereta de aterrizaje?
    static boolean isBreakfallPending() {
        return DodgeMove.isBreakfallPending();
    }

    // La velocidad del deslizamiento ahora (bloques por tick), para el viento de la pantalla
    static double slideSpeedNow() {
        return SlideMove.speedNow();
    }

    // Al terminar de correr por la pared se recupera el doble salto
    static void restoreDoubleJump() {
        DoubleJumpMove.restore();
    }

    // Al caerse de la pared escalando se pierde
    static void consumeDoubleJump() {
        DoubleJumpMove.consume();
    }

    // =====================================================================================================================================
    // LO QUE USAN OTROS MODS. Comfy's Combat llama a estos métodos POR SU NOMBRE (reflexión): no renombrarlos ni quitarlos. Cada uno
    // pasa a la clase de su habilidad. Para un mod nuevo, mejor MovementsClientApi (la fachada pública documentada)
    // =====================================================================================================================================

    // Caída fuerte (la avisa el servidor): aturdido un momento, sin poder moverse; se corta lo que estuviera haciendo
    public static void startStun(LocalPlayer player) {
        StunState.startStun(player);
    }

    public static boolean isStunned() {
        return StunState.isStunned();
    }

    // ¿En plena pirueta del rebote de Combat? (sin poder moverse hasta que acabe)
    public static boolean isBounceFlipping() {
        return StunState.isBounceFlipping();
    }

    // ¿Hizo un doble salto hace poco y sigue en el aire? (Combat: la patada en picado)
    public static boolean doubleJumpAttackReady() {
        return DoubleJumpMove.attackReady();
    }

    // Combat ya usó ese doble salto para su patada (una por doble salto)
    public static void consumeDoubleJumpAttack() {
        DoubleJumpMove.consumeAttack();
    }

    // Al soltar la patada giratoria saltando hacia atrás, un mortal hacia atrás con un pequeño impulso hacia atrás
    public static void startBackflipFromCombat(double back, double up) {
        DoubleJumpMove.startBackflip(back, up);
    }

    // El rebote de la pisada en diagonal y de los martillazos (devuelve cuántos ticks dura la pirueta; 0 si no se pudo)
    public static int startBounceFlipFromCombat(double back, double up) {
        return DoubleJumpMove.startBounceFlip(back, up);
    }

    // Un esquive perfecto devuelve el esquive al instante (se puede encadenar sin fin si cada pulsación llega justo a tiempo)
    public static void refreshDodge() {
        DodgeMove.refresh();
    }

    // ¿Se está deslizando ahora mismo?
    public static boolean isSliding() {
        return SlideMove.isSliding();
    }

    // Combat corta el deslizamiento para hacer su barrida de patada (la velocidad que llevaba se conserva)
    public static void endSlideForAttack() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            SlideMove.end(player);
        }
    }

    private static long heldUntil = Long.MIN_VALUE / 2;

    // Comfy's Combat, cada tick de un duelo (por reflexión: NO renombrar): nada de esquivar, dash ni ningún otro movimiento; lo que estuviera a medias
    // se corta
    public static void holdForDuel() {
        heldUntil = ticks + 2;
        while (DASH_KEY.consumeClick() || DODGE_KEY.consumeClick()) {
            // (las pulsaciones se tiran: que no salte un esquive al acabar)
        }
        DodgeMove.cancel();
        DodgeBall.cancel();
        DashMove.cancelHandspring();
        DashMove.cancelDive();
    }

    // Combat corta la bola para golpear (la velocidad que llevaba se conserva)
    public static void endBallForAttack() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            DodgeBall.cancel();
            BallAnimator.cut(player);
        }
    }

    // ¿Hizo un dash nadando hace poco? (el siguiente golpe en el agua engancha al enemigo)
    public static boolean swimDashedRecently() {
        return SwimController.dashedRecently();
    }

    public static void consumeSwimDash() {
        SwimController.consumeDash();
    }

    // ¿Hizo un dash en el aire hace poco, en este vuelo? (Combat: con espada, el siguiente clic es el barrido horizontal)
    public static boolean airDashedRecently() {
        return DashMove.airDashedRecently();
    }

    // Combat ya usó ese dash para su barrido (uno por dash)
    public static void consumeAirDash() {
        DashMove.consumeAirDash();
    }

    // ¿Está en el aire tras el mortal hacia atrás? (Combat: el siguiente clic es el giro en horizontal)
    public static boolean isBackflipping() {
        return DoubleJumpMove.isBackflipping();
    }

    public static void consumeBackflip() {
        DoubleJumpMove.consumeBackflip();
    }

    // El reloj de Movements (ticks) y los cooldowns del dash y del esquive (para el HUD y para Combat)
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
