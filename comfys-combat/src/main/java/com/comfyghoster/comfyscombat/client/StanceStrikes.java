package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation.AnimationBuilder;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection;
import dev.kosmx.playerAnim.core.util.Ease;

// LAS ANIMACIONES DE LA ESPADA SEGÚN LA POSTURA (Strike.TWO_HAND_* , QUICK_*, RUNNING_CUT). Empiezan y acaban en la postura de SwordStance
// (a dos manos o a una), así al terminar el golpe se funden con ella sin saltos.
// - A DOS MANOS (quieto): golpes PESADOS. Cada uno con anticipación (se carga hacia atrás, el peso en la pierna de atrás), un tajo que
//   acelera hasta el impacto (INQUAD), el seguimiento que frena poco a poco con el cuerpo detrás del arma (la cadera baja, la rodilla de
//   delante se dobla) y un pequeño rebote al volver a la guardia (OUTBACK). Las dos manos van juntas en la empuñadura (grip)
// - A UNA MANO (andando): cortes RÁPIDOS que salen del costado, con el torso girando y el brazo libre de contrapeso. Las piernas siguen
//   con el paso (FistAnimator: legsFollow), así se puede golpear andando sin que el cuerpo se pare
// Para un diestro (m = 1); los zurdos, en espejo (m = -1). Convenios (como en WeaponAnimations): brazos pitch negativo = hacia delante y
// arriba, yaw positivo = hacia la derecha (los dos brazos); torso yaw positivo = girar a la izquierda; piernas pitch negativo = adelante
final class StanceStrikes {
    // Lo que se separa la mano de atrás de la de delante en la empuñadura (yaw extra del otro brazo, hacia el lado de la espada)
    private static final double GRIP_YAW = 30;
    private static final double GRIP_PITCH = 2;

    private StanceStrikes() {
    }

    static boolean handles(Strike strike) {
        return switch (strike) {
            case TWO_HAND_DIAGONAL, TWO_HAND_SWEEP, TWO_HAND_CLEAVE, TWO_HAND_RISING, QUICK_CUT_IN, QUICK_CUT_OUT, QUICK_RISE, RUNNING_CUT -> true;
            default -> false;
        };
    }

    static boolean twoHanded(Strike strike) {
        return strike == Strike.TWO_HAND_DIAGONAL || strike == Strike.TWO_HAND_SWEEP || strike == Strike.TWO_HAND_CLEAVE
                || strike == Strike.TWO_HAND_RISING;
    }

