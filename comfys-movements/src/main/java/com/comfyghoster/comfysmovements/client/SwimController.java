package com.comfyghoster.comfysmovements.client;

import com.comfyghoster.comfysmovements.Config;
import com.comfyghoster.comfysmovements.Move;
import com.comfyghoster.comfysmovements.MovePayload;
import com.comfyghoster.comfysmovements.PlayerStates;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

// El nado, en tu ordenador (como MovementController con el resto de movimientos: aquí se mueve al jugador y se avisa al servidor):
// - nado rápido con UNA pulsación de correr, también en la superficie (Minecraft solo deja empezar con la cabeza bajo el agua) y más
//   rápido que el nado rápido normal (swimFastMultiplier)
// - dash con Espacio hacia donde apunta la cámara (arriba y abajo también), con su propio cooldown y su barra (SwimCooldownBar)
// - salto de delfín: el dash apuntando hacia arriba cerca de la superficie te saca del agua disparado, y el cooldown vuelve a estar
//   listo al salir para poder encadenar saltos
// Las animaciones y las estelas están en SwimAnimator y SwimFx
final class SwimController {
    // Para que el dash se convierta en salto de delfín hay que mirar al menos así de hacia arriba (0,5 de componente vertical = 30°)
    private static final double DOLPHIN_MIN_LOOK_Y = 0.5;
    // En el salto de delfín, lo que se queda del empuje horizontal del dash
    private static final double DOLPHIN_FORWARD = 0.8;
    // Velocidad vertical máxima del salto de delfín (bloques por tick), sea cual sea la profundidad
    private static final double DOLPHIN_MAX_UP = 1.6;
    // El agua frena la subida un 20 % cada tick: para salir con la velocidad pedida hay que arrancar con esa MÁS un quinto de lo que
    // falta por subir (la suma de lo que se pierde en cada tick de agua)
    private static final double WATER_DRAG_COMPENSATION = 5.0;
    // Margen de ticks tras empezar un salto de delfín antes de contar que "volvió al agua"
    private static final int DOLPHIN_MIN_TICKS = 6;
    private static final int DOLPHIN_MAX_TICKS = 200;
    // Frenado del agua al nadar rápido (0,9 en horizontal y 0,8 en vertical, con la "ayuda" de Minecraft al mirar arriba o abajo)
    // para calcular cuánto hay que empujar más para ir "swimFastMultiplier" veces más rápido (ver boostFastSwim)
    private static final double HORIZONTAL_FRICTION = 0.9;
    private static final double VERTICAL_DRAG = 0.8;
    private static final double VERTICAL_FOLLOW = 0.06;
    // Nunca más de esto (bloques por tick) en horizontal al nadar rápido, sea cual sea el multiplicador
    private static final double MAX_FAST_SPEED = 0.9;

    // Flotar: los ojos quedan 0,15 bloques sobre el agua; el muelle actúa si están entre 0,6 por debajo y 0,6 por encima de la superficie
    private static final double SURFACE_EYE_OFFSET = 0.15;
    private static final double SURFACE_ZONE_BELOW = 0.6;
    private static final double SURFACE_ZONE_ABOVE = 0.6;
    private static final int SURFACE_DASH_GRACE_TICKS = 12;
    private static long lastDashTick = Long.MIN_VALUE / 2;
    // Para Comfy's Combat (por reflexión): tras un dash en el agua, el siguiente golpe en el agua se engancha al enemigo que alcance
    private static long lastDashMillis = Long.MIN_VALUE / 2;
    private static final long DASH_ATTACK_WINDOW_MILLIS = 1600L;

    // Para Comfy's First Person (por reflexión): cuándo fue el último dash en el agua (milisegundos del sistema), para su animación
    public static long lastDashMillis() {
        return lastDashMillis;
    }

    public static boolean dashedRecently() {
        return System.currentTimeMillis() - lastDashMillis <= DASH_ATTACK_WINDOW_MILLIS;
    }

