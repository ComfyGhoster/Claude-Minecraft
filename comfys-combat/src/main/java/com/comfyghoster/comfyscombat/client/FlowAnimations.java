package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.build;
import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;
import static com.comfyghoster.comfyscombat.client.StanceStrikes.arm;
import static com.comfyghoster.comfyscombat.client.StanceStrikes.leg;
import static com.comfyghoster.comfyscombat.client.StanceStrikes.torso;

import java.util.EnumMap;
import java.util.Map;

import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.AnimationBuilder;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection;
import dev.kosmx.playerAnim.core.util.Ease;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;

// EL ESTILO QUE FLUYE: la pelea a mano SIN guardia (Strike.FLOW_*, combos Combo.FLOW_*). Palmas que salen de la cadera, reveses y talonazos dando
// la vuelta entera, patadas altas y una mariposa en el aire; cada golpe deja el cuerpo listo para el siguiente, como una danza. El boxeo queda
// para la guardia. Todos empiezan y acaban en la misma postura (pies separados, rodillas y codos doblados).
// Signos, como en LegAnimations: brazos y piernas, pitch negativo = adelante; roll positivo en el brazo o la pierna DERECHOS = hacia fuera;
// torso, yaw positivo = girar a la izquierda, pitch positivo = echarse atrás.
// LAS VUELTAS ENTERAS no van en los fotogramas: las suma Turn por fuera del fundido. Así el golpe entra suave desde el anterior (con la vuelta
// dentro, el fundido pasaría por todos los ángulos de golpe)
final class FlowAnimations {
    private static final double ARM_PITCH = -62;
    private static final double ARM_YAW = 16;
    private static final double ELBOW = 62;
    private static final double LEAN = -5;

    private static final Map<Strike, KeyframeAnimation> ANIMATIONS = new EnumMap<>(Strike.class);

    private FlowAnimations() {
    }

    static KeyframeAnimation of(Strike strike) {
        return strike.isFlow() ? ANIMATIONS.computeIfAbsent(strike, s -> build(s.name().toLowerCase(java.util.Locale.ROOT), s.length, false, a -> define(a, s))) : null;
    }

