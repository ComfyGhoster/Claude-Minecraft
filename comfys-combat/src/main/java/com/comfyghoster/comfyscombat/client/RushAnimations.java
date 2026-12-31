package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import com.comfyghoster.comfyscombat.Rush;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.AnimationBuilder;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection;
import dev.kosmx.playerAnim.core.util.Ease;

// Las animaciones de la EMBESTIDA CARGADA (ver Rush), con fotogramas clave como las del giro (SpinAnimations: mismos signos).
// - CARGA, corriendo: el cuerpo muy inclinado hacia delante y bajo, las piernas corriendo con zancadas largas y las RODILLAS muy dobladas
//   (la carga se hace corriendo rápido: sus piernas son un ciclo de carrera propio, en bucle), y los brazos según el arma: la espada alzada
//   en vertical junto al hombro con el codo alto; el hacha atrás sobre la cabeza con las dos manos; el escudo delante con el hombro; la pala
//   baja y atrás, lista para barrer
// - DESCARGA: anticipación (un tick echándose atrás), la zancada larga hacia delante con la rodilla de delante muy doblada y la de atrás
//   empujando, y el golpe de cada arma: tajo horizontal amplio (espada), tajo pesado de arriba abajo (hacha), embestida de hombro con el
//   escudo (escudo) o barrido bajo que sube (pala). Luego vuelve a erguirse
final class RushAnimations {
    private static final double ARM = Taijutsu.ARM_BEND;
    // Lo que se inclina el cuerpo cargando (pitch negativo = adelante) y lo que dura un ciclo de la carrera (ticks)
    private static final double LEAN = -24.0;
    private static final int STRIDE = 8;

    private static final KeyframeAnimation[] CHARGE = new KeyframeAnimation[4];
    private static final KeyframeAnimation[] RELEASE = new KeyframeAnimation[4];

    private RushAnimations() {
    }

    static KeyframeAnimation charge(int kind) {
        int k = clamp(kind);
        if (CHARGE[k] == null) {
            CHARGE[k] = SpinAnimations.buildLoop("rush_charge_" + k, STRIDE, a -> chargePose(a, k));
        }
        return CHARGE[k];
    }

    static KeyframeAnimation release(int kind) {
        int k = clamp(kind);
        if (RELEASE[k] == null) {
            RELEASE[k] = SpinAnimations.build("rush_release_" + k, Rush.RELEASE_ANIM_TICKS, false, a -> releasePose(a, k));
        }
        return RELEASE[k];
    }

    private static int clamp(int kind) {
        return kind < 0 || kind > 3 ? Rush.SWORD : kind;
    }

    // ---- CARGA (en bucle de STRIDE ticks: el tick 0 y el último son iguales)

    private static void chargePose(AnimationBuilder a, int kind) {
        // Cuerpo: inclinado y bajo, botando con cada pisada (más bajo al apoyar, en los ticks 0 y 4)
        for (int t = 0; t <= STRIDE; t += 2) {
            boolean contact = t % 4 == 0;
            key(a.body.pitch, t, LEAN + (contact ? -2.0 : 0.0), Ease.INOUTSINE);
            key(a.body.y, t, contact ? -0.16 : -0.09, Ease.INOUTSINE);
        }
        // Piernas (ángulo de la pieza = el que se ve + la inclinación del cuerpo): zancadas de ±40° vistos, la de delante con la rodilla
        // algo doblada al pisar, la que pasa por debajo muy doblada (talón al glúteo) y la de atrás empujando
        runLeg(a.rightLeg, 0);
        runLeg(a.leftLeg, STRIDE / 2);
        switch (kind) {
            case Rush.AXE -> {
                // El hacha atrás por encima de la cabeza con una mano, el codo doblado (tensión); el otro brazo corre
                yawAll(a.body, -8.0);
                armHold(a.rightArm, -168, 0, 16, 38);
                armSwing(a.leftArm, -30.0, 26.0, -16.0, 46.0, STRIDE / 2);
            }
            case Rush.SHIELD -> {
                // El escudo (mano izquierda) delante, el hombro izquierdo adelantado; el puño derecho atrás, balanceándose
                yawAll(a.body, 28.0);
                armHold(a.leftArm, -78, -10, 12, 28);
                armSwing(a.rightArm, 24.0, 14.0, 22.0, 55.0, 0);
            }
            case Rush.SHOVEL -> {
                // La pala baja y atrás, con la otra mano cruzada agarrando el mango: lista para barrer
                yawAll(a.body, -22.0);
                armHold(a.rightArm, 32, 0, 18, 22);
                armHold(a.leftArm, -12, 20, 28, 55);
            }
            default -> {
                // La espada alzada en vertical junto al hombro: el brazo arriba y algo abierto, el codo alto y doblado; el otro brazo
                // delante para equilibrar, balanceándose con la carrera
                yawAll(a.body, -14.0);
                armHold(a.rightArm, -142, -8, 30, 82);
                armSwing(a.leftArm, -38.0, 22.0, -16.0, 42.0, STRIDE / 2);
            }
        }
    }

