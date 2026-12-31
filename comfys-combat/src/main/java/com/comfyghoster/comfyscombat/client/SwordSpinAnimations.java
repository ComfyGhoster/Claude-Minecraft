package com.comfyghoster.comfyscombat.client;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection.State;
import dev.kosmx.playerAnim.core.util.Ease;

// El GIRO y el GRAN GIRO de la espada: en el suelo y en el aire (mismos signos que SpinAnimations).
//
// Para que el movimiento no se vea rígido:
// - Cada eje sigue una CURVA CONTINUA que pasa por unas pocas poses (ver curve), calculada tick a tick. Con fotogramas sueltos el cuerpo
//   frenaba en cada pose. (Ojo: Player Animator aplica el "ease" de un fotograma al tramo que SALE de él, no al que llega.)
// - Nada llega a la vez: primero la cabeza, luego el cuerpo y al final el brazo con la hoja, que se queda atrás y sale como un látigo
// - El cuerpo sube, baja y se ladea mientras gira, y al acabar se pasa un poco de largo antes de asentarse en la pose final
//
// Las vueltas acaban en "spin" ticks, los mismos que usan la estela, la cámara y los golpes del servidor. Lo de después es solo la pose final
final class SwordSpinAnimations {
    // Ticks tras las vueltas: hasta asentarse en la pose final, los que se queda en ella (giro / gran giro / en el aire) y la vuelta a la normal
    private static final int SETTLE = 4;
    private static final int HOLD = 4;
    private static final int GREAT_HOLD = 6;
    private static final int AIR_HOLD = 2;
    private static final int RETURN = 5;
    // Cuánto se pasa de largo el cuerpo al acabar las vueltas (grados)
    private static final double OVERSHOOT = 36;
    // En el aire: cuánto se ladea el plano del giro (grados; el lado de la espada queda abajo). La estela usa el mismo ángulo
    static final double AIR_TILT = 26;

    private static final double AB = Taijutsu.ARM_BEND;

    private SwordSpinAnimations() {
    }

    static int lengthTicks(int spin, boolean great, boolean air) {
        return spin + SETTLE + (air ? AIR_HOLD : great ? GREAT_HOLD : HOLD) + RETURN;
    }

    static KeyframeAnimation build(String name, int spin, boolean great, boolean air) {
        int end = lengthTicks(spin, great, air);
        return SpinAnimations.build(name, end, false, a -> {
            // (en la pose final del suelo, el cuerpo de lado: se ven las dos piernas abiertas)
            turn(a, spin, great ? 2 : 1, end, air ? 18 : 28);
            if (air) {
                air(a, spin, great, end);
            } else {
                ground(a, spin, great, end);
            }
        });
    }

    // La vuelta: igual en el suelo y en el aire, así se puede pasar de una a otra a mitad (al aterrizar). Rápida al soltar y frenando, como
    // los golpes del servidor; se pasa hasta OVERSHOOT, retrocede a la pose final (poseYaw) y vuelve a 0
    private static void turn(KeyframeAnimation.AnimationBuilder a, int spin, int turns, int end, double poseYaw) {
        double from = -360.0 * turns + SpinAnimations.CHARGE_BODY_YAW;
        int stop = spin + 2;
        for (int t = 0; t <= stop; t++) {
            double rest = 1.0 - (double) t / stop;
            SpinAnimations.key(a.body.yaw, t, from + (OVERSHOOT - from) * (1.0 - rest * rest), Ease.LINEAR);
        }
        double[][] after = { { stop, OVERSHOOT }, { spin + SETTLE, poseYaw }, { end - RETURN, poseYaw }, { end, 0 } };
        for (int t = stop + 1; t <= end; t++) {
            SpinAnimations.key(a.body.yaw, t, sample(after, t), Ease.LINEAR);
        }
    }