    public static void consumeDash() {
        lastDashMillis = Long.MIN_VALUE / 2;
    }

    private static final Cooldown DASH = new Cooldown();
    private static boolean wasSprintDown;
    private static boolean wasJumpDown;
    // Pulsó el dash con la tecla de saltar y sigue pulsándola: mientras tanto no cuenta como "subir nadando"
    private static boolean jumpSuppressed;
    private static boolean fastNotified;
    private static boolean dolphinFlight;
    private static boolean dolphinExitReset;
    private static int dolphinTicks;

    private SwimController() {
    }

    // El cooldown del dash del agua (lo lee la barra de cooldown)
    static Cooldown cooldown() {
        return DASH;
    }

    // Al reaparecer (jugador nuevo) se olvida lo que estaba haciendo; el cooldown se conserva
    static void reset() {
        wasSprintDown = false;
        wasJumpDown = false;
        jumpSuppressed = false;
        fastNotified = false;
        dolphinFlight = false;
    }

    // ¿Está nadando y puede hacer movimientos de nado ahora? (en el agua con profundidad, sin volar, ni montar, ni escalar, ni gatear...)
    static boolean canSwim(LocalPlayer player) {
        return player.isAlive() && !player.isSpectator() && !player.getAbilities().flying && !player.isFallFlying()
                && !player.isPassenger() && player.isInWater() && !player.isInLava() && !player.onClimbable() && !player.isSleeping()
                && !player.isAutoSpinAttack() && !PlayerStates.isCrawling(player) && !PlayerStates.isSliding(player)
                && !MovementController.isStunned() && !ClimbController.isClimbing()
                && SwimAnimator.isDeepEnough(player);
    }