    static void animate(AnimationBuilder a, Strike strike, boolean leftHanded, int combo, int step) {
        double m = leftHanded ? -1.0 : 1.0;
        var main = leftHanded ? a.leftArm : a.rightArm;
        var other = leftHanded ? a.rightArm : a.leftArm;
        var item = leftHanded ? a.leftItem : a.rightItem;
        var mainLeg = leftHanded ? a.leftLeg : a.rightLeg;
        var otherLeg = leftHanded ? a.rightLeg : a.leftLeg;
        int end = strike.length;
        boolean two = twoHanded(strike);
        if (two) {
            twoStance(a, main, other, item, mainLeg, otherLeg, 0, Ease.OUTQUAD, m);
        } else {
            oneStance(a, main, other, item, 0, Ease.OUTQUAD, m);
        }
        switch (strike) {
            // ---- A DOS MANOS
            // Diagonal descendente: sube las manos junto al hombro del arma con el torso enroscado hacia ese lado (el peso atrás) y corta en
            // diagonal hasta abajo al otro lado; la cadera baja y la rodilla de delante se dobla con el golpe
            case TWO_HAND_DIAGONAL -> {
                grip(main, other, 2, -150, 42, 18, Ease.INQUAD, m);
                grip(main, other, 4, -62, -38, -8, Ease.OUTQUAD, m);
                grip(main, other, 6, -36, -66, -14, Ease.LINEAR, m);
                grip(main, other, 8, -40, -58, -10, Ease.OUTBACK, m);
                elbows(main, other, 2, 48, 62, Ease.INQUAD);
                elbows(main, other, 4, 6, 22, Ease.OUTQUAD);
                elbows(main, other, 8, 14, 30, Ease.OUTBACK);
                torso(a, 2, -36 * m, 6, 0.0, Ease.INQUAD);
                torso(a, 4, 26 * m, -14, -0.12, Ease.OUTQUAD);
                torso(a, 6, 38 * m, -18, -0.14, Ease.LINEAR);
                torso(a, 8, 34 * m, -16, -0.12, Ease.OUTBACK);
                leg(mainLeg, 2, 14, 30, Ease.INQUAD);
                leg(otherLeg, 2, -12, 12, Ease.INQUAD);
                leg(mainLeg, 4, 20, 24, Ease.OUTQUAD);
                leg(otherLeg, 4, -26, 58, Ease.OUTQUAD);
                leg(mainLeg, 8, 18, 22, Ease.OUTBACK);
                leg(otherLeg, 8, -24, 52, Ease.OUTBACK);
                blade(item, 2, -25, -30 * m, Ease.INQUAD);
                blade(item, 4, 72, -8 * m, Ease.OUTQUAD);
                blade(item, 6, 86, 14 * m, Ease.LINEAR);
                blade(item, 8, 80, 10 * m, Ease.OUTBACK);
            }
            // Barrido horizontal de vuelta: carga al otro lado (las manos junto a la cadera contraria, el torso girado) y barre a la altura del
            // pecho hasta abrirse del todo al lado del arma; los pies pivotan
            case TWO_HAND_SWEEP -> {
                grip(main, other, 2, -84, -78, -22, Ease.INQUAD, m);
                grip(main, other, 4, -94, 0, 0, Ease.OUTQUAD, m);
                grip(main, other, 6, -88, 74, 18, Ease.LINEAR, m);
                grip(main, other, 8, -80, 66, 14, Ease.OUTBACK, m);
                elbows(main, other, 2, 40, 70, Ease.INQUAD);
                elbows(main, other, 4, 8, 34, Ease.OUTQUAD);
                elbows(main, other, 8, 16, 44, Ease.OUTBACK);
                torso(a, 2, 40 * m, -6, -0.04, Ease.INQUAD);
                torso(a, 4, -2 * m, -10, -0.1, Ease.OUTQUAD);
                torso(a, 6, -44 * m, -12, -0.11, Ease.LINEAR);
                torso(a, 8, -38 * m, -10, -0.09, Ease.OUTBACK);
                leg(mainLeg, 2, 6, 14, Ease.INQUAD);
                leg(otherLeg, 2, -18, 34, Ease.INQUAD);
                leg(mainLeg, 4, 14, 22, Ease.OUTQUAD);
                leg(otherLeg, 4, -20, 46, Ease.OUTQUAD);
                leg(mainLeg, 8, 16, 24, Ease.OUTBACK);
                leg(otherLeg, 8, -16, 40, Ease.OUTBACK);
                blade(item, 2, 70, 32 * m, Ease.INQUAD);
                blade(item, 4, 88, 0, Ease.OUTQUAD);
                blade(item, 6, 90, -30 * m, Ease.LINEAR);
                blade(item, 8, 84, -24 * m, Ease.OUTBACK);
            }
            // Remate vertical: sube la espada por encima de la cabeza arqueándose atrás (casi de puntillas) y la deja caer con todo el cuerpo,
            // que se dobla; la cadera baja mucho y la pierna de delante carga el peso. Se queda un instante abajo antes de volver
            case TWO_HAND_CLEAVE -> {
                grip(main, other, 3, -172, 8, 0, Ease.INCUBIC, m);
                grip(main, other, 6, -52, -4, 0, Ease.OUTQUAD, m);
                grip(main, other, 9, -42, -6, 0, Ease.LINEAR, m);
                grip(main, other, 11, -46, -8, 0, Ease.OUTBACK, m);
                elbows(main, other, 3, 42, 52, Ease.INCUBIC);
                elbows(main, other, 6, 4, 14, Ease.OUTQUAD);
                elbows(main, other, 11, 12, 24, Ease.OUTBACK);
                torso(a, 3, -10 * m, 14, 0.03, Ease.INCUBIC);
                torso(a, 6, 4 * m, -28, -0.2, Ease.OUTQUAD);
                torso(a, 9, 4 * m, -30, -0.21, Ease.LINEAR);
                torso(a, 11, 2 * m, -22, -0.15, Ease.OUTBACK);
                leg(mainLeg, 3, 6, 6, Ease.INCUBIC);
                leg(otherLeg, 3, -6, 6, Ease.INCUBIC);
                leg(mainLeg, 6, 22, 30, Ease.OUTQUAD);
                leg(otherLeg, 6, -30, 72, Ease.OUTQUAD);
                leg(mainLeg, 9, 22, 32, Ease.LINEAR);
                leg(otherLeg, 9, -30, 74, Ease.LINEAR);
                leg(mainLeg, 11, 16, 22, Ease.OUTBACK);
                leg(otherLeg, 11, -20, 48, Ease.OUTBACK);
                blade(item, 3, -35, 0, Ease.INCUBIC);
                blade(item, 6, 100, 0, Ease.OUTQUAD);
                blade(item, 9, 102, 0, Ease.LINEAR);
                blade(item, 11, 70, 0, Ease.OUTBACK);
            }
            // Remate ascendente: se agacha cargando abajo al lado del arma y sube en diagonal hasta arriba al otro lado, estirándose
            case TWO_HAND_RISING -> {
                grip(main, other, 2, -22, 44, 14, Ease.INQUAD, m);
                grip(main, other, 5, -140, -24, -8, Ease.OUTQUAD, m);
                grip(main, other, 7, -164, -34, -12, Ease.LINEAR, m);
                grip(main, other, 9, -150, -30, -10, Ease.OUTBACK, m);
                elbows(main, other, 2, 30, 46, Ease.INQUAD);
                elbows(main, other, 5, 6, 20, Ease.OUTQUAD);
                elbows(main, other, 9, 18, 30, Ease.OUTBACK);
                torso(a, 2, -30 * m, -14, -0.15, Ease.INQUAD);
                torso(a, 5, 24 * m, 8, 0.02, Ease.OUTQUAD);
                torso(a, 7, 30 * m, 10, 0.03, Ease.LINEAR);
                torso(a, 9, 24 * m, 6, 0.01, Ease.OUTBACK);
                leg(mainLeg, 2, 18, 40, Ease.INQUAD);
                leg(otherLeg, 2, -22, 60, Ease.INQUAD);
                leg(mainLeg, 5, 10, 8, Ease.OUTQUAD);
                leg(otherLeg, 5, -10, 10, Ease.OUTQUAD);
                leg(mainLeg, 9, 10, 12, Ease.OUTBACK);
                leg(otherLeg, 9, -12, 16, Ease.OUTBACK);
                blade(item, 2, 90, 20 * m, Ease.INQUAD);
                blade(item, 5, 24, -10 * m, Ease.OUTQUAD);
                blade(item, 7, -12, -14 * m, Ease.LINEAR);
                blade(item, 9, -6, -10 * m, Ease.OUTBACK);
            }
            // ---- A UNA MANO
            // Corte de fuera a dentro: la espada, que iba al costado, se abre un poco más atrás y cruza por delante hasta el otro lado
            case QUICK_CUT_IN -> {
                arm(main, 1, -72, 82 * m, 24 * m, Ease.INQUAD);
                arm(main, 2, -96, 0, 0, Ease.OUTQUAD);
                arm(main, 4, -84, -66 * m, -14 * m, Ease.OUTBACK);
                key(main.bend, 1, 30 * Taijutsu.ARM_BEND, Ease.INQUAD);
                key(main.bend, 2, 4 * Taijutsu.ARM_BEND, Ease.OUTQUAD);
                key(main.bend, 4, 12 * Taijutsu.ARM_BEND, Ease.OUTBACK);
                torso(a, 1, -24 * m, -2, -0.02, Ease.INQUAD);
                torso(a, 2, 10 * m, -8, -0.05, Ease.OUTQUAD);
                torso(a, 4, 26 * m, -8, -0.04, Ease.OUTBACK);
                freeArm(other, 1, -36, 26, 0, 2, 24, -14, -40, 4, 10, -6, -22, m);
                blade(item, 1, 40, -32 * m, Ease.INQUAD);
                blade(item, 2, 86, 0, Ease.OUTQUAD);
                blade(item, 4, 90, 30 * m, Ease.OUTBACK);
            }
            // Revés: la espada se recoge cruzada delante del cuerpo y sale de dentro a fuera, de vuelta al costado
            case QUICK_CUT_OUT -> {
                arm(main, 1, -82, -64 * m, -20 * m, Ease.INQUAD);
                arm(main, 2, -96, 8 * m, 0, Ease.OUTQUAD);
                arm(main, 4, -72, 84 * m, 22 * m, Ease.OUTBACK);
                key(main.bend, 1, 44 * Taijutsu.ARM_BEND, Ease.INQUAD);
                key(main.bend, 2, 6 * Taijutsu.ARM_BEND, Ease.OUTQUAD);
                key(main.bend, 4, 10 * Taijutsu.ARM_BEND, Ease.OUTBACK);
                torso(a, 1, 24 * m, -4, -0.03, Ease.INQUAD);
                torso(a, 2, -6 * m, -8, -0.05, Ease.OUTQUAD);
                torso(a, 4, -26 * m, -6, -0.03, Ease.OUTBACK);
                freeArm(other, 1, -20, 40, 0, 2, 20, -6, -36, 4, 18, -4, -30, m);
                blade(item, 1, 70, 34 * m, Ease.INQUAD);
                blade(item, 2, 88, 0, Ease.OUTQUAD);
                blade(item, 4, 84, -30 * m, Ease.OUTBACK);
            }
            // Remate a una mano: baja la espada junto a la pierna (el cuerpo se agacha un poco) y la sube en diagonal hasta arriba al otro
            // lado mientras el cuerpo se estira con un pequeño salto
            case QUICK_RISE -> {
                arm(main, 1, -6, 46 * m, 20 * m, Ease.INQUAD);
                arm(main, 3, -148, -22 * m, -8 * m, Ease.OUTQUAD);
                arm(main, 5, -166, -32 * m, -10 * m, Ease.LINEAR);
                arm(main, 6, -150, -26 * m, -8 * m, Ease.OUTBACK);
                key(main.bend, 1, 22 * Taijutsu.ARM_BEND, Ease.INQUAD);
                key(main.bend, 3, 4 * Taijutsu.ARM_BEND, Ease.OUTQUAD);
                key(main.bend, 6, 10 * Taijutsu.ARM_BEND, Ease.OUTBACK);
                torso(a, 1, -22 * m, -12, -0.1, Ease.INQUAD);
                torso(a, 3, 16 * m, 6, 0.04, Ease.OUTQUAD);
                torso(a, 5, 20 * m, 8, 0.05, Ease.LINEAR);
                torso(a, 6, 16 * m, 4, 0.02, Ease.OUTBACK);
                freeArm(other, 1, -30, 20, 0, 3, 30, -10, -60, 6, 22, -8, -46, m);
                blade(item, 1, 90, 24 * m, Ease.INQUAD);
                blade(item, 3, 28, -8 * m, Ease.OUTQUAD);
                blade(item, 5, -10, -12 * m, Ease.LINEAR);
                blade(item, 6, -4, -8 * m, Ease.OUTBACK);
            }
            // Corriendo, el tajo al pasar: el brazo de la espada viene de atrás, junto a la cadera (el torso echado hacia delante, como al
            // correr) y sube por delante en diagonal hasta el otro lado, con el torso girando con el golpe
            case RUNNING_CUT -> {
                arm(main, 1, 34, 30 * m, 22 * m, Ease.INQUAD);
                arm(main, 4, -112, -10 * m, -4 * m, Ease.OUTQUAD);
                arm(main, 6, -142, -42 * m, -14 * m, Ease.LINEAR);
                arm(main, 7, -126, -34 * m, -10 * m, Ease.OUTBACK);
                key(main.bend, 1, 20 * Taijutsu.ARM_BEND, Ease.INQUAD);
                key(main.bend, 4, 4 * Taijutsu.ARM_BEND, Ease.OUTQUAD);
                key(main.bend, 7, 12 * Taijutsu.ARM_BEND, Ease.OUTBACK);
                torso(a, 1, -30 * m, -18, -0.08, Ease.INQUAD);
                torso(a, 4, 22 * m, -12, -0.06, Ease.OUTQUAD);
                torso(a, 6, 34 * m, -10, -0.04, Ease.LINEAR);
                torso(a, 7, 28 * m, -10, -0.04, Ease.OUTBACK);
                freeArm(other, 1, -46, 10, 0, 4, 38, -6, -50, 7, 26, -4, -40, m);
                blade(item, 1, 96, 26 * m, Ease.INQUAD);
                blade(item, 4, 60, -6 * m, Ease.OUTQUAD);
                blade(item, 6, 20, -18 * m, Ease.LINEAR);
                blade(item, 7, 30, -12 * m, Ease.OUTBACK);
            }
            default -> {
            }
        }
        // El cuerpo entero acompaña (la cabeza sigue mirando al frente, los pies plantados, el paso): BodyMotion añade solo lo que no se ha
        // movido aquí a mano
        BodyMotion.apply(a, strike, BodyMotion.specOf(combo, step), m);
        if (two) {
            twoStance(a, main, other, item, mainLeg, otherLeg, end, Ease.INOUTSINE, m);
        } else {
            oneStance(a, main, other, item, end, Ease.INOUTSINE, m);
        }
    }