    private static void runLeg(StateCollection leg, int offset) {
        double[] pitch = { -40.0, -6.0, 40.0, -16.0 };
        double[] knee = { 28.0, 18.0, 32.0, 100.0 };
        for (int i = 0; i <= 4; i++) {
            int t = i * 2;
            int phase = Math.floorMod((t + offset) / 2, 4);
            key(leg.pitch, t, pitch[phase] + LEAN, Ease.INOUTSINE);
            key(leg.bend, t, knee[phase], Ease.INOUTSINE);
        }
    }

    private static void yawAll(StateCollection body, double yaw) {
        key(body.yaw, 0, yaw, Ease.LINEAR);
        key(body.yaw, STRIDE, yaw, Ease.LINEAR);
    }

    // Un brazo quieto en una pose (con un leve temblor de tensión a mitad del ciclo)
    private static void armHold(StateCollection arm, double pitch, double yaw, double roll, double elbow) {
        key(arm.pitch, 0, pitch, Ease.INOUTSINE);
        key(arm.pitch, STRIDE / 2, pitch - 3.0, Ease.INOUTSINE);
        key(arm.pitch, STRIDE, pitch, Ease.INOUTSINE);
        key(arm.yaw, 0, yaw, Ease.LINEAR);
        key(arm.yaw, STRIDE, yaw, Ease.LINEAR);
        key(arm.roll, 0, roll, Ease.LINEAR);
        key(arm.roll, STRIDE, roll, Ease.LINEAR);
        key(arm.bend, 0, elbow * ARM, Ease.LINEAR);
        key(arm.bend, STRIDE, elbow * ARM, Ease.LINEAR);
    }

    // Un brazo que se balancea con la carrera (centro ± amplitud)
    private static void armSwing(StateCollection arm, double center, double amplitude, double roll, double elbow, int offset) {
        for (int i = 0; i <= 4; i++) {
            int t = i * 2;
            int phase = Math.floorMod((t + offset) / 2, 4);
            double s = phase == 0 ? -1.0 : phase == 2 ? 1.0 : 0.0;
            key(arm.pitch, t, center + amplitude * s, Ease.INOUTSINE);
        }
        key(arm.roll, 0, roll, Ease.LINEAR);
        key(arm.roll, STRIDE, roll, Ease.LINEAR);
        key(arm.bend, 0, elbow * ARM, Ease.LINEAR);
        key(arm.bend, STRIDE, elbow * ARM, Ease.LINEAR);
    }

    // ---- DESCARGA (Rush.RELEASE_ANIM_TICKS ticks)