    // Para la barra de cooldown: ¿el jugador de este ordenador puede nadar ahora?
    static boolean localCanSwim() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && canSwim(player);
    }

    // Con el dash listo, Espacio no sube nadando (para no pelear con él). Si está cargando, sube como siempre. Lo llama
    // MovementController al leer las teclas (MovementInputUpdateEvent)
    static void filterInput(LocalPlayer player, Input input) {
        if (!Config.SWIM_DASH.get() || !Config.SWIM_DASH_USES_JUMP.get() || player.getAbilities().mayfly || !canSwim(player)) {
            return;
        }
        if (jumpSuppressed || DASH.isReady(MovementController.now())) {
            input.jumping = false;
        }
    }

    // Cada tick, tras mover al jugador (lo llama MovementController). jumpUsed: Espacio ya se usó para otra cosa en este tick
    // (subirse a una orilla...)
    static void tick(Minecraft mc, LocalPlayer player, long ticks, boolean jumpUsed) {
        boolean inWater = player.isInWater();
        boolean screenFree = mc.screen == null;

        updateDolphin(player, ticks, inWater);

        // Nado rápido con una sola pulsación de correr, también en la superficie
        boolean sprintDown = mc.options.keySprint.isDown();
        if (Config.SWIM_SPRINT_ONCE.get() && sprintDown && !wasSprintDown && screenFree && !player.isSwimming() && canSwim(player)
                && player.input.hasForwardImpulse() && (player.getFoodData().getFoodLevel() > 6 || player.getAbilities().mayfly)) {
            player.setSprinting(true);
            player.setSwimming(true);
        }
        wasSprintDown = sprintDown;

        boolean fastNow = player.isSwimming() && inWater;
        // Se corta al agacharse (parar y salir del agua ya lo cortan Minecraft y el chequeo de arriba)
        if (fastNow && player.input.shiftKeyDown && screenFree) {
            player.setSprinting(false);
        }
        if (fastNow) {
            boostFastSwim(player);
        }
        holdSurface(player, ticks);
        // El servidor tiene que saber que nada rápido para que, en la superficie, también cuente como nadando (PlayerStates)
        if (fastNow != fastNotified) {
            fastNotified = fastNow;
            PacketDistributor.sendToServer(new MovePayload((fastNow ? Move.SWIM_FAST_START : Move.SWIM_FAST_END).ordinal()));
        }

        // El dash del agua (se activa al PULSAR, no por mantenerlo): con la tecla del dash (Q), como en tierra; o con Espacio si se eligió
        // así (swimDashWithSpace)
        boolean withSpace = Config.SWIM_DASH_USES_JUMP.get();
        boolean jumpDown = withSpace ? MovementController.isDown(MovementController.DOUBLE_JUMP_KEY, mc.options.keyJump)
                : MovementController.DASH_KEY.isDown();
        if (!jumpDown) {
            jumpSuppressed = false;
        }
        if (jumpDown && !wasJumpDown && screenFree && (!withSpace || !jumpUsed)) {
            tryDash(player, ticks);
        }
        wasJumpDown = jumpDown;
    }

    // Flotar en la superficie: al llegar arriba el jugador se queda con la cabeza justo fuera del agua (respira) y no se hunde solo; quieto,
    // flota. Solo se sumerge si nada rápido (correr) mirando al menos swimDiveAngle grados hacia abajo; si no, nada SOBRE la superficie
    // (también mirando arriba o al frente). Un muelle suave empuja la altura de los ojos hacia la superficie cuando están cerca de ella.
    // Se salta mientras dura un dash (el dash mirando abajo sí sumerge) y el vuelo del salto de delfín
    private static void holdSurface(LocalPlayer player, long ticks) {
        if (!Config.SWIM_SURFACE_FLOAT.get() || dolphinFlight || ticks - lastDashTick < SURFACE_DASH_GRACE_TICKS || !canSwim(player)) {
            return;
        }
        if (player.isSwimming() && player.getXRot() >= Config.SWIM_DIVE_ANGLE.get()) {
            return;
        }
        double surface = surfaceY(player.level(), player.getX(), player.getEyeY(), player.getZ(), 1.0);
        if (Double.isNaN(surface)) {
            return;
        }
        double gap = player.getEyeY() - surface;
        if (gap < -SURFACE_ZONE_BELOW || gap > SURFACE_ZONE_ABOVE) {
            return;
        }
        double vertical = Mth.clamp((SURFACE_EYE_OFFSET - gap) * 0.3, -0.12, 0.12);
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(motion.x, vertical, motion.z);
    }

    // Nada rápido más que Minecraft: tras mover al jugador se le añade un poco de empuje, que el agua frena igual que el resto.
    // La velocidad máxima a la que se llega (empuje / (1 - rozamiento)) crece justo "swimFastMultiplier" veces. Hay que multiplicar la
    // velocidad por (1 + k), con k según el rozamiento: horizontal, v = 0,9 · (v · (1 + k) + empuje), y vertical (que sigue a la
    // cámara con una ayuda de 0,06 por tick), v = 0,8 · (v · (1 + k) · 0,94 + 0,06 · cámara). Si el multiplicador es 1, k vale 0
    private static void boostFastSwim(LocalPlayer player) {
        double multiplier = Config.SWIM_FAST_MULTIPLIER.get();
        if (multiplier <= 1.0001 || !player.input.hasForwardImpulse() || MovementController.isStunned()) {
            return;
        }
        double horizontal = (1.0 - (1.0 - HORIZONTAL_FRICTION) / multiplier) / HORIZONTAL_FRICTION;
        double followed = VERTICAL_DRAG * (1.0 - VERTICAL_FOLLOW);
        double vertical = (1.0 - (1.0 - followed) / multiplier) / followed;
        Vec3 motion = player.getDeltaMovement();
        double x = motion.x * horizontal;
        double z = motion.z * horizontal;
        double speed = Math.sqrt(x * x + z * z);
        if (speed > MAX_FAST_SPEED) {
            x *= MAX_FAST_SPEED / speed;
            z *= MAX_FAST_SPEED / speed;
        }
        player.setDeltaMovement(x, motion.y * vertical, z);
    }

    // El salto de delfín: al SALIR del agua el cooldown del dash queda listo al instante (se puede encadenar con otro salto al
    // volver al agua). Se olvida al volver al agua, al tocar el suelo o con una seguridad por tiempo
    private static void updateDolphin(LocalPlayer player, long ticks, boolean inWater) {
        if (!dolphinFlight) {
            return;
        }
        dolphinTicks++;
        if (!inWater && !dolphinExitReset) {
            dolphinExitReset = true;
            DASH.start(ticks, 0);
        }
        if (!player.isAlive() || player.onGround() || (inWater && dolphinTicks > DOLPHIN_MIN_TICKS) || dolphinTicks > DOLPHIN_MAX_TICKS) {
            dolphinFlight = false;
        }
    }

    private static void tryDash(LocalPlayer player, long ticks) {
        if (!Config.SWIM_DASH.get() || !DASH.isReady(ticks) || !canSwim(player)) {
            return;
        }
        Vec3 look = player.getLookAngle();
        double speed = Config.SWIM_DASH_SPEED.get();
        Vec3 velocity = look.scale(speed);
        boolean dolphin = false;
        double reach = Config.SWIM_DOLPHIN_REACH.get();
        if (Config.SWIM_DOLPHIN.get() && look.y >= DOLPHIN_MIN_LOOK_Y) {
            double surface = surfaceY(player.level(), player.getX(), player.getEyeY(), player.getZ(), reach + 1.0);
            if (!Double.isNaN(surface) && surface - player.getEyeY() <= reach) {
                dolphin = true;
                // Sale del agua con la velocidad pedida: se arranca con más cuanto más profundo, por lo que el agua frena por el camino
                double up = Math.max(look.y * speed, Config.SWIM_DOLPHIN_LAUNCH.get() + Math.max(0.0, surface - player.getY()) / WATER_DRAG_COMPENSATION);
                velocity = new Vec3(look.x * speed * DOLPHIN_FORWARD, Math.min(up, DOLPHIN_MAX_UP), look.z * speed * DOLPHIN_FORWARD);
            }
        }
        player.setDeltaMovement(velocity);
        player.resetFallDistance();
        DASH.start(ticks, Config.swimDashCooldownTicks());
        lastDashTick = ticks;
        lastDashMillis = System.currentTimeMillis();
        // Hasta soltar Espacio no cuenta como "subir nadando"
        jumpSuppressed = true;
        if (dolphin) {
            dolphinFlight = true;
            dolphinExitReset = false;
            dolphinTicks = 0;
        }
        MovementController.perform(player, dolphin ? Move.DOLPHIN_LEAP : Move.SWIM_DASH);
    }

    // La altura (coordenada Y) de la superficie del agua que hay sobre ese punto, mirando hasta "maxUp" bloques hacia arriba (si el
    // punto está ya sobre el agua, la de justo debajo). NaN si no hay superficie al alcance o hay un techo encima
    static double surfaceY(Level level, double x, double y, double z, double maxUp) {
        BlockPos start = BlockPos.containing(x, y, z);
        BlockPos pos = start;
        if (!level.getFluidState(pos).is(FluidTags.WATER)) {
            // Con los ojos fuera del agua (nadando por la superficie): el agua está justo debajo
            pos = start.below();
            if (!level.getFluidState(pos).is(FluidTags.WATER)) {
                return Double.NaN;
            }
            return pos.getY() + level.getFluidState(pos).getHeight(level, pos);
        }
        int steps = (int) Math.ceil(maxUp) + 1;
        for (int i = 0; i < steps; i++) {
            BlockPos above = pos.above();
            FluidState fluid = level.getFluidState(above);
            if (fluid.is(FluidTags.WATER)) {
                pos = above;
                continue;
            }
            // Encima del agua tiene que haber aire (o algo que no choque): un techo no es una superficie por la que salir
            if (!level.getBlockState(above).getCollisionShape(level, above).isEmpty()) {
                return Double.NaN;
            }
            return pos.getY() + level.getFluidState(pos).getHeight(level, pos);
        }
        return Double.NaN;
    }
}