    // ---- Utilidades
    // Las dos manos en la empuñadura: el brazo de la espada apunta a (pitch, yaw) y el otro lo sigue, algo más hacia el lado del arma
    private static void grip(StateCollection main, StateCollection other, int tick, double pitch, double yaw, double roll, Ease ease, double m) {
        key(main.pitch, tick, pitch, ease);
        key(main.yaw, tick, yaw * m, ease);
        key(main.roll, tick, roll * m, ease);
        // (con los brazos por encima de la cabeza la separación casi no cuenta)
        double spread = GRIP_YAW * Math.max(0.25, Math.min(1.0, Math.abs(Math.sin(Math.toRadians(pitch)))));
        key(other.pitch, tick, pitch + GRIP_PITCH, ease);
        key(other.yaw, tick, (yaw + spread) * m, ease);
        key(other.roll, tick, roll * m, ease);
    }

    private static void elbows(StateCollection main, StateCollection other, int tick, double mainBend, double otherBend, Ease ease) {
        key(main.bend, tick, mainBend * Taijutsu.ARM_BEND, ease);
        key(other.bend, tick, otherBend * Taijutsu.ARM_BEND, ease);
    }

    private static void arm(StateCollection arm, int tick, double pitch, double yaw, double roll, Ease ease) {
        key(arm.pitch, tick, pitch, ease);
        key(arm.yaw, tick, yaw, ease);
        key(arm.roll, tick, roll, ease);
    }

