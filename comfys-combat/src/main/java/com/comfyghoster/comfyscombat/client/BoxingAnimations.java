package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.build;
import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;
import static com.comfyghoster.comfyscombat.client.StanceStrikes.arm;
import static com.comfyghoster.comfyscombat.client.StanceStrikes.leg;
import static com.comfyghoster.comfyscombat.client.StanceStrikes.torso;

import java.util.EnumMap;
import java.util.Map;

import com.comfyghoster.comfyscombat.Combo;
import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.AnimationBuilder;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection;
import dev.kosmx.playerAnim.core.util.Ease;

// EL BOXEO: la guardia a puño (clic derecho) y los golpes que se dan cubierto. Compacto y seco, lo contrario del estilo que fluye
// (FlowAnimations): manda el puño, la cadera gira entera detrás de cada golpe, el pie de atrás empuja, la otra mano no se mueve de la barbilla y
// el puño vuelve por donde salió. Todos los golpes empiezan y acaban EXACTAMENTE en la guardia, así encadenan y vuelven a ella sin saltos.
// Signos, como en FlowAnimations; además el yaw del brazo positivo = hacia la derecha: para que un directo vaya recto al frente lleva el mismo
// número que el giro del torso
final class BoxingAnimations {
    // La guardia: de perfil (hombro izquierdo delante), los dos puños a la altura de la barbilla y los codos cerrados
    private static final double TURN = -26;
    private static final double LEAN = -9;
    private static final double DROP = -0.085;
    // Lo más que se dobla un codo o una rodilla: con más, la malla se deforma en pico
    private static final double MAX_BEND = 94;
    static final int BLOCK_LENGTH = 8;
    static final int PARRY_LENGTH = 11;
    // Un vaivén entero de la guardia (ticks)
    private static final int SWAY = 28;

    private static final Map<Strike, KeyframeAnimation> STRIKES = new EnumMap<>(Strike.class);
    private static KeyframeAnimation guard;
    private static KeyframeAnimation block;
    private static KeyframeAnimation parry;

    private BoxingAnimations() {
    }

    // El golpe de un combo de boxeo, o null si no es de boxeo (los mobs y los combos de siempre siguen con los de FistAnimations)
    static KeyframeAnimation of(Strike strike, int combo) {
        Combo c = Combo.byId(combo);
        if (strike != Strike.BODY_SHOT && (c == null || !c.isBoxing())) {
            return null;
        }
        return STRIKES.computeIfAbsent(strike, s -> build("box_" + s.name().toLowerCase(java.util.Locale.ROOT), s.length, false, a -> strike(a, s)));
    }

    // La guardia viva: el peso pasa de un pie a otro, los hombros y la cadera giran un poco y los puños no paran quietos
    static KeyframeAnimation guard() {
        if (guard == null) {
            guard = SpinAnimations.buildLoop("box_guard", SWAY, a -> {
                int q = SWAY / 4;
                for (int i = 0; i <= 4; i++) {
                    // 0 = en medio, 1 = sobre el pie de delante, 2 = en medio, 3 = sobre el de atrás
                    double w = i == 1 ? 1 : i == 3 ? -1 : 0;
                    double dip = i % 2 == 0 ? 0 : 1;
                    int t = i * q;
                    base(a, t, Ease.INOUTSINE, w * 6, w * 2.5, -0.035 * dip, w * 4, dip * 5);
                    key(a.body.roll, t, w * 3.5, Ease.INOUTSINE);
                    key(a.body.x, t, w * 0.035, Ease.INOUTSINE);
                    key(a.body.z, t, -w * 0.03, Ease.INOUTSINE);
                }
            });
        }
        return guard;
    }

