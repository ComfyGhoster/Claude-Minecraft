package com.comfyghoster.comfyscombat.client;

import java.util.ArrayList;
import java.util.Map;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.comfyghoster.comfyscombat.SpinAction;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// Pone las animaciones del giro en los jugadores (el tuyo y los de los demás) con Player Animator. Solo existe en el cliente
public final class SpinAnimator {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "spin");
    // Por encima de las poses de Better Combat al llevar un arma y de los movimientos de Comfy's Movements (900)
    private static final int LAYER_PRIORITY = 1100;
    private static final int FADE_IN_TICKS = 3;
    private static final int FADE_OUT_TICKS = 4;
    // Cargando: velocidad (bloques por tick) a partir de la cual cuenta como "andando", cuántos ticks seguidos tiene que
    // durar el cambio para pasar de una pose a otra (así no parpadea con pasitos sueltos) y fundido entre ellas
    private static final double WALKING_SPEED = 0.01;
    private static final int SWITCH_TICKS = 3;
    private static final int SWITCH_FADE_TICKS = 4;
    // Fundido del giro en el aire al del suelo, y velocidad (bloques por tick) que corta la pose final
    private static final int LAND_FADE_TICKS = 3;
    private static final double FINISH_WALK_SPEED = 0.1;
    // La vuelta de la cámara en primera persona dura este tanto del giro (0,75 = un 25 % menos)
    private static final float CAMERA_SPEEDUP = 0.75f;

    // Animación puesta en cada jugador. Mientras carga: si está con la variante de andar y cuántos ticks lleva pidiendo cambiar
    // (length = lo que dura la animación: en los giros depende del peso del arma)
    private static final class Active {
        final SpinAction action;
        final int length;
        // (giros) lo que tardan las vueltas; lo que queda hasta "length" es la pose final
        int spinTicks;
        long startTick;
        boolean walking;
        // (moviéndose y, además, corriendo: otra pose de carga)
        boolean running;
        int switchTicks;

        Active(SpinAction action, long startTick, boolean walking, int length) {
            this.action = action;
            this.startTick = startTick;
            this.walking = walking;
            this.length = length;
        }
    }

    private static final Map<AbstractClientPlayer, Active> ACTIVE = ByIdentity.map();
    private static long ticks;

    private SpinAnimator() {
    }

    // Se llama una vez al arrancar: crea la capa de animación para cada jugador que aparezca en el mundo
    public static void registerLayer() {
        // (Con la pausa de impacto por fuera, como los golpes: ver HitStopModifier)
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY,
                player -> new ModifierLayer<>(null, new HitStopModifier(player), new FlurryFirstPerson(player),
                        new FlyingBody(player, () -> isSpinning(player))));
    }

    // La pausa de impacto alarga la animación que tiene puesta (estuvo congelada esos ticks)
    public static void delay(AbstractClientPlayer player, int pauseTicks) {
        Active active = ACTIVE.get(player);
        if (active != null) {
            active.startTick += pauseTicks;
        }
    }

    @SuppressWarnings("unchecked")
    private static ModifierLayer<IAnimation> layerOf(AbstractClientPlayer player) {
        return (ModifierLayer<IAnimation>) PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID);
    }

    // Con el tridente, sus brazos y su asta (y la ola montada, entera); con lo demás, la animación tal cual
    private static KeyframeAnimation forWeapon(AbstractClientPlayer player, SpinAction action, boolean running, KeyframeAnimation animation) {
        boolean left = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
        if (action.isTideRide()) {
            return TideAnimations.ride(action.isGreat(), left);
        }
        return com.comfyghoster.comfyscombat.Weapons.isTridentWeapon(player.getMainHandItem()) ? TideAnimations.spin(action, animation, running, left) : animation;
    }

    // Carga y giros. CHARGE_CANCEL quita la pose de carga
    public static void play(AbstractClientPlayer player, SpinAction action) {
        if (action == SpinAction.CHARGE_CANCEL) {
            stop(player);
            return;
        }
        ModifierLayer<IAnimation> layer = layerOf(player);
        // Al empezar a cargar, la pose de quieto o la de andar según se esté moviendo
        boolean walking = action.isChargeStart() && !action.isChargeUp() && isWalking(player);
        // Los giros, más lentos con armas pesadas (el arma que lleva en la mano: la de los demás jugadores también se ve)
        double slowness = action.isSpin() ? SpinAnimations.slownessOf(player, action) : 1.0;
        boolean running = walking && player.isSprinting();
        KeyframeAnimation animation = forWeapon(player, action, running, walking ? chargeMoveOf(action, running) : SpinAnimations.get(action, slowness));
        if (layer == null || animation == null) {
            return;
        }
        KeyframeAnimationPlayer animationPlayer = new KeyframeAnimationPlayer(animation);
        if (!action.isChargeStart()) {
            // (soltado en pleno salto, con la carga oculta: el giro se ve ya)
            HIDDEN.remove(player);
        }
        if (action.isChargeStart()) {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_IN_TICKS, Ease.OUTQUAD), animationPlayer);
        } else {
            // El giro empieza justo en la pose de carga: sin fundido (un fundido pasaría por ángulos intermedios del giro)
            layer.setAnimation(animationPlayer);
        }
        Active active = new Active(action, ticks, walking, action.isTideRide() ? animation.endTick : SpinAnimations.lengthTicks(action, slowness));
        active.running = running;
        active.spinTicks = action.isSpin() ? action.spinTicks(slowness) : 0;
        ACTIVE.put(player, active);
    }

    // Cuánto gira la cámara (grados de "yaw") en este fotograma por el giro que está haciendo este jugador: lo mismo que su
    // cuerpo, con la misma curva (rápido al empezar y frenando al final) y en el mismo tiempo, así que con armas pesadas también
    // va más despacio. Negativo = hacia la izquierda, que es hacia donde se gira. 0 si no está girando o ya terminó la vuelta
    public static float cameraYawOffset(AbstractClientPlayer player, float partialTick) {
        Active active = ACTIVE.get(player);
        if (active == null || !active.action.isSpin() || HIDDEN.contains(player)) {
            return 0.0f;
        }
        // Las vueltas acaban 2 ticks antes del final de la animación (como en SpinAnimations.spin). La cámara va algo por delante
        // (la vuelta entera en CAMERA_SPEEDUP de ese tiempo y arrancando más fuerte): al mismo ritmo exacto se sentía lenta
        float spinTicks = Math.max(1.0f, active.spinTicks * CAMERA_SPEEDUP);
        float progress = (ticks - active.startTick + partialTick) / spinTicks;
        if (progress <= 0.0f || progress >= 1.0f) {
            return 0.0f;
        }
        float rest = 1.0f - progress;
        float eased = 1.0f - rest * rest * rest;
        return -360.0f * active.action.turns() * eased;
    }

    // Cuánto de la inclinación del cuerpo se lleva la cámara (toda marearía)
    private static final float CAMERA_LEAN = 0.65f;
    private static final float MAX_LEAN = 24.0f;

    // Hacia dónde se inclina la cámara con el cuerpo en los giros: { abajo, a la derecha } en grados, visto desde donde mira ella en este fotograma (ya girada
    // "yawOffset"). El cuerpo no da la vuelta recto, sino ladeado: se lee de su propia animación, así que vale para cualquier giro y arma
    static float[] cameraLean(AbstractClientPlayer player, float yawOffset, float partialTick) {
        Active active = ACTIVE.get(player);
        IAnimation layer = layerOf(player);
        if (active == null || layer == null || yawOffset == 0.0f) {
            return new float[] { 0.0f, 0.0f };
        }
        Vec3f body = layer.get3DTransform("body", TransformType.ROTATION, partialTick, Vec3f.ZERO);
        // (en el modelo: x+ es su izquierda, y+ abajo, z- delante)
        var up = new org.joml.Quaternionf().rotationZYX(body.getZ(), -body.getY(), -body.getX()).transform(new org.joml.Vector3f(0.0f, -1.0f, 0.0f));
        float o = yawOffset * Mth.DEG_TO_RAD;
        float ahead = -up.x * Mth.sin(o) - up.z * Mth.cos(o);
        float right = -up.x * Mth.cos(o) + up.z * Mth.sin(o);
        return new float[] { lean(ahead), lean(right) };
    }

    private static float lean(float amount) {
        return Mth.clamp((float) Math.toDegrees(Math.asin(Mth.clamp(amount, -1.0f, 1.0f))) * CAMERA_LEAN, -MAX_LEAN, MAX_LEAN);
    }

    // (corriendo, solo la espada tiene su propia pose; el hacha y la patada usan la de andar, que deja las piernas libres)
    private static KeyframeAnimation chargeMoveOf(SpinAction action, boolean running) {
        return running && action == SpinAction.CHARGE_START ? SpinAnimations.chargeRun() : action.isKick() ? SpinAnimations.kickChargeWalk() : action.isAxe() ? SpinAnimations.axeChargeWalk() : SpinAnimations.chargeWalk();
    }

    // ¿Se está desplazando? (lo que avanzó en el último tick; vale igual para el jugador propio que para los demás)
    private static boolean isWalking(AbstractClientPlayer player) {
        double dx = player.getX() - player.xo;
        double dz = player.getZ() - player.zo;
        return dx * dx + dz * dz > WALKING_SPEED * WALKING_SPEED;
    }

    // Cargando: pasa de la pose de quieto a la de andar (o al revés) cuando el cambio dura unos ticks, con un fundido suave
    private static void updateChargeVariant(AbstractClientPlayer player, Active active) {
        if (active.action.isChargeUp()) {
            // (la pose de apuntar hacia arriba no tiene variante andando)
            return;
        }
        boolean walking = isWalking(player);
        boolean running = walking && player.isSprinting();
        if (walking == active.walking && running == active.running) {
            active.switchTicks = 0;
            return;
        }
        if (++active.switchTicks < SWITCH_TICKS) {
            return;
        }
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer == null) {
            return;
        }
        active.walking = walking;
        active.running = running;
        active.switchTicks = 0;
        KeyframeAnimation animation = forWeapon(player, active.action, running, walking ? chargeMoveOf(active.action, running) : SpinAnimations.get(active.action));
        layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(SWITCH_FADE_TICKS, Ease.INOUTSINE),
                new KeyframeAnimationPlayer(animation));
    }

    // Cada tick: los giros terminan solos con un fundido; la carga dura hasta que llega su fin (giro o cancelación)
    public static void tick() {
        ticks++;
        for (Map.Entry<AbstractClientPlayer, Active> entry : new ArrayList<>(ACTIVE.entrySet())) {
            AbstractClientPlayer player = entry.getKey();
            Active active = entry.getValue();
            if (player.isRemoved()) {
                ACTIVE.remove(player);
                continue;
            }
            if (HIDDEN.contains(player)) {
                // Oculta durante un esquive o un dash: no se toca la animación (ni se cambia de pose) hasta que termine
                if (!active.action.isChargeStart() && ticks - active.startTick >= active.length) {
                    ACTIVE.remove(player);
                }
                continue;
            }
            if (active.action.isAirSpin() && player.onGround()) {
                active = land(player, active);
            }
            if (active.action.isChargeStart()) {
                updateChargeVariant(player, active);
            } else if (finishInterrupted(player, active)) {
                stop(player);
            } else if (ticks - active.startTick >= active.length - FADE_OUT_TICKS) {
                stop(player);
            }
        }
    }

    // El giro en el aire toca el suelo: sigue por el mismo tick con el giro del suelo (la vuelta es la misma, solo cambia la postura) y acaba en
    // su pose final. El tick sale de la animación, que es la que se congela en las pausas de impacto
    private static Active land(AbstractClientPlayer player, Active active) {
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer == null || !(layer.getAnimation() instanceof KeyframeAnimationPlayer current)) {
            return active;
        }
        SpinAction action = active.action.isGreat() ? SpinAction.GREAT_SPIN : SpinAction.SPIN;
        double slowness = SpinAnimations.slownessOf(player, action);
        layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(LAND_FADE_TICKS, Ease.INOUTSINE),
                new KeyframeAnimationPlayer(forWeapon(player, action, false, SpinAnimations.get(action, slowness)), current.getCurrentTick()));
        Active landed = new Active(action, active.startTick, false, SpinAnimations.lengthTicks(action, slowness));
        landed.spinTicks = action.spinTicks(slowness);
        ACTIVE.put(player, landed);
        return landed;
    }

    // La pose final del giro de espada es un adorno: se deja en cuanto el jugador anda, salta o vuelve a golpear
    private static boolean finishInterrupted(AbstractClientPlayer player, Active active) {
        if (!active.action.isSpin() || active.action.isKick() || ticks - active.startTick < active.spinTicks + 2) {
            return false;
        }
        double dx = player.getX() - player.xo;
        double dz = player.getZ() - player.zo;
        boolean moving = !active.action.isAirSpin() && (!player.onGround() || dx * dx + dz * dz > FINISH_WALK_SPEED * FINISH_WALK_SPEED);
        return moving || player.swinging || FistAnimator.isStriking(player);
    }

    // Ticks que lleva la ráfaga ascendente de este jugador (contando las pausas de impacto), o -1 si no la está haciendo. Lo usa
    // SpinController para el saltito del último tajo
    static int flurryElapsed(AbstractClientPlayer player) {
        Active active = ACTIVE.get(player);
        return active != null && active.action.isFlurry() && !HIDDEN.contains(player) ? (int) (ticks - active.startTick) : -1;
    }

    // (pruebas) Lo que está animando ahora, o null
    static SpinAction currentAction(AbstractClientPlayer player) {
        Active active = ACTIVE.get(player);
        return active == null ? null : active.action;
    }

    // Ticks que lleva el tajazo a la carrera de este jugador (contando las pausas de impacto), o -1 si no lo está haciendo
    static int runSlashElapsed(AbstractClientPlayer player) {
        Active active = ACTIVE.get(player);
        return active != null && active.action.isRunSlash() && !HIDDEN.contains(player) ? (int) (ticks - active.startTick) : -1;
    }

    // La capa de la carga, los giros y la ola de este jugador
    static IAnimation spinLayer(AbstractClientPlayer player) {
        return layerOf(player);
    }

    // ¿Está montado en la ola del tridente?
    static boolean isTideRiding(AbstractClientPlayer player) {
        Active active = ACTIVE.get(player);
        return active != null && active.action.isTideRide();
    }

    static boolean runSlashGreat(AbstractClientPlayer player) {
        Active active = ACTIVE.get(player);
        return active != null && active.action == SpinAction.RUN_GREAT_SLASH;
    }

    static boolean flurryGreat(AbstractClientPlayer player) {
        Active active = ACTIVE.get(player);
        return active != null && active.action == SpinAction.UP_GREAT_FLURRY;
    }

    // La ráfaga ascendente en PRIMERA PERSONA. El encuadre de Comfy's First Person le suma la mirada al brazo de la espada: está bien en los
    // golpes que van hacia donde miras, pero la ráfaga ya va hacia el cielo ella sola y solo sale mirando arriba. Sumándola, el brazo se pasaba
    // de la vertical (por detrás de la cabeza), el primer tajo no se veía y los lados salían al revés. Aquí se le quita antes esa mirada, y el
    // brazo queda donde está en tercera persona: delante de los ojos. Entra al cargar el primer tajo y se va al aterrizar
    private static final class FlurryFirstPerson extends AbstractModifier {
        private final AbstractClientPlayer player;

        FlurryFirstPerson(AbstractClientPlayer player) {
            this.player = player;
        }

        @Override
        public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
            Vec3f value = super.get3DTransform(modelName, type, tickDelta, value0);
            if (type != TransformType.ROTATION || !"rightArm".equals(modelName) || !FirstPersonMode.isFirstPersonPass()) {
                return value;
            }
            Active active = ACTIVE.get(player);
            if (active == null || !active.action.isFlurry()) {
                return value;
            }
            float elapsed = ticks - active.startTick + tickDelta;
            float end = active.length - FADE_OUT_TICKS;
            float weight = Mth.clamp(Math.min(elapsed, (end - elapsed) / 3.0f), 0.0f, 1.0f);
            return new Vec3f(value.getX() - player.getViewXRot(tickDelta) * Mth.DEG_TO_RAD * weight, value.getY(), value.getZ());
        }
    }

    // ¿Está girando (o en la ráfaga, el tajazo...)? Cargar no cuenta
    static boolean isSpinning(AbstractClientPlayer player) {
        Active active = ACTIVE.get(player);
        return active != null && !active.action.isChargeStart();
    }

    // ¿Está cargando o lanzando una patada giratoria (no un giro de espada)? Lo usa FistAnimator.usesLegs
    static boolean isKicking(AbstractClientPlayer player) {
        Active active = ACTIVE.get(player);
        return active != null && active.action.isKick() && !HIDDEN.contains(player);
    }

    // ¿Tiene ahora mismo una animación del giro puesta (contando el fundido de salida)? Lo pregunta la compatibilidad con EMF de Comfy's Core
    public static boolean isAnimating(AbstractClientPlayer player) {
        ModifierLayer<IAnimation> layer = layerOf(player);
        return layer != null && layer.isActive();
    }

    // Jugadores cuya animación del giro está oculta ahora mismo (ver suspend)
    private static final java.util.Set<AbstractClientPlayer> HIDDEN = ByIdentity.set();

    // Oculta (hide = true) o repone (false) la animación de carga SIN cortar la carga. Se usa mientras dura un esquive o un dash de
    // Comfy's Movements: nuestra capa va por encima de la suya (1100 contra 900) y taparía su animación, pero la carga sigue por
    // debajo (el estado se mantiene en ACTIVE). Al terminar el movimiento vuelve la pose de carga con un fundido corto
    public static void suspend(AbstractClientPlayer player, boolean hide) {
        if (hide == HIDDEN.contains(player)) {
            return;
        }
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (hide) {
            HIDDEN.add(player);
            if (layer != null) {
                layer.setAnimation(null);
            }
            return;
        }
        HIDDEN.remove(player);
        Active active = ACTIVE.get(player);
        if (layer != null && active != null && active.action.isChargeStart()) {
            KeyframeAnimation animation = forWeapon(player, active.action, active.running,
                    active.walking ? chargeMoveOf(active.action, active.running) : SpinAnimations.get(active.action));
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_IN_TICKS, Ease.OUTQUAD),
                    new KeyframeAnimationPlayer(animation));
        }
    }

    public static void stop(AbstractClientPlayer player) {
        ACTIVE.remove(player);
        ModifierLayer<IAnimation> layer = layerOf(player);
        if (layer != null && layer.getAnimation() != null) {
            layer.replaceAnimationWithFade(AbstractFadeModifier.standardFadeIn(FADE_OUT_TICKS, Ease.INOUTSINE), null);
        }
    }
}