    // El torso: giro, inclinación (negativo = hacia delante) y altura de la cadera (bloques)
    private static void torso(AnimationBuilder a, int tick, double yaw, double pitch, double y, Ease ease) {
        key(a.body.yaw, tick, yaw, ease);
        key(a.body.pitch, tick, pitch, ease);
        key(a.body.y, tick, y, ease);
    }

    private static void leg(StateCollection leg, int tick, double pitch, double knee, Ease ease) {
        key(leg.pitch, tick, pitch, ease);
        key(leg.bend, tick, knee, ease);
    }

    // La hoja: pitch (negativo = la punta hacia delante y abajo respecto al brazo) y roll (el filo)
    private static void blade(StateCollection item, int tick, double pitch, double roll, Ease ease) {
        key(item.pitch, tick, pitch, ease);
        key(item.roll, tick, roll, ease);
    }

    // El brazo libre a una mano (contrapeso): tres poses (tick, pitch, yaw, roll) y vuelve a colgar al acabar. Si la otra mano lleva algo,
    // FistAnimator quita este brazo del golpe (se queda con la antorcha, etc.)
    private static void freeArm(StateCollection other, int t1, double p1, double y1, double r1, int t2, double p2, double y2, double r2, int t3,
            double p3, double y3, double r3, double m) {
        arm(other, t1, p1, y1 * m, r1 * m, Ease.INQUAD);
        arm(other, t2, p2, y2 * m, r2 * m, Ease.OUTQUAD);
        arm(other, t3, p3, y3 * m, r3 * m, Ease.OUTBACK);
        key(other.bend, t1, 30 * Taijutsu.ARM_BEND, Ease.INQUAD);
        key(other.bend, t3, 18 * Taijutsu.ARM_BEND, Ease.OUTBACK);
    }