    private static void define(AnimationBuilder a, Strike strike) {
        stance(a, 0, Ease.LINEAR);
        // (inclinación lateral, balanceo, avance del cuerpo y cuánto sigue la cabeza mirando al frente)
        BodyMotion.Spec body;
        switch (strike) {
            // Palma en espiral: la mano se recoge en la cadera con el torso enroscado y sale al frente con una zancada; la otra se abre atrás como
            // un ala
            case FLOW_PALM -> {
                arm(a.rightArm, 1, 18, 22, 20, Ease.INOUTSINE);
                arm(a.rightArm, 3, -98, 26, 0, Ease.OUTCUBIC);
                arm(a.rightArm, 5, -96, 30, 0, Ease.INOUTSINE);
                elbow(a.rightArm, 1, 105, Ease.INOUTSINE);
                elbow(a.rightArm, 3, 4, Ease.OUTCUBIC);
                elbow(a.rightArm, 5, 12, Ease.INOUTSINE);
                arm(a.leftArm, 1, -96, 20, 0, Ease.INOUTSINE);
                arm(a.leftArm, 3, 30, 0, -62, Ease.OUTCUBIC);
                arm(a.leftArm, 5, 38, 0, -70, Ease.INOUTSINE);
                elbow(a.leftArm, 1, 30, Ease.INOUTSINE);
                elbow(a.leftArm, 3, 18, Ease.OUTCUBIC);
                torso(a, 1, -36, 2, -0.14, Ease.INOUTSINE);
                torso(a, 3, 34, -14, -0.19, Ease.OUTCUBIC);
                torso(a, 5, 38, -13, -0.18, Ease.INOUTSINE);
                leg(a.leftLeg, 1, -18, 62, Ease.INOUTSINE);
                leg(a.rightLeg, 1, 10, 48, Ease.INOUTSINE);
                leg(a.leftLeg, 3, -46, 56, Ease.OUTCUBIC);
                leg(a.rightLeg, 3, 30, 10, Ease.OUTCUBIC);
                leg(a.leftLeg, 5, -44, 52, Ease.INOUTSINE);
                leg(a.rightLeg, 5, 28, 14, Ease.INOUTSINE);
                body = new BodyMotion.Spec(0, 0, 0, 5, 0.03, 0.12, 0.2, 0.7, 1);
            }
            // Revés girando: una vuelta entera hacia la derecha con los pies cruzándose, y el puño derecho llega estirado de lado como un látigo
            case FLOW_BACKFIST -> {
                arm(a.rightArm, 2, -58, -52, 0, Ease.INOUTSINE);
                arm(a.rightArm, 5, -20, 10, 76, Ease.OUTCUBIC);
                arm(a.rightArm, 8, -14, 14, 84, Ease.INOUTSINE);
                elbow(a.rightArm, 2, 118, Ease.INOUTSINE);
                elbow(a.rightArm, 5, 4, Ease.OUTCUBIC);
                elbow(a.rightArm, 8, 14, Ease.INOUTSINE);
                arm(a.leftArm, 2, -44, 34, 0, Ease.INOUTSINE);
                arm(a.leftArm, 5, 10, 0, -58, Ease.OUTCUBIC);
                arm(a.leftArm, 8, 6, 0, -48, Ease.INOUTSINE);
                elbow(a.leftArm, 2, 100, Ease.INOUTSINE);
                elbow(a.leftArm, 5, 35, Ease.OUTCUBIC);
                torso(a, 2, 18, -8, -0.16, Ease.INOUTSINE);
                torso(a, 5, 0, 4, -0.08, Ease.OUTCUBIC);
                torso(a, 8, -14, 2, -0.1, Ease.INOUTSINE);
                leg(a.leftLeg, 2, 14, 40, Ease.INOUTSINE);
                leg(a.rightLeg, 2, -26, 58, Ease.INOUTSINE);
                leg(a.leftLeg, 5, -20, 34, Ease.INOUTSINE);
                leg(a.rightLeg, 5, 22, 20, Ease.INOUTSINE);
                leg(a.leftLeg, 8, -16, 44, Ease.INOUTSINE);
                leg(a.rightLeg, 8, 16, 26, Ease.INOUTSINE);
                body = new BodyMotion.Spec(0, 0, 0, -6, 0, 0.08, 0, 0.2, 1);
            }
            // Patada de media luna: la pierna derecha sube por fuera, pasa estirada por delante de la cara y baja por dentro
            case FLOW_CRESCENT -> {
                wings(a, 2, 4, 7, -20, 58);
                key(a.rightArm.pitch, 5, 34, Ease.INOUTSINE);
                torso(a, 2, -24, -4, -0.12, Ease.INOUTSINE);
                torso(a, 4, 12, 16, -0.02, Ease.OUTCUBIC);
                torso(a, 6, 34, 14, -0.04, Ease.INOUTSINE);
                leg(a.rightLeg, 2, -48, 78, Ease.INOUTSINE);
                leg(a.rightLeg, 4, -132, 3, Ease.OUTCUBIC);
                leg(a.rightLeg, 6, -96, 20, Ease.INOUTSINE);
                leg(a.rightLeg, 8, -18, 60, Ease.INOUTSINE);
                key(a.rightLeg.roll, 0, 0, Ease.LINEAR);
                key(a.rightLeg.roll, 2, 30, Ease.INOUTSINE);
                key(a.rightLeg.roll, 4, 4, Ease.OUTCUBIC);
                key(a.rightLeg.roll, 6, -18, Ease.INOUTSINE);
                key(a.rightLeg.roll, strike.length, 0, Ease.INOUTSINE);
                leg(a.leftLeg, 2, -8, 46, Ease.INOUTSINE);
                leg(a.leftLeg, 4, 16, 24, Ease.OUTCUBIC);
                leg(a.leftLeg, 6, 14, 28, Ease.INOUTSINE);
                body = new BodyMotion.Spec(0, 0, 0, -6, 0, 0.06, 0.2, 0.7, 1);
            }
            // Patada lateral: se pone de perfil recogiendo la rodilla y la pierna sale recta de lado, con el cuerpo echado al otro lado
            case FLOW_SIDE_KICK -> {
                arm(a.rightArm, 3, -50, -20, 20, Ease.INOUTSINE);
                arm(a.rightArm, 5, 12, 0, 46, Ease.OUTCUBIC);
                arm(a.rightArm, 8, 8, 0, 40, Ease.INOUTSINE);
                elbow(a.rightArm, 3, 110, Ease.INOUTSINE);
                elbow(a.rightArm, 5, 50, Ease.OUTCUBIC);
                arm(a.leftArm, 3, -70, 40, 0, Ease.INOUTSINE);
                arm(a.leftArm, 5, -58, 34, -18, Ease.OUTCUBIC);
                elbow(a.leftArm, 3, 110, Ease.INOUTSINE);
                elbow(a.leftArm, 5, 100, Ease.OUTCUBIC);
                torso(a, 3, 62, -6, -0.1, Ease.INOUTSINE);
                torso(a, 5, 84, 4, -0.02, Ease.OUTCUBIC);
                torso(a, 8, 80, 4, -0.03, Ease.INOUTSINE);
                leg(a.rightLeg, 3, -72, 96, Ease.INOUTSINE);
                leg(a.rightLeg, 5, -6, 2, Ease.OUTCUBIC);
                leg(a.rightLeg, 7, -10, 8, Ease.LINEAR);
                leg(a.rightLeg, 9, -50, 80, Ease.INOUTSINE);
                key(a.rightLeg.roll, 0, 0, Ease.LINEAR);
                key(a.rightLeg.roll, 3, 26, Ease.INOUTSINE);
                key(a.rightLeg.roll, 5, 92, Ease.OUTCUBIC);
                key(a.rightLeg.roll, 7, 88, Ease.LINEAR);
                key(a.rightLeg.roll, 9, 24, Ease.INOUTSINE);
                key(a.rightLeg.roll, strike.length, 0, Ease.INOUTSINE);
                leg(a.leftLeg, 3, 0, 40, Ease.INOUTSINE);
                leg(a.leftLeg, 5, 4, 16, Ease.OUTCUBIC);
                leg(a.leftLeg, 8, 4, 22, Ease.INOUTSINE);
                body = new BodyMotion.Spec(0, 0, 0, 16, 0, 0.1, 0, 0.9, 1);
            }
            // Talonazo girando: vuelta entera hacia la derecha; la pierna derecha se despliega a mitad y el talón barre a la altura de la cabeza
            case FLOW_HEEL -> {
                wings(a, 3, 7, 10, -46, 72);
                torso(a, 3, 22, -14, -0.2, Ease.INOUTSINE);
                torso(a, 7, 0, 20, 0.0, Ease.OUTCUBIC);
                torso(a, 9, -26, 14, -0.04, Ease.INOUTSINE);
                leg(a.rightLeg, 3, -30, 96, Ease.INOUTSINE);
                leg(a.rightLeg, 5, -86, 40, Ease.INQUAD);
                leg(a.rightLeg, 7, -104, 3, Ease.OUTCUBIC);
                leg(a.rightLeg, 9, -84, 14, Ease.INOUTSINE);
                leg(a.rightLeg, 11, -24, 64, Ease.INOUTSINE);
                leg(a.leftLeg, 3, -14, 64, Ease.INOUTSINE);
                leg(a.leftLeg, 7, 20, 18, Ease.OUTCUBIC);
                leg(a.leftLeg, 9, 14, 26, Ease.INOUTSINE);
                body = new BodyMotion.Spec(0, 0, 0, 8, 0, 0.06, 0, 0.1, 1);
            }
            // La mariposa: se agacha, salta girando con el cuerpo casi tumbado y las piernas abiertas en tijera; la derecha remata al frente
            case FLOW_BUTTERFLY -> {
                wings(a, 3, 8, 11, -110, 82);
                torso(a, 3, -30, -24, -0.34, Ease.INOUTSINE);
                torso(a, 6, 0, -34, 0.34, Ease.OUTQUAD);
                torso(a, 8, 0, 18, 0.36, Ease.INOUTSINE);
                torso(a, 10, 18, 8, 0.14, Ease.INQUAD);
                torso(a, 12, 10, -14, -0.26, Ease.OUTQUAD);
                leg(a.rightLeg, 3, 22, 62, Ease.INOUTSINE);
                leg(a.rightLeg, 6, 48, 46, Ease.INOUTSINE);
                leg(a.rightLeg, 8, -98, 3, Ease.OUTCUBIC);
                leg(a.rightLeg, 10, -74, 16, Ease.INOUTSINE);
                leg(a.rightLeg, 12, 14, 40, Ease.INOUTSINE);
                leg(a.leftLeg, 3, -52, 92, Ease.INOUTSINE);
                leg(a.leftLeg, 6, -88, 30, Ease.OUTQUAD);
                leg(a.leftLeg, 8, 34, 52, Ease.INOUTSINE);
                leg(a.leftLeg, 10, 12, 40, Ease.INOUTSINE);
                leg(a.leftLeg, 12, -48, 84, Ease.OUTQUAD);
                body = new BodyMotion.Spec(0, 0, 0, 10, 0, 0.14, 0, 0.1, 1);
            }
            default -> throw new IllegalArgumentException(strike.name());
        }
        BodyMotion.apply(a, strike, body, 1.0);
        LimbStretch.apply(strike.isFlowKick() ? a.rightLeg : a.rightArm, strike, strike.isFlowKick() ? LimbStretch.LEG_LENGTH : LimbStretch.ARM_LENGTH,
                -LimbStretch.OUT);
        stance(a, strike.length, Ease.INOUTSINE);
    }

