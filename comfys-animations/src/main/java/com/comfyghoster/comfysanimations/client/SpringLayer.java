package com.comfyghoster.comfysanimations.client;

import java.util.HashMap;
import java.util.Map;

import org.jetbrains.annotations.NotNull;

import com.comfyghoster.comfysanimations.ComfysAnimations;
import com.comfyghoster.comfysanimations.Config;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// EL MUELLE DE TODAS LAS ANIMACIONES. Una capa de Player Animator por ENCIMA de las demás (las de Combat, Movements, Tales, Companions...
// y la pose normal de Minecraft): recibe la postura final ya mezclada de todas y hace que cada parte del cuerpo la SIGA con un resorte
// amortiguado, en vez de ponerse en ella de golpe:
//  - las animaciones quedan CONECTADAS: al cambiar de una a otra (o cortarse una) el cuerpo viaja hasta la nueva pose, nunca salta
//  - con REBOTE: el resorte pasa un poco de largo y vuelve (como un muñeco con peso), más en los brazos, menos en las piernas (que deben
//    pisar donde toca)
// Y el MOVIMIENTO SECUNDARIO (la inercia del cuerpo): al acelerar se echa adelante, al frenar atrás, al girar se ladea; al aterrizar se
// hunde y rebota; al recibir un golpe da una sacudida. Son empujones a los resortes, así que también acaban con su rebote.
// Por debajo de las capas de primera persona (5000) y del contacto con paredes (4500): esas deben quedar exactas.
public final class SpringLayer implements IAnimation {
    private static final ResourceLocation LAYER_ID = ResourceLocation.fromNamespaceAndPath(ComfysAnimations.MODID, "spring");
    private static final int LAYER_PRIORITY = 4400;
    // Paso máximo de la integración (segundos): con pasos más largos el resorte se vuelve inestable
    private static final float SUBSTEP = 1.0f / 240.0f;
    // Si entre dos fotogramas pasa más de esto (pausa, el jugador fuera de la vista), el resorte se coloca directamente
    private static final float RESET_GAP = 0.25f;
    // Un salto del objetivo mayor que esto (radianes) en un fotograma es un "cambio de vuelta" (de 360 a 0 grados) o un teletransporte de
    // pose: se coloca sin viajar, si no el cuerpo daría una vuelta entera
    private static final float SNAP_ANGLE = 2.6f;

    // Rigidez (frecuencia, rad/s) y amortiguación (1 = sin rebote) de cada tipo de parte
    private record Tune(float omega, float zeta) {
    }

    private static final Tune ARM = new Tune(24.0f, 0.42f);
    private static final Tune LEG = new Tune(36.0f, 0.62f);
    private static final Tune BODY = new Tune(20.0f, 0.45f);
    private static final Tune BODY_POS = new Tune(22.0f, 0.38f);
    private static final Tune HEAD = new Tune(32.0f, 0.6f);
    private static final Tune BEND = new Tune(26.0f, 0.45f);
    // DANDO UN GOLPE los muelles van mucho más firmes: un golpe rápido dura 4-6 ticks y con los de siempre el brazo tardaba 2 en llegar a la
    // pose; encadenando deprisa, el siguiente lo cambiaba de rumbo antes y el golpe casi no se veía. Al acabar vuelve el rebote de siempre
    private static final float STRIKE_OMEGA = 2.2f;
    private static final float STRIKE_ZETA = 0.75f;
    private static final float GRIP_OMEGA = 3.0f;
    // Más de esto (bloques) en un tick es un teletransporte
    private static final double MAX_STEP = 4.0;
    // Doblez mínimo de las rodillas en el aire (radianes, unos 24°)
    private static final float AIR_KNEE = 0.42f;

    // Un resorte de tres ejes
    private static final class Spring {
        final float[] x = new float[3];
        final float[] v = new float[3];
        long last;
        boolean ready;
        Vec3f out;
    }