    // Parar un golpe: los dos antebrazos se cierran delante de la cara, el golpe los empuja contra el cuerpo y las rodillas ceden
    static KeyframeAnimation block() {
        if (block == null) {
            block = build("box_block", BLOCK_LENGTH, false, a -> {
                base(a, 0, Ease.LINEAR, 0, 0, 0, 0, 0);
                shell(a, 1, -92, 30, 94, Ease.OUTCUBIC);
                shell(a, 2, -72, 34, 94, Ease.OUTCUBIC);
                shell(a, 4, -84, 32, 92, Ease.INOUTSINE);
                torso(a, 1, TURN * 0.5, -18, DROP * 1.5, Ease.OUTCUBIC);
                torso(a, 2, TURN * 0.35, 12, DROP * 2.1, Ease.OUTCUBIC);
                torso(a, 4, TURN * 0.6, 2, DROP * 1.7, Ease.INOUTSINE);
                key(a.body.z, 0, 0, Ease.LINEAR);
                key(a.body.z, 2, 0.16, Ease.OUTCUBIC);
                key(a.body.z, BLOCK_LENGTH, 0, Ease.INOUTSINE);
                leg(a.leftLeg, 2, -42, 74, Ease.OUTCUBIC);
                leg(a.rightLeg, 2, 24, 40, Ease.OUTCUBIC);
                key(a.head.pitch, 2, 16, Ease.OUTCUBIC);
                base(a, BLOCK_LENGTH, Ease.INOUTSINE, 0, 0, 0, 0, 0);
            });
        }
        return block;
    }

    // El parry: la mano de delante aparta el golpe de un manotazo seco hacia fuera, mientras el puño de atrás se carga para la contra
    static KeyframeAnimation parry() {
        if (parry == null) {
            parry = build("box_parry", PARRY_LENGTH, false, a -> {
                base(a, 0, Ease.LINEAR, 0, 0, 0, 0, 0);
                arm(a.leftArm, 2, -112, -62, -22, Ease.OUTCUBIC);
                arm(a.leftArm, 5, -104, -70, -26, Ease.INOUTSINE);
                elbow(a.leftArm, 2, 34, Ease.OUTCUBIC);
                elbow(a.leftArm, 5, 44, Ease.INOUTSINE);
                arm(a.rightArm, 2, -34, -14, 16, Ease.OUTCUBIC);
                arm(a.rightArm, 5, -30, -12, 18, Ease.INOUTSINE);
                elbow(a.rightArm, 2, 128, Ease.OUTCUBIC);
                torso(a, 2, TURN + 44, -6, DROP * 1.5, Ease.OUTCUBIC);
                torso(a, 5, TURN + 36, -8, DROP * 1.6, Ease.INOUTSINE);
                key(a.body.roll, 0, 0, Ease.LINEAR);
                key(a.body.roll, 2, -8, Ease.OUTCUBIC);
                key(a.body.roll, PARRY_LENGTH, 0, Ease.INOUTSINE);
                leg(a.leftLeg, 2, -40, 66, Ease.OUTCUBIC);
                leg(a.rightLeg, 2, 32, 16, Ease.OUTCUBIC);
                key(a.head.yaw, 2, -14, Ease.OUTCUBIC);
                base(a, PARRY_LENGTH, Ease.INOUTSINE, 0, 0, 0, 0, 0);
            });
        }
        return parry;
    }