    // La postura a dos manos de SwordStance (sin la respiración): de aquí sale y aquí vuelve el golpe
    private static void twoStance(AnimationBuilder a, StateCollection main, StateCollection other, StateCollection item, StateCollection mainLeg,
            StateCollection otherLeg, int tick, Ease ease, double m) {
        key(main.pitch, tick, SwordStance.TWO_MAIN_PITCH, ease);
        key(main.yaw, tick, (SwordStance.TWO_MAIN_YAW - SwordStance.TWO_BODY_YAW) * m, ease);
        key(main.roll, tick, 0, ease);
        key(main.bend, tick, SwordStance.TWO_MAIN_ELBOW * Taijutsu.ARM_BEND, ease);
        key(other.pitch, tick, SwordStance.TWO_OTHER_PITCH, ease);
        key(other.yaw, tick, (SwordStance.TWO_OTHER_YAW - SwordStance.TWO_BODY_YAW) * m, ease);
        key(other.roll, tick, 0, ease);
        key(other.bend, tick, SwordStance.TWO_OTHER_ELBOW * Taijutsu.ARM_BEND, ease);
        // (la hoja recta al frente y arriba: el mismo giro calculado que la postura)
        double[] blade = SwordStance.twoBlade(m);
        key(item.pitch, tick, blade[0], ease);
        key(item.roll, tick, blade[1], ease);
        key(a.body.yaw, tick, SwordStance.TWO_BODY_YAW * m, ease);
        key(a.body.pitch, tick, SwordStance.TWO_LEAN, ease);
        key(a.body.y, tick, -0.04, ease);
        leg(otherLeg, tick, -10, 18, ease);
        leg(mainLeg, tick, 9, 10, ease);
    }

