package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.AnimationBuilder;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection;
import dev.kosmx.playerAnim.core.util.Ease;

// QUITARSE AL ZOMBI DE LA CABEZA, una animación por arma (ver ShakeOff). Todas empiezan con las manos arriba, forcejeando con él, y llegan al impacto
// en el tick en que sale despedido. El arma, el brazo, la estela (SwingTrails) y el enemigo van hacia el mismo sitio: los tajos llevan arco y los
// empujones rectos, estela recta. La hoja la dirige BladeRig
final class ShakeAnimations {
    private static final Map<Integer, KeyframeAnimation> CACHE = new ConcurrentHashMap<>();

    private ShakeAnimations() {
    }

    static KeyframeAnimation of(Strike strike, boolean left) {
        return CACHE.computeIfAbsent(strike.ordinal() * 2 + (left ? 1 : 0), k -> SpinAnimations.build(
                strike.name().toLowerCase() + (left ? "_left" : "_right"), strike.length, false, a -> {
                    animate(a, strike, left);
                    BladeRig.apply(a, strike, left);
                }));
    }

    private static void animate(AnimationBuilder a, Strike strike, boolean left) {
        double m = left ? -1.0 : 1.0;
        StateCollection main = left ? a.leftArm : a.rightArm;
        StateCollection other = left ? a.rightArm : a.leftArm;
        StateCollection mainLeg = left ? a.leftLeg : a.rightLeg;
        StateCollection otherLeg = left ? a.rightLeg : a.leftLeg;
        int hit = strike.impact;
        int end = strike.length;
        // Forcejeando: los dos brazos arriba, agarrándole
        arm(main, 0, -158, -6 * m, 0, 48, Ease.OUTQUAD);
        arm(other, 0, -158, 6 * m, 0, 48, Ease.OUTQUAD);
        body(a, 0, 0, 0, 0, 0, Ease.OUTQUAD);
        leg(mainLeg, 0, 0, 8, Ease.OUTQUAD);
        leg(otherLeg, 0, 0, 8, Ease.OUTQUAD);
        key(a.head.pitch, 0, 0, Ease.OUTQUAD);
        switch (strike) {
            // ESPADA: la mano libre le empuja la cara hacia arriba mientras la espada baja al costado contrario; se despega y un tajo ascendente, de
            // abajo a un lado hasta arriba al otro, se lo lleva por delante
            case SHAKE_SWORD -> {
                arm(main, 4, -44, -72 * m, -10 * m, 62, Ease.INQUAD);
                arm(main, hit, -128, 2 * m, 0, 6, Ease.OUTQUAD);
                arm(main, hit + 3, -158, 62 * m, 12 * m, 12, Ease.OUTBACK);
                arm(other, 4, -172, 4 * m, 0, 14, Ease.INQUAD);
                arm(other, hit, -96, 26 * m, -40 * m, 40, Ease.OUTQUAD);
                arm(other, hit + 3, -20, 0, -62 * m, 34, Ease.OUTBACK);
                body(a, 4, 30 * m, -16, -0.2, 0.0, Ease.INQUAD);
                body(a, hit, -10 * m, 4, -0.04, -0.05, Ease.OUTQUAD);
                body(a, hit + 3, -36 * m, 10, 0.0, -0.05, Ease.OUTBACK);
                leg(mainLeg, 4, 14, 46, Ease.INQUAD);
                leg(otherLeg, 4, -30, 52, Ease.INQUAD);
                leg(mainLeg, hit + 1, 24, 12, Ease.OUTQUAD);
                leg(otherLeg, hit + 1, -22, 26, Ease.OUTQUAD);
                key(a.head.pitch, hit, -24, Ease.OUTQUAD);
            }
            // HACHA: lo engancha por detrás de la cabeza, se arquea hacia atrás y, doblándose entero, lo estampa contra el suelo delante
            case SHAKE_AXE -> {
                arm(main, 5, -192, 10 * m, 0, 62, Ease.INQUAD);
                arm(main, hit, -106, -4 * m, 0, 4, Ease.OUTQUAD);
                arm(main, hit + 4, -48, -8 * m, 0, 8, Ease.LINEAR);
                arm(other, 5, -176, -8 * m, 0, 56, Ease.INQUAD);
                arm(other, hit, -70, 10 * m, 0, 20, Ease.OUTQUAD);
                arm(other, hit + 4, 24, 0, -34 * m, 26, Ease.LINEAR);
                body(a, 5, -8 * m, 16, 0.0, 0.1, Ease.INQUAD);
                body(a, hit, 6 * m, -30, -0.2, -0.18, Ease.OUTQUAD);
                body(a, hit + 4, 8 * m, -42, -0.3, -0.2, Ease.LINEAR);
                leg(mainLeg, 5, -14, 30, Ease.INQUAD);
                leg(otherLeg, 5, 6, 14, Ease.INQUAD);
                leg(mainLeg, hit + 1, 4, 34, Ease.OUTQUAD);
                leg(otherLeg, hit + 1, -62, 54, Ease.OUTQUAD);
            }
            // MAZO: se encoge hasta casi sentarse, con el mazo abajo entre las piernas, y revienta hacia arriba estirándose de puntillas
            case SHAKE_MACE -> {
                arm(main, 6, -18, 8 * m, 0, 22, Ease.INCUBIC);
                arm(main, hit, -116, 0, 0, 4, Ease.OUTQUAD);
                arm(main, hit + 4, -152, -4 * m, 0, 10, Ease.OUTBACK);
                arm(other, 6, -22, 24 * m, 0, 30, Ease.INCUBIC);
                arm(other, hit, -112, 14 * m, 0, 10, Ease.OUTQUAD);
                arm(other, hit + 4, -148, 12 * m, 0, 16, Ease.OUTBACK);
                body(a, 6, 0, -14, -0.16, 0.06, Ease.INCUBIC);
                body(a, hit, 0, 4, 0.04, 0.0, Ease.OUTQUAD);
                body(a, hit + 4, 0, 14, 0.08, 0.05, Ease.OUTBACK);
                leg(mainLeg, 6, -16, 66, Ease.INCUBIC);
                leg(otherLeg, 6, -46, 70, Ease.INCUBIC);
                leg(mainLeg, hit, 10, 6, Ease.OUTQUAD);
                leg(otherLeg, hit, -8, 6, Ease.OUTQUAD);
                key(a.head.pitch, 6, 20, Ease.INCUBIC);
                key(a.head.pitch, hit + 2, -42, Ease.OUTQUAD);
            }
            // TRIDENTE: baja el asta al costado, lo ensarta por debajo con una estocada recta hacia arriba y adelante, como con una horca, y lo lanza
            case SHAKE_TRIDENT -> {
                arm(main, 5, -32, 14 * m, 0, 86, Ease.INCUBIC);
                arm(main, hit, -124, -4 * m, 0, 2, Ease.OUTCUBIC);
                arm(main, hit + 4, -104, -4 * m, 0, 6, Ease.OUTQUAD);
                arm(other, 5, -58, 26 * m, 0, 60, Ease.INCUBIC);
                arm(other, hit, -118, 16 * m, 0, 20, Ease.OUTCUBIC);
                arm(other, hit + 4, -98, 16 * m, 0, 24, Ease.OUTQUAD);
                body(a, 5, -26 * m, 8, -0.24, 0.16, Ease.INCUBIC);
                body(a, hit, 14 * m, -16, -0.1, -0.24, Ease.OUTCUBIC);
                body(a, hit + 4, 12 * m, -20, -0.14, -0.26, Ease.OUTQUAD);
                leg(mainLeg, 5, 20, 54, Ease.INCUBIC);
                leg(otherLeg, 5, -24, 50, Ease.INCUBIC);
                leg(mainLeg, hit, 24, 12, Ease.OUTCUBIC);
                leg(otherLeg, hit, -50, 56, Ease.OUTCUBIC);
            }
            // PICO: se lo clava por encima del hombro, lo arranca de un tirón girando el tronco y lo deja caer a un lado
            case SHAKE_PICK -> {
                arm(main, 5, -188, 30 * m, 0, 74, Ease.INQUAD);
                arm(main, hit, -106, -8 * m, 0, 8, Ease.OUTQUAD);
                arm(main, hit + 4, -46, -42 * m, 0, 20, Ease.LINEAR);
                arm(other, 5, -172, 34 * m, 0, 78, Ease.INQUAD);
                arm(other, hit, -100, 6 * m, 0, 24, Ease.OUTQUAD);
                arm(other, hit + 4, -42, -28 * m, 0, 30, Ease.LINEAR);
                body(a, 5, -34 * m, 10, -0.04, 0.06, Ease.INQUAD);
                body(a, hit, 10 * m, -22, -0.16, -0.1, Ease.OUTQUAD);
                body(a, hit + 4, 44 * m, -32, -0.24, -0.06, Ease.LINEAR);
                leg(mainLeg, 5, 12, 34, Ease.INQUAD);
                leg(otherLeg, 5, -10, 20, Ease.INQUAD);
                leg(mainLeg, hit + 1, 2, 26, Ease.OUTQUAD);
                leg(otherLeg, hit + 1, -52, 50, Ease.OUTQUAD);
            }
            // PALA: agacha la cabeza de lado y le da un palazo de plano, alto y de lado a lado: sale despedido por el costado
            case SHAKE_SHOVEL -> {
                arm(main, 4, -112, 74 * m, 0, 40, Ease.INQUAD);
                arm(main, hit, -122, 0, 0, 6, Ease.OUTQUAD);
                arm(main, hit + 3, -112, -70 * m, 0, 12, Ease.OUTBACK);
                arm(other, 4, -104, 56 * m, 0, 60, Ease.INQUAD);
                arm(other, hit, -112, 14 * m, 0, 26, Ease.OUTQUAD);
                arm(other, hit + 3, -100, -46 * m, 0, 34, Ease.OUTBACK);
                body(a, 4, -42 * m, -6, -0.16, 0.0, Ease.INQUAD);
                body(a, hit, 6 * m, -10, -0.14, -0.06, Ease.OUTQUAD);
                body(a, hit + 3, 46 * m, -8, -0.12, -0.06, Ease.OUTBACK);
                key(a.body.roll, 0, 0, Ease.LINEAR);
                key(a.body.roll, 4, -12 * m, Ease.INQUAD);
                key(a.body.roll, hit + 1, 12 * m, Ease.OUTBACK);
                key(a.body.roll, end, 0, Ease.INOUTSINE);
                leg(mainLeg, 4, 10, 46, Ease.INQUAD);
                leg(otherLeg, 4, -26, 46, Ease.INQUAD);
                leg(mainLeg, hit + 1, 30, 20, Ease.OUTQUAD);
                leg(otherLeg, hit + 1, -26, 44, Ease.OUTQUAD);
            }
            // AZADA: lo engancha por el cuello y da una vuelta entera con él colgando; al cerrarla sale lanzado por la inercia
            case SHAKE_HOE -> {
                arm(main, 3, -148, 40 * m, 0, 40, Ease.INOUTSINE);
                arm(main, hit, -106, 8 * m, 0, 4, Ease.OUTQUAD);
                arm(main, hit + 3, -92, -46 * m, 0, 10, Ease.OUTBACK);
                arm(other, 3, -140, 30 * m, 0, 60, Ease.INOUTSINE);
                arm(other, hit, -60, 0, -52 * m, 24, Ease.OUTQUAD);
                arm(other, hit + 3, -28, 0, -70 * m, 20, Ease.OUTBACK);
                key(a.body.yaw, 3, -46 * m, Ease.INQUAD);
                key(a.body.yaw, hit, 360 * m, Ease.LINEAR);
                key(a.body.yaw, hit, 0, Ease.OUTQUAD);
                key(a.body.yaw, hit + 3, 34 * m, Ease.OUTBACK);
                key(a.body.pitch, 3, 6, Ease.INQUAD);
                key(a.body.pitch, hit, -10, Ease.OUTQUAD);
                key(a.body.y, 3, -0.16, Ease.INQUAD);
                key(a.body.y, hit, -0.1, Ease.OUTQUAD);
                leg(mainLeg, 3, 8, 40, Ease.INOUTSINE);
                leg(otherLeg, 3, -14, 40, Ease.INOUTSINE);
                leg(mainLeg, 7, -26, 64, Ease.INOUTSINE);
                leg(otherLeg, 7, 10, 20, Ease.INOUTSINE);
                leg(mainLeg, hit, 28, 18, Ease.OUTQUAD);
                leg(otherLeg, hit, -30, 46, Ease.OUTQUAD);
            }
            // ESCUDO: mete el escudo entre los dos, se hunde detrás de él y lo empuja recto hacia delante y arriba con todo el cuerpo. (El brazo del
            // escudo es el otro, o el principal si va en esa mano: se mueven los dos)
            case SHAKE_SHIELD -> {
                arm(other, 4, -104, 34 * m, 0, 104, Ease.INCUBIC);
                arm(other, hit, -112, 8 * m, 0, 6, Ease.OUTCUBIC);
                arm(other, hit + 4, -96, 10 * m, 0, 16, Ease.OUTQUAD);
                arm(main, 4, -96, -34 * m, 0, 108, Ease.INCUBIC);
                arm(main, hit, -106, -10 * m, 0, 12, Ease.OUTCUBIC);
                arm(main, hit + 4, -84, -12 * m, 0, 26, Ease.OUTQUAD);
                body(a, 4, 0, 10, -0.28, 0.16, Ease.INCUBIC);
                body(a, hit, 0, -20, -0.08, -0.28, Ease.OUTCUBIC);
                body(a, hit + 4, 0, -16, -0.08, -0.26, Ease.OUTQUAD);
                leg(mainLeg, 4, 8, 70, Ease.INCUBIC);
                leg(otherLeg, 4, -36, 74, Ease.INCUBIC);
                leg(mainLeg, hit, 24, 12, Ease.OUTCUBIC);
                leg(otherLeg, hit, -42, 52, Ease.OUTCUBIC);
            }
            // ARCO O BALLESTA: lo agarra por los dos extremos como una barra, se lo pone en el pecho y lo aparta de un empujón recto
            case SHAKE_BOW -> {
                arm(main, 4, -122, -22 * m, 0, 104, Ease.INCUBIC);
                arm(main, hit, -102, -12 * m, 0, 6, Ease.OUTCUBIC);
                arm(main, hit + 4, -88, -10 * m, 0, 14, Ease.OUTQUAD);
                arm(other, 4, -122, 22 * m, 0, 104, Ease.INCUBIC);
                arm(other, hit, -102, 12 * m, 0, 6, Ease.OUTCUBIC);
                arm(other, hit + 4, -88, 10 * m, 0, 14, Ease.OUTQUAD);
                body(a, 4, 0, 12, -0.12, 0.12, Ease.INCUBIC);
                body(a, hit, 0, -16, -0.1, -0.2, Ease.OUTCUBIC);
                body(a, hit + 4, 0, -12, -0.08, -0.18, Ease.OUTQUAD);
                leg(mainLeg, 4, -6, 34, Ease.INCUBIC);
                leg(otherLeg, 4, -16, 34, Ease.INCUBIC);
                leg(mainLeg, hit, 20, 12, Ease.OUTCUBIC);
                leg(otherLeg, hit, -36, 46, Ease.OUTCUBIC);
            }
            // A MANO: la llave de judo. Le agarra los brazos, mete la cadera doblando las rodillas y se lo echa por encima del hombro al suelo
            default -> {
                arm(main, 5, -178, 12 * m, 0, 84, Ease.INQUAD);
                arm(main, hit, -112, -14 * m, 0, 16, Ease.OUTQUAD);
                arm(main, hit + 4, -92, -24 * m, 0, 20, Ease.LINEAR);
                arm(other, 5, -174, -10 * m, 0, 84, Ease.INQUAD);
                arm(other, hit, -110, 10 * m, 0, 20, Ease.OUTQUAD);
                arm(other, hit + 4, -88, -16 * m, 0, 26, Ease.LINEAR);
                body(a, 5, -18 * m, 8, -0.26, 0.1, Ease.INQUAD);
                body(a, hit, 10 * m, -36, -0.16, -0.06, Ease.OUTQUAD);
                body(a, hit + 4, 22 * m, -48, -0.22, -0.02, Ease.LINEAR);
                leg(mainLeg, 5, -22, 78, Ease.INQUAD);
                leg(otherLeg, 5, -30, 78, Ease.INQUAD);
                leg(mainLeg, hit, -14, 30, Ease.OUTQUAD);
                leg(otherLeg, hit, -62, 46, Ease.OUTQUAD);
                leg(mainLeg, hit + 4, -24, 32, Ease.LINEAR);
                leg(otherLeg, hit + 4, -76, 50, Ease.LINEAR);
                key(a.head.pitch, hit, 20, Ease.OUTQUAD);
            }
        }
        // Y vuelve a estar de pie, con las manos a los lados
        arm(main, end, -12, 0, 0, 14, Ease.INOUTSINE);
        arm(other, end, -12, 0, 0, 14, Ease.INOUTSINE);
        body(a, end, 0, 0, 0, 0, Ease.INOUTSINE);
        leg(mainLeg, end, 0, 0, Ease.INOUTSINE);
        leg(otherLeg, end, 0, 0, Ease.INOUTSINE);
        key(a.head.pitch, end, 0, Ease.INOUTSINE);
    }

    private static void arm(StateCollection arm, int tick, double pitch, double yaw, double roll, double elbow, Ease ease) {
        key(arm.pitch, tick, pitch, ease);
        key(arm.yaw, tick, yaw, ease);
        key(arm.roll, tick, roll, ease);
        key(arm.bend, tick, elbow * Taijutsu.ARM_BEND, ease);
    }

    // El cuerpo entero: giro, inclinación (negativa = hacia delante), altura y avance en bloques (negativo = hacia delante)
    private static void body(AnimationBuilder a, int tick, double yaw, double pitch, double y, double z, Ease ease) {
        key(a.body.yaw, tick, yaw, ease);
        key(a.body.pitch, tick, pitch, ease);
        key(a.body.y, tick, y, ease);
        key(a.body.z, tick, z, ease);
    }

    private static void leg(StateCollection leg, int tick, double pitch, double knee, Ease ease) {
        key(leg.pitch, tick, pitch, ease);
        key(leg.bend, tick, knee, ease);
    }
}