    private static void strike(AnimationBuilder a, Strike strike) {
        base(a, 0, Ease.LINEAR, 0, 0, 0, 0, 0);
        int end = strike.length;
        boolean right = strike == Strike.CROSS || strike == Strike.RIGHT_HOOK || strike == Strike.UPPERCUT;
        StateCollection fist = right ? a.rightArm : a.leftArm;
        switch (strike) {
            // Jab: corto y rápido, el hombro de delante se mete y el pie de delante da un pasito
            case JAB -> {
                throwFist(fist, 2, -95, -44, 0, 3, Ease.OUTCUBIC);
                throwFist(fist, 4, -96, -30, 0, 78, Ease.INOUTSINE);
                torso(a, 2, -48, -14, -0.15, Ease.OUTCUBIC);
                torso(a, 4, -36, -11, -0.13, Ease.INOUTSINE);
                legs(a, 2, -50, 58, 32, 8);
                lunge(a, 1, 2, end, 0.1);
            }
            // Directo: toda la cadera gira y el pie de atrás empuja y pivota
            case CROSS -> {
                torso(a, 1, TURN - 10, -6, -0.16, Ease.INOUTSINE);
                throwFist(fist, 3, -96, 46, 0, 2, Ease.OUTCUBIC);
                throwFist(fist, 5, -94, 26, 0, 74, Ease.INOUTSINE);
                torso(a, 3, 48, -19, -0.19, Ease.OUTCUBIC);
                torso(a, 5, 18, -14, -0.15, Ease.INOUTSINE);
                legs(a, 3, -54, 66, 36, 10);
                lunge(a, 1, 3, end, 0.14);
            }
            // Gancho: se enrosca y el codo barre alto, a la altura de la mandíbula
            case HOOK -> {
                throwFist(fist, 2, -62, -34, -34, 92, Ease.INOUTSINE);
                throwFist(fist, 4, -92, 30, -14, 86, Ease.OUTCUBIC);
                throwFist(fist, 6, -94, 48, -8, 96, Ease.INOUTSINE);
                torso(a, 2, -56, -10, -0.18, Ease.INOUTSINE);
                torso(a, 4, 24, -10, -0.14, Ease.OUTCUBIC);
                torso(a, 6, 36, -9, -0.14, Ease.INOUTSINE);
                legs(a, 4, -34, 52, 28, 22);
                lunge(a, 2, 4, end, 0.06);
            }
            case RIGHT_HOOK -> {
                throwFist(fist, 1, -62, 30, 34, 92, Ease.INOUTSINE);
                throwFist(fist, 3, -92, -16, 14, 84, Ease.OUTCUBIC);
                throwFist(fist, 4, -94, -30, 10, 94, Ease.INOUTSINE);
                torso(a, 1, TURN - 14, -8, -0.17, Ease.INOUTSINE);
                torso(a, 3, 42, -12, -0.15, Ease.OUTCUBIC);
                torso(a, 4, 50, -12, -0.15, Ease.INOUTSINE);
                legs(a, 3, -46, 60, 34, 12);
                lunge(a, 1, 3, end, 0.08);
            }
            // Uppercut: se hunde doblando las rodillas y sube con todo el cuerpo, el puño por dentro hasta la barbilla
            case UPPERCUT -> {
                throwFist(fist, 2, -6, -6, 8, 96, Ease.INOUTSINE);
                throwFist(fist, 5, -128, 20, 0, 74, Ease.OUTCUBIC);
                throwFist(fist, 7, -144, 22, 0, 66, Ease.INOUTSINE);
                torso(a, 2, TURN - 16, -24, -0.34, Ease.INOUTSINE);
                torso(a, 5, 34, 6, 0.02, Ease.OUTCUBIC);
                torso(a, 7, 38, 9, 0.03, Ease.INOUTSINE);
                legs(a, 2, -58, 98, 16, 62);
                legs(a, 5, -14, 20, 24, 10);
                lunge(a, 2, 5, end, 0.1);
            }
            // Golpe al cuerpo: se agacha de lado y mete el gancho por debajo, a las costillas
            case BODY_SHOT -> {
                throwFist(fist, 2, -14, -30, -18, 100, Ease.INOUTSINE);
                throwFist(fist, 4, -60, 14, -12, 58, Ease.OUTCUBIC);
                throwFist(fist, 6, -66, 24, -10, 68, Ease.INOUTSINE);
                torso(a, 2, -54, -24, -0.32, Ease.INOUTSINE);
                torso(a, 4, 14, -32, -0.36, Ease.OUTCUBIC);
                torso(a, 6, 22, -28, -0.32, Ease.INOUTSINE);
                key(a.body.roll, 0, 0, Ease.LINEAR);
                key(a.body.roll, 2, 12, Ease.INOUTSINE);
                key(a.body.roll, 4, 8, Ease.OUTCUBIC);
                key(a.body.roll, end, 0, Ease.INOUTSINE);
                legs(a, 2, -58, 100, 14, 66);
                legs(a, 4, -60, 98, 22, 52);
                lunge(a, 2, 4, end, 0.12);
            }
            default -> {
            }
        }
        // La mano que no golpea, clavada en la barbilla
        int impact = strike.impact;
        cover(right ? a.leftArm : a.rightArm, right ? 1 : -1, impact);
        BodyMotion.apply(a, strike, new BodyMotion.Spec(0, 0, 0, 0, 0, 0, 0.25, 0.85, 1), 1.0);
        LimbStretch.apply(fist, strike, LimbStretch.ARM_LENGTH, right ? -LimbStretch.OUT : LimbStretch.OUT);
        base(a, end, Ease.INOUTSINE, 0, 0, 0, 0, 0);
    }