    // La postura a una mano: el brazo de la espada abierto y la hoja al costado; el torso recto. (El otro brazo, colgando)
    private static void oneStance(AnimationBuilder a, StateCollection main, StateCollection other, StateCollection item, int tick, Ease ease,
            double m) {
        key(main.pitch, tick, SwordStance.ONE_MAIN_PITCH, ease);
        key(main.yaw, tick, SwordStance.ONE_MAIN_YAW * m, ease);
        key(main.roll, tick, SwordStance.ONE_MAIN_ROLL * m, ease);
        key(main.bend, tick, SwordStance.ONE_MAIN_ELBOW * Taijutsu.ARM_BEND, ease);
        key(item.pitch, tick, SwordStance.ONE_BLADE_PITCH, ease);
        key(item.yaw, tick, SwordStance.ONE_BLADE_YAW * m, ease);
        key(item.roll, tick, SwordStance.ONE_BLADE_ROLL * m, ease);
        key(other.pitch, tick, 0, ease);
        key(other.yaw, tick, 0, ease);
        key(other.roll, tick, 0, ease);
        key(other.bend, tick, 8 * Taijutsu.ARM_BEND, ease);
        key(a.body.yaw, tick, 0, ease);
        key(a.body.pitch, tick, 0, ease);
        key(a.body.y, tick, 0, ease);
    }
}