    // EN EL SUELO: bajo y abierto, pivotando sobre la pierna izquierda doblada con la derecha estirada barriendo detrás, y la hoja en línea con el
    // brazo. El gran giro se levanta entre las dos vueltas y vuelve a caer. Acaba en una zancada ancha con la espada en alto delante del
    // hombro y el otro brazo cruzado a la altura de la cintura
    private static void ground(KeyframeAnimation.AnimationBuilder a, int spin, boolean great, int end) {
        double s = spin;
        double follow = spin + 1;
        double pose = spin + SETTLE;
        double hold = end - RETURN;
        double g = great ? 1.5 : 1.0;

        if (great) {
            curve(a.body.y, end, 0, SpinAnimations.CHARGE_BODY_DROP, s * 0.22, -0.20, s * 0.5, -0.06, s * 0.78, -0.20, follow, -0.16, pose, -0.31, hold, -0.28, end, 0);
        } else {
            curve(a.body.y, end, 0, SpinAnimations.CHARGE_BODY_DROP, s * 0.45, -0.17, follow, -0.15, pose, -0.31, hold, -0.28, end, 0);
        }
        curve(a.body.pitch, end, 0, SpinAnimations.CHARGE_BODY_PITCH, s * 0.4, -12, follow, -5, pose, -17, hold, -14, end, 0);
        // (ladeo del cuerpo respecto al mundo: el disco de la espada cabecea como una peonza)
        curve(a.body.roll, end, 0, 0, s * 0.28, 5 * g, s * 0.66, -5 * g, follow, 3 * g, pose, -2, hold, -1, end, 0);
        curve(a.torso.bend, end, 0, 0, s * 0.35, -14, s, -2, pose, -18, hold, -14, end, 0);
        // (la cabeza va al revés que el cuerpo: positivo = a la derecha. Se adelanta a la vuelta y al final mira al frente)
        curve(a.head.yaw, end, 0, 0, s * 0.2, -26, s * 0.8, -12, follow, 14, pose, 26, hold, 24, end, 0);

        arm(a.rightArm, end, new double[][] { { 0, SpinAnimations.CHARGE_RIGHT_ARM_PITCH, 0, SpinAnimations.CHARGE_RIGHT_ARM_ROLL, 0 },
                { s * 0.2, 34, 0, 80, 16 }, { s * 0.6, 8, 0, 85, 4 }, { s, -22, 0, 80, 6 }, { follow, -42, -4, 64, 16 },
                { pose, -62, 36, 4, 78 }, { hold, -58, 34, 6, 74 }, { end, 0, 0, 0, 0 } });
        curve(a.rightItem.pitch, end, 0, 0, s * 0.22, -66, s * 0.6, -80, s, -76, pose, -26, hold, -24, end, 0);
        arm(a.leftArm, end, new double[][] { { 0, SpinAnimations.CHARGE_LEFT_ARM_PITCH, 0, SpinAnimations.CHARGE_LEFT_ARM_ROLL, 0 },
                { s * 0.25, -34, 0, -54, 48 }, { s * 0.65, 18, 0, -70, 22 }, { s, 14, 0, -62, 28 },
                { pose, -44, 32, -6, 72 }, { hold, -42, 30, -8, 68 }, { end, 0, 0, 0, 0 } });

        // Piernas: {tick, pitch, roll, rodilla}
        if (great) {
            leg(a.leftLeg, end, new double[][] { { 0, SpinAnimations.CHARGE_LEFT_LEG, 0, 0 }, { s * 0.22, -52, -4, 82 }, { s * 0.5, -32, -3, 46 },
                    { s * 0.78, -54, -4, 84 }, { follow, -66, -6, 66 }, { pose, -88, -8, 39 }, { hold, -85, -8, 42 }, { end, 0, 0, 0 } });
            leg(a.rightLeg, end, new double[][] { { 0, SpinAnimations.CHARGE_RIGHT_LEG, 0, 0 }, { s * 0.22, 34, 16, 8 }, { s * 0.5, 16, 8, 30 },
                    { s * 0.78, 34, 16, 8 }, { follow, 26, 12, 20 }, { pose, 24, 9, 30 }, { hold, 24, 9, 30 }, { end, 0, 0, 0 } });
        } else {
            leg(a.leftLeg, end, new double[][] { { 0, SpinAnimations.CHARGE_LEFT_LEG, 0, 0 }, { s * 0.4, -52, -4, 80 }, { follow, -62, -6, 66 },
                    { pose, -88, -8, 39 }, { hold, -85, -8, 42 }, { end, 0, 0, 0 } });
            leg(a.rightLeg, end, new double[][] { { 0, SpinAnimations.CHARGE_RIGHT_LEG, 0, 0 }, { s * 0.4, 34, 16, 8 }, { follow, 26, 12, 20 },
                    { pose, 24, 9, 30 }, { hold, 24, 9, 30 }, { end, 0, 0, 0 } });
        }
    }