    // Los dos brazos en las patadas: se cierran al cargar (tick "load") y se abren como alas al golpear, para el equilibrio
    private static void wings(AnimationBuilder a, int load, int impact, int follow, double lift, double open) {
        for (int side = -1; side <= 1; side += 2) {
            StateCollection arm = side > 0 ? a.rightArm : a.leftArm;
            arm(arm, load, -56, -side * 40, 0, Ease.INOUTSINE);
            arm(arm, impact, lift * (side > 0 ? 0.3 : 1.0), 0, side * open, Ease.OUTCUBIC);
            arm(arm, follow, lift * 0.5, 0, side * open * 0.7, Ease.INOUTSINE);
            elbow(arm, load, 108, Ease.INOUTSINE);
            elbow(arm, impact, 20, Ease.OUTCUBIC);
            elbow(arm, follow, 40, Ease.INOUTSINE);
        }
    }

    private static void elbow(StateCollection arm, int tick, double degrees, Ease ease) {
        // (más doblado, la malla del brazo se deforma en pico)
        key(arm.bend, tick, Math.min(degrees, 96.0) * Taijutsu.ARM_BEND, ease);
    }

    private static void stance(AnimationBuilder a, int tick, Ease ease) {
        arm(a.rightArm, tick, ARM_PITCH + 14, -ARM_YAW, 0, ease);
        arm(a.leftArm, tick, ARM_PITCH - 14, ARM_YAW, 0, ease);
        elbow(a.rightArm, tick, ELBOW + 18, ease);
        elbow(a.leftArm, tick, ELBOW, ease);
        torso(a, tick, 0, LEAN, Taijutsu.HIP, ease);
        leg(a.rightLeg, tick, Taijutsu.BACK_LEG, Taijutsu.BACK_KNEE, ease);
        leg(a.leftLeg, tick, Taijutsu.FRONT_LEG, Taijutsu.KNEE, ease);
    }