    private static void releasePose(AnimationBuilder a, int kind) {
        int end = Rush.RELEASE_ANIM_TICKS;
        // Cuerpo: un tick de anticipación (algo atrás y arriba), la zancada larga hacia delante (bajo y muy inclinado) y vuelta a erguirse
        key(a.body.pitch, 0, LEAN, Ease.LINEAR);
        key(a.body.pitch, 1, LEAN + 8.0, Ease.OUTQUAD);
        key(a.body.pitch, 3, kind == Rush.AXE ? -46.0 : kind == Rush.SHOVEL ? -40.0 : -34.0, Ease.OUTCUBIC);
        key(a.body.pitch, 6, kind == Rush.SHOVEL ? -4.0 : -28.0, Ease.INOUTSINE);
        key(a.body.pitch, end, 0.0, Ease.INOUTSINE);
        key(a.body.y, 0, -0.12, Ease.LINEAR);
        key(a.body.y, 1, -0.08, Ease.OUTQUAD);
        key(a.body.y, 3, -0.32, Ease.OUTCUBIC);
        key(a.body.y, 7, kind == Rush.SHOVEL ? -0.05 : -0.26, Ease.INOUTSINE);
        key(a.body.y, end, 0.0, Ease.INOUTSINE);
        // Piernas: la izquierda delante muy doblada (se lanza) y la derecha atrás casi estirada (empuja)
        lunge(a.leftLeg, -40.0 + LEAN, 30.0, -78.0, 88.0, end);
        lunge(a.rightLeg, 40.0 + LEAN, 30.0, 34.0, 12.0, end);
        switch (kind) {
            case Rush.AXE -> {
                // Tajo pesado: más atrás aún (anticipación) y abajo con todo el cuerpo
                body(a, -8.0, -12.0, 6.0, 4.0, end);
                swing(a.rightArm, end, new double[][] { { 0, -168, 0, 16, 38 }, { 1, -186, 0, 10, 50 }, { 3, -58, 0, 6, 8 },
                        { 6, -40, 0, 8, 14 } });
                swing(a.leftArm, end, new double[][] { { 0, -30, 0, -16, 46 }, { 1, -78, 0, -22, 24 }, { 3, 44, 0, -50, 32 },
                        { 6, 38, 0, -44, 38 } });
            }
            case Rush.SHIELD -> {
                // Embestida de hombro: el escudo empujando delante y el cuerpo girado (hombro izquierdo primero)
                body(a, 28.0, 18.0, 46.0, 36.0, end);
                swing(a.leftArm, end, new double[][] { { 0, -78, -10, 12, 28 }, { 1, -70, -12, 14, 45 }, { 3, -92, -4, 6, 4 },
                        { 7, -84, -6, 8, 12 } });
                swing(a.rightArm, end, new double[][] { { 0, 24, 0, 22, 55 }, { 1, 10, 0, 18, 60 }, { 3, 42, 0, 30, 70 },
                        { 7, 30, 0, 24, 60 } });
            }
            case Rush.SHOVEL -> {
                // Barrido bajo que sube: la pala barre desde atrás, rozando el suelo, y termina arriba levantando lo que pilla
                body(a, -22.0, -30.0, 24.0, 18.0, end);
                swing(a.rightArm, end, new double[][] { { 0, 32, 0, 18, 22 }, { 1, 48, -10, 22, 18 }, { 3, -55, 30, 8, 10 },
                        { 6, -128, 18, 10, 30 } });
                swing(a.leftArm, end, new double[][] { { 0, -12, 20, 28, 55 }, { 1, 8, 10, 26, 50 }, { 3, -68, 34, 18, 30 },
                        { 6, -120, 14, 16, 40 } });
            }
            default -> {
                // Tajo horizontal amplio: la espada se echa atrás un poco más (anticipación) y barre de derecha a izquierda, con el brazo
                // estirado delante y el torso girando con él; el otro brazo se abre atrás para equilibrar
                body(a, -14.0, -32.0, 38.0, 46.0, end);
                swing(a.rightArm, end, new double[][] { { 0, -142, -8, 30, 82 }, { 1, -150, -30, 48, 92 }, { 3, -92, 58, 4, 12 },
                        { 6, -82, 92, -8, 22 } });
                swing(a.leftArm, end, new double[][] { { 0, -38, 0, -16, 42 }, { 1, -50, 0, -12, 50 }, { 3, 22, 0, -38, 20 },
                        { 6, 26, 0, -32, 26 } });
            }
        }
    }

    // El giro del torso: al empezar (como en la carga), en la anticipación, en el golpe y siguiéndolo; luego, a 0
    private static void body(AnimationBuilder a, double start, double wind, double strike, double follow, int end) {
        key(a.body.yaw, 0, start, Ease.LINEAR);
        key(a.body.yaw, 1, wind, Ease.OUTQUAD);
        key(a.body.yaw, 3, strike, Ease.OUTCUBIC);
        key(a.body.yaw, 6, follow, Ease.OUTQUAD);
        key(a.body.yaw, end, 0.0, Ease.INOUTSINE);
    }

    // Una pierna: desde la carga (pitch0, rodilla0) a la zancada (tick 3) y de vuelta a 0
    private static void lunge(StateCollection leg, double pitch0, double knee0, double pitch, double knee, int end) {
        key(leg.pitch, 0, pitch0, Ease.LINEAR);
        key(leg.bend, 0, knee0, Ease.LINEAR);
        key(leg.pitch, 3, pitch, Ease.OUTCUBIC);
        key(leg.bend, 3, knee, Ease.OUTCUBIC);
        key(leg.pitch, 7, pitch * 0.9, Ease.INOUTSINE);
        key(leg.bend, 7, knee * 0.9, Ease.INOUTSINE);
        key(leg.pitch, end, 0.0, Ease.INOUTSINE);
        key(leg.bend, end, 0.0, Ease.INOUTSINE);
    }

    // Un brazo por fotogramas {tick, pitch, yaw, roll, codo}; al final vuelve a 0
    private static void swing(StateCollection arm, int end, double[][] frames) {
        for (double[] f : frames) {
            int t = (int) f[0];
            Ease ease = t <= 1 ? Ease.OUTQUAD : t == 3 ? Ease.OUTCUBIC : Ease.INOUTSINE;
            key(arm.pitch, t, f[1], ease);
            key(arm.yaw, t, f[2], ease);
            key(arm.roll, t, f[3], ease);
            key(arm.bend, t, f[4] * ARM, ease);
        }
        key(arm.pitch, end, 0.0, Ease.INOUTSINE);
        key(arm.yaw, end, 0.0, Ease.INOUTSINE);
        key(arm.roll, end, 0.0, Ease.INOUTSINE);
        key(arm.bend, end, 0.0, Ease.INOUTSINE);
    }
}