    private final AbstractClientPlayer player;
    private final Map<String, Spring> springs = new HashMap<>();
    // Empujones pendientes (velocidad que se suma al resorte la próxima vez que se mire): giro del cuerpo y altura del cuerpo
    private final float[] bodyKick = new float[3];
    private float bodyDrop;
    private final float[] armKick = new float[3];
    // Para el movimiento secundario (por tick)
    private Vec3 lastVel = Vec3.ZERO;
    // Dónde estaba en el tick anterior. Player Animator llama a tick() al PRINCIPIO del tick del jugador, cuando getX() y xo valen lo mismo:
    // la velocidad hay que sacarla comparando con lo apuntado aquí
    private Vec3 lastPos = Vec3.ZERO;
    private int lastTick = Integer.MIN_VALUE;
    private boolean velKnown;
    private boolean wasOnGround = true;
    private float fallSpeed;
    private int lastHurt;
    // ¿Está dando un golpe de Comfy's Combat? (se mira en cada fotograma)
    private boolean striking;

    // Contra el VIENTO fuerte (Comfy's Atmosphere) el cuerpo se inclina: cabeceo y ladeo (radianes)
    private static final float WIND_FROM = 6.0f;
    // (como mucho, unos 3 grados: con 10 parecía que se caía)
    private static final float WIND_LEAN = 0.0066f;
    private final org.joml.Vector3f air = new org.joml.Vector3f();
    private float windPitch;
    private float windRoll;

    private SpringLayer(AbstractClientPlayer player) {
        this.player = player;
    }