    // ---- Piezas

    private static void base(AnimationBuilder a, int tick, Ease ease, double turn, double lean, double drop, double fists, double knees) {
        // (el puño de delante, algo más adelantado; el de atrás, pegado a la cara)
        arm(a.leftArm, tick, -78 + fists, 12, 0, ease);
        elbow(a.leftArm, tick, 84 - fists, ease);
        arm(a.rightArm, tick, -60 - fists, -22, 0, ease);
        elbow(a.rightArm, tick, 94, ease);
        torso(a, tick, TURN + turn, LEAN + lean, DROP + drop, ease);
        key(a.head.yaw, tick, -(TURN + turn) * 0.85, ease);
        key(a.head.pitch, tick, 5, ease);
        // (se descuenta la inclinación del torso, que inclina las piernas con él)
        leg(a.leftLeg, tick, -30 - LEAN, 46 + knees, ease);
        leg(a.rightLeg, tick, 17 - LEAN, 18 + knees, ease);
        key(a.leftLeg.roll, tick, -5, ease);
        key(a.rightLeg.roll, tick, 6, ease);
    }

    private static void throwFist(StateCollection arm, int tick, double pitch, double yaw, double roll, double elbow, Ease ease) {
        arm(arm, tick, pitch, yaw, roll, ease);
        elbow(arm, tick, elbow, ease);
    }

    private static void cover(StateCollection arm, int inward, int impact) {
        arm(arm, impact, -64, inward * 26, 0, Ease.OUTCUBIC);
        elbow(arm, impact, 138, Ease.OUTCUBIC);
    }

    private static void shell(AnimationBuilder a, int tick, double pitch, double in, double bend, Ease ease) {
        arm(a.leftArm, tick, pitch, in, 0, ease);
        arm(a.rightArm, tick, pitch, -in, 0, ease);
        elbow(a.leftArm, tick, bend, ease);
        elbow(a.rightArm, tick, bend, ease);
    }

    private static void legs(AnimationBuilder a, int tick, double front, double frontKnee, double back, double backKnee) {
        leg(a.leftLeg, tick, front, Math.min(frontKnee, MAX_BEND), Ease.OUTCUBIC);
        leg(a.rightLeg, tick, back, backKnee, Ease.OUTCUBIC);
    }

    private static void lunge(AnimationBuilder a, int from, int impact, int end, double blocks) {
        key(a.body.z, 0, 0, Ease.LINEAR);
        key(a.body.z, from, blocks * 0.2, Ease.INOUTSINE);
        key(a.body.z, impact, -blocks, Ease.OUTCUBIC);
        key(a.body.z, end, 0, Ease.INOUTSINE);
    }

    private static void elbow(StateCollection arm, int tick, double degrees, Ease ease) {
        key(arm.bend, tick, Math.min(degrees, MAX_BEND) * Taijutsu.ARM_BEND, ease);
    }
}