    // ---- Las vueltas

    // {empieza, acaba (ticks), vueltas}: negativas = hacia la derecha. null = no gira
    private static int[] turnOf(Strike strike) {
        return switch (strike) {
            case FLOW_BACKFIST -> new int[] { 1, 7, -1 };
            case FLOW_HEEL -> new int[] { 1, 8, -1 };
            case FLOW_BUTTERFLY -> new int[] { 2, 9, 1 };
            default -> null;
        };
    }

    static boolean turns(Strike strike) {
        return turnOf(strike) != null;
    }

    // Lo girado (radianes) en este tick de la animación. Arranca y frena suave; al completar la vuelta vale 0 (es la misma postura)
    static float turnAt(Strike strike, float tick) {
        int[] turn = strike == null ? null : turnOf(strike);
        if (turn == null || tick <= turn[0] || tick >= turn[1]) {
            return 0.0f;
        }
        float p = (tick - turn[0]) / (turn[1] - turn[0]);
        return Mth.TWO_PI * turn[2] * (p * p * (3.0f - 2.0f * p));
    }

    // Suma la vuelta al cuerpo, al compás de la animación (también se para en la pausa de impacto)
    static final class Turn extends AbstractModifier {
        private final AbstractClientPlayer player;

        Turn(AbstractClientPlayer player) {
            this.player = player;
        }

        @Override
        public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
            Vec3f value = super.get3DTransform(modelName, type, tickDelta, value0);
            // En primera persona el cuerpo no da la vuelta: el puño del revés cruza por delante de los ojos, de derecha a izquierda
            if (type == TransformType.ROTATION && "rightArm".equals(modelName) && FirstPersonMode.isFirstPersonPass()
                    && FistAnimator.turningStrike(player) == Strike.FLOW_BACKFIST) {
                float tick = FistAnimator.strikeTick(player) + tickDelta;
                float w = Mth.clamp(Math.min(tick - 2.0f, 9.5f - tick), 0.0f, 1.0f);
                float across = Mth.clamp((tick - 3.0f) / 4.0f, 0.0f, 1.0f);
                float yaw = (float) Math.toRadians(Mth.lerp(across * across * (3.0f - 2.0f * across), 65.0f, -45.0f));
                return new Vec3f(Mth.lerp(w, value.getX(), -1.55f), Mth.lerp(w, value.getY(), yaw), Mth.lerp(w, value.getZ(), 0.0f));
            }
            if (type != TransformType.ROTATION || !"body".equals(modelName)) {
                return value;
            }
            float yaw = turnAt(FistAnimator.turningStrike(player), FistAnimator.strikeTick(player) + tickDelta);
            return yaw == 0.0f ? value : new Vec3f(value.getX(), value.getY() + yaw, value.getZ());
        }
    }
}