    public static void registerLayer() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, LAYER_PRIORITY, SpringLayer::new);
    }

    @Override
    public boolean isActive() {
        return Config.SPEC.isLoaded() && Config.SPRING_MOTION.get() && !player.isSpectator() && !player.isSleeping();
    }

    // Cada tick: la inercia del cuerpo (aceleración, aterrizaje, golpes) se convierte en empujones a los resortes
    @Override
    public void tick() {
        leanIntoWind();
        Vec3 pos = player.position();
        Vec3 vel = pos.subtract(lastPos);
        boolean follows = player.tickCount - lastTick == 1;
        lastPos = pos;
        lastTick = player.tickCount;
        // (apagado, ticks saltados o un teletransporte: no se sabe a qué velocidad iba, así que ningún empujón)
        if (!isActive() || !Config.SECONDARY_MOTION.get() || !follows || vel.lengthSqr() > MAX_STEP * MAX_STEP) {
            velKnown = false;
            fallSpeed = 0.0f;
            wasOnGround = player.onGround();
            return;
        }
        Vec3 acc = velKnown ? vel.subtract(lastVel) : Vec3.ZERO;
        velKnown = true;
        lastVel = vel;
        // Aceleración en los ejes del cuerpo (delante y a la izquierda)
        float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yaw);
        double fz = Mth.cos(yaw);
        float fwd = (float) (acc.x * fx + acc.z * fz);
        float side = (float) (acc.x * fz - acc.z * fx);
        boolean ground = player.onGround();
        if (ground && !player.isPassenger() && !player.isFallFlying() && !player.isSwimming()) {
            // Arrancar: el cuerpo se queda atrás (se echa hacia atrás un instante y luego adelante); frenar: se va hacia delante
            bodyKick[0] += Mth.clamp(fwd * 9.0f, -1.6f, 1.6f);
            bodyKick[2] += Mth.clamp(side * 8.0f, -1.2f, 1.2f);
            armKick[0] += Mth.clamp(fwd * 14.0f, -2.5f, 2.5f);
        }
        // Aterrizar: se hunde según lo rápido que caía y rebota
        if (!ground) {
            fallSpeed = (float) Math.max(0.0, -vel.y);
        } else if (!wasOnGround && fallSpeed > 0.25f && !player.isPassenger()) {
            float k = Math.min(fallSpeed, 1.6f);
            bodyDrop -= 1.6f * k;
            bodyKick[0] += 2.2f * k;
            armKick[0] -= 4.0f * k;
            fallSpeed = 0.0f;
        }
        wasOnGround = ground;
        // Golpe recibido: sacudida hacia atrás
        if (player.hurtTime > 0 && player.hurtTime == player.hurtDuration && player.tickCount != lastHurt) {
            lastHurt = player.tickCount;
            bodyKick[0] -= 3.5f;
            bodyDrop -= 0.6f;
            armKick[0] += 5.0f;
        }
    }

    private void leanIntoWind() {
        float pitch = 0.0f;
        float roll = 0.0f;
        if (isActive() && Config.SECONDARY_MOTION.get() && player.onGround() && !player.isPassenger() && !player.isVisuallyCrawling() && !player.isCrouching()) {
            com.comfyghoster.comfyscore.api.client.WorldWind.at(player.getX(), player.getY() + 1.0, player.getZ(), air);
            float speed = air.length();
            if (speed > WIND_FROM) {
                float yaw = player.yBodyRot * Mth.DEG_TO_RAD;
                float k = WIND_LEAN * Math.min(speed - WIND_FROM, 8.0f) / speed;
                // (de cara, hacia delante; de espaldas, hacia atrás; de lado, hacia donde viene)
                pitch = (air.x * -Mth.sin(yaw) + air.z * Mth.cos(yaw)) * k;
                roll = -(air.x * -Mth.cos(yaw) + air.z * -Mth.sin(yaw)) * k;
            }
        }
        windPitch += (pitch - windPitch) * 0.12f;
        windRoll += (roll - windRoll) * 0.12f;
    }

    @Override
    public void setupAnim(float tickDelta) {
        striking = CombatBridge.isMidStrike(player);
    }

    @Override
    public @NotNull Vec3f get3DTransform(@NotNull String modelName, @NotNull TransformType type, float tickDelta, @NotNull Vec3f value0) {
        Tune tune = tuneOf(modelName, type);
        if (tune == null) {
            return value0;
        }
        String key = modelName + type.ordinal();
        Spring s = springs.computeIfAbsent(key, k -> new Spring());
        long now = System.nanoTime();
        float[] target = { value0.getX(), value0.getY(), value0.getZ() };
        // (las dobleces de bendy-lib van como (eje, ángulo, 0): solo el ángulo lleva muelle; el eje se copia)
        boolean bend = type == TransformType.BEND;
        // En el aire (saltando o cayendo), las rodillas SIEMPRE un poco dobladas, sea cual sea la animación; el muelle lo
        // hace entrar y salir suave
        if (bend && (modelName.equals("rightLeg") || modelName.equals("leftLeg")) && airborne()) {
            target[1] = Math.max(target[1], AIR_KNEE);
        }
        if (type == TransformType.ROTATION && modelName.equals("body")) {
            target[0] += windPitch;
            target[2] += windRoll;
        }
        // (una pose rota de otro mod: que no se quede dentro del muelle para siempre)
        if (!finite(target)) {
            s.ready = false;
            return value0;
        }
        float dt = (now - s.last) / 1.0e9f;
        if (!s.ready || dt > RESET_GAP || dt < 0.0f || !finite(s.x) || !finite(s.v)) {
            // (los empujones que se juntaron mientras no se le veía ya no cuentan: saldrían todos de golpe)
            dropKicks(modelName, type);
            for (int i = 0; i < 3; i++) {
                s.x[i] = target[i];
                s.v[i] = 0.0f;
            }
            s.ready = true;
            s.last = now;
            s.out = value0;
            return value0;
        }
        // Varias llamadas en el mismo fotograma (sombras, otra pasada): la misma respuesta
        if (dt < 0.002f && s.out != null) {
            return bend ? new Vec3f(value0.getX(), s.out.getY(), value0.getZ()) : s.out;
        }
        s.last = now;
        applyKicks(modelName, type, s);
        float bounce = Config.SPRING_BOUNCE.get().floatValue();
        // Más rebote = menos amortiguación (y algo más blando)
        float zeta = Mth.clamp(tune.zeta() * (1.6f - 0.6f * bounce), 0.18f, 1.0f);
        float omega = tune.omega() * (1.1f - 0.1f * bounce);
        if (striking) {
            zeta = Math.max(zeta, STRIKE_ZETA);
            omega *= STRIKE_OMEGA;
        } else if (modelName.endsWith("Arm") && HandReach.grip(player, modelName.equals("rightArm")) > 0.5f) {
            // (agarrando algo, la mano va pegada a ello: sin rebote y sin quedarse atrás)
            zeta = 1.0f;
            omega *= GRIP_OMEGA;
        }
        for (int i = 0; i < 3; i++) {
            if (bend && i != 1) {
                s.x[i] = target[i];
                s.v[i] = 0.0f;
                continue;
            }
            if (Math.abs(target[i] - s.x[i]) > SNAP_ANGLE && type != TransformType.POSITION) {
                s.x[i] = target[i];
                s.v[i] = 0.0f;
                continue;
            }
            float left = Math.min(dt, 0.1f);
            while (left > 0.0f) {
                float h = Math.min(SUBSTEP, left);
                float a = omega * omega * (target[i] - s.x[i]) - 2.0f * zeta * omega * s.v[i];
                s.v[i] += a * h;
                s.x[i] += s.v[i] * h;
                left -= h;
            }
        }
        s.out = new Vec3f(s.x[0], s.x[1], s.x[2]);
        return s.out;
    }

    // ¿Está en el aire por un salto o una caída? (no montado, nadando, planeando, trepando ni volando en creativo)
    private boolean airborne() {
        return !player.onGround() && !player.isPassenger() && !player.isInWater() && !player.isSwimming() && !player.isFallFlying()
                && !player.onClimbable() && !player.getAbilities().flying && !player.isSleeping() && player.isAlive();
    }

    private static boolean finite(float[] a) {
        return Float.isFinite(a[0]) && Float.isFinite(a[1]) && Float.isFinite(a[2]);
    }

    // Olvida los empujones pendientes de esa parte
    private void dropKicks(String modelName, TransformType type) {
        if (modelName.equals("body") && type == TransformType.ROTATION) {
            java.util.Arrays.fill(bodyKick, 0.0f);
        } else if (modelName.equals("body") && type == TransformType.POSITION) {
            bodyDrop = 0.0f;
        } else if (type == TransformType.ROTATION && modelName.endsWith("Arm")) {
            armKick[0] = 0.0f;
        }
    }

    // Los empujones del movimiento secundario se suman a la velocidad del resorte que toca (una sola vez)
    private void applyKicks(String modelName, TransformType type, Spring s) {
        if (modelName.equals("body") && type == TransformType.ROTATION) {
            for (int i = 0; i < 3; i++) {
                s.v[i] += bodyKick[i];
                bodyKick[i] = 0.0f;
            }
        } else if (modelName.equals("body") && type == TransformType.POSITION) {
            s.v[1] += bodyDrop;
            bodyDrop = 0.0f;
        } else if (type == TransformType.ROTATION && (modelName.equals("rightArm") || modelName.equals("leftArm"))) {
            // (cada brazo recibe la mitad; el primero que se mira no se lo lleva todo)
            boolean right = modelName.equals("rightArm");
            s.v[0] += armKick[0] * 0.5f;
            if (!right) {
                armKick[0] = 0.0f;
            }
        }
    }

    private static Tune tuneOf(String modelName, TransformType type) {
        switch (modelName) {
            case "rightArm", "leftArm" -> {
                return type == TransformType.ROTATION ? ARM : type == TransformType.BEND ? BEND : null;
            }
            case "rightLeg", "leftLeg" -> {
                return type == TransformType.ROTATION ? LEG : type == TransformType.BEND ? BEND : null;
            }
            case "body" -> {
                return type == TransformType.ROTATION ? BODY : type == TransformType.POSITION ? BODY_POS : null;
            }
            case "torso" -> {
                return type == TransformType.BEND ? BEND : null;
            }
            case "head" -> {
                return type == TransformType.ROTATION ? HEAD : null;
            }
            default -> {
                return null;
            }
        }
    }
}