    // EN EL AIRE: todo el cuerpo ladeado, los dos brazos abiertos en una sola diagonal (la espada abajo a la derecha, el otro brazo arriba a la
    // izquierda) y las piernas juntas y recogidas, colgando por detrás del giro. El gran giro se encoge en la primera vuelta y se estira en
    // la segunda. Si toca el suelo antes de acabar, SpinAnimator pasa a la del suelo por el mismo tick
    private static void air(KeyframeAnimation.AnimationBuilder a, int spin, boolean great, int end) {
        double s = spin;
        double follow = spin + 1;
        double pose = spin + SETTLE;
        double hold = end - RETURN;
        double tuck = great ? 1.0 : 0.0;

        curve(a.body.y, end, 0, SpinAnimations.CHARGE_BODY_DROP, s * 0.3, 0.05, s, 0.02, end, 0);
        curve(a.body.pitch, end, 0, SpinAnimations.CHARGE_BODY_PITCH, s * 0.35, -10, s, -4, pose, -8, end, 0);
        curve(a.body.roll, end, 0, 0, s * 0.25, -AIR_TILT * 1.12, s * 0.6, -AIR_TILT * 0.9, follow, -AIR_TILT * 1.05, pose, -AIR_TILT * 0.7, hold, -AIR_TILT * 0.5, end, 0);
        curve(a.torso.bend, end, 0, 0, s * 0.35, -16, s, -4, pose, -10, end, 0);
        curve(a.head.yaw, end, 0, 0, s * 0.2, -28, s * 0.8, -12, follow, 14, pose, 18, end, 0);

        arm(a.rightArm, end, new double[][] { { 0, SpinAnimations.CHARGE_RIGHT_ARM_PITCH, 0, SpinAnimations.CHARGE_RIGHT_ARM_ROLL, 0 },
                { s * 0.2, 32, 0, 86, 18 }, { s * 0.6, 6, 0, 92, 2 }, { follow, -20, 0, 90, 4 }, { pose, -34, 0, 74, 24 },
                { hold, -30, 0, 62, 30 }, { end, 0, 0, 0, 0 } });
        curve(a.rightItem.pitch, end, 0, 0, s * 0.22, -68, s * 0.6, -82, pose, -78, hold, -66, end, 0);
        arm(a.leftArm, end, new double[][] { { 0, SpinAnimations.CHARGE_LEFT_ARM_PITCH, 0, SpinAnimations.CHARGE_LEFT_ARM_ROLL, 0 },
                { s * 0.25, -26, 0, -72, 40 }, { s * 0.6, 12, 0, -92, 20 }, { follow, 24, 0, -98, 26 }, { pose, 8, 0, -80, 46 },
                { hold, 2, 0, -66, 48 }, { end, 0, 0, 0, 0 } });

        leg(a.leftLeg, end, new double[][] { { 0, SpinAnimations.CHARGE_LEFT_LEG, 0, 0 }, { s * 0.35, -44 - 26 * tuck, 3, 72 + 26 * tuck },
                { s * 0.8, -40, 5, 58 }, { follow, -34, 5, 50 }, { pose, -50, 1, 76 }, { hold, -40, 0, 60 }, { end, 0, 0, 0 } });
        leg(a.rightLeg, end, new double[][] { { 0, SpinAnimations.CHARGE_RIGHT_LEG, 0, 0 }, { s * 0.35, -20 - 34 * tuck, -2, 78 + 20 * tuck },
                { s * 0.8, -6, -5, 84 }, { follow, 6, -5, 70 }, { pose, -8, 1, 88 }, { hold, 2, 2, 54 }, { end, 0, 0, 0 } });
    }

    // Un brazo por poses {tick, pitch, yaw, roll, codo} y una pierna por poses {tick, pitch, roll, rodilla}
    private static void arm(StateCollection arm, int end, double[][] poses) {
        column(arm.pitch, end, poses, 1, 1.0);
        column(arm.yaw, end, poses, 2, 1.0);
        column(arm.roll, end, poses, 3, 1.0);
        column(arm.bend, end, poses, 4, AB);
    }

    private static void leg(StateCollection leg, int end, double[][] poses) {
        column(leg.pitch, end, poses, 1, 1.0);
        column(leg.roll, end, poses, 2, 1.0);
        column(leg.bend, end, poses, 3, 1.0);
    }

    private static void column(State axis, int end, double[][] poses, int index, double scale) {
        double[][] points = new double[poses.length][];
        for (int i = 0; i < poses.length; i++) {
            points[i] = new double[] { poses[i][0], poses[i][index] * scale };
        }
        bake(axis, end, points);
    }

    // Un eje por parejas tick, valor
    private static void curve(State axis, int end, double... pairs) {
        double[][] points = new double[pairs.length / 2][];
        for (int i = 0; i < points.length; i++) {
            points[i] = new double[] { pairs[i * 2], pairs[i * 2 + 1] };
        }
        bake(axis, end, points);
    }

    private static void bake(State axis, int end, double[][] points) {
        for (int t = 0; t <= end; t++) {
            SpinAnimations.key(axis, t, sample(points, t), Ease.LINEAR);
        }
    }

    // El valor en "t" de la curva suave que pasa por los puntos (cúbica de Hermite): en cada punto conserva la velocidad que traía, salvo en
    // los máximos y mínimos, donde se para (así nunca se pasa de los valores escritos)
    private static double sample(double[][] p, double t) {
        int last = p.length - 1;
        if (t <= p[0][0]) {
            return p[0][1];
        }
        if (t >= p[last][0]) {
            return p[last][1];
        }
        int i = 0;
        while (t > p[i + 1][0]) {
            i++;
        }
        double width = p[i + 1][0] - p[i][0];
        double x = (t - p[i][0]) / width;
        double x2 = x * x;
        double x3 = x2 * x;
        return (2 * x3 - 3 * x2 + 1) * p[i][1] + (x3 - 2 * x2 + x) * width * slope(p, i) + (-2 * x3 + 3 * x2) * p[i + 1][1]
                + (x3 - x2) * width * slope(p, i + 1);
    }

    private static double slope(double[][] p, int i) {
        if (i == 0 || i == p.length - 1) {
            return 0.0;
        }
        double before = (p[i][1] - p[i - 1][1]) / (p[i][0] - p[i - 1][0]);
        double after = (p[i + 1][1] - p[i][1]) / (p[i + 1][0] - p[i][0]);
        return before * after <= 0.0 ? 0.0 : 2.0 * before * after / (before + after);
    }
}
