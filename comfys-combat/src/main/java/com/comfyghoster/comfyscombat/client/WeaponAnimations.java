package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.build;
import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import java.util.HashMap;
import java.util.Map;

import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.AnimationBuilder;
import dev.kosmx.playerAnim.core.util.Ease;

// Las animaciones de los golpes de espada (mismo sistema y piezas que SpinAnimations y FistAnimations: mira en SpinAnimations
// qué significa cada ángulo). La espada va en el brazo principal: se escribe todo para un diestro (espada en el brazo derecho)
// y para un zurdo se espeja, con "m" = -1 (los giros hacia los lados cambian de signo y los brazos se cambian de sitio).
// Lado "positivo" en el brazo derecho: yaw positivo = hacia fuera (a la derecha); en el torso, yaw positivo = girar a la
// izquierda. La ráfaga de esgrima es la excepción: ahí los ángulos son direcciones del mundo ("izquierda" positiva), iguales
// para diestros y zurdos.
// Los grados están calculados a mano: si algo sale al revés en el juego, basta con cambiar el signo del número.
public final class WeaponAnimations {
    // Postura de combate con espada entre golpes: espada delante y algo baja, el otro brazo en guardia, un poco encorvado
    private static final double STANCE_ARM_PITCH = -60;
    private static final double STANCE_ARM_YAW = -10;
    private static final double STANCE_OTHER_PITCH = -35;
    private static final double STANCE_OTHER_YAW = 20;
    private static final double STANCE_LEAN = -5;

    // Hacia dónde apunta la hoja cuando va alineada con el brazo (en grados de rotación del objeto). Con el brazo estirado hacia
    // delante la hoja, tal como la sujeta Minecraft, apunta hacia arriba y atrás: para que la punta mire al enemigo hay que
    // girarla unos 135°. Con +135 salía al revés en el juego (la punta miraba hacia ATRÁS, confirmado por el usuario en la
    // ráfaga y en la estocada del salto), así que va con el signo contrario
    private static final double BLADE_ALIGNED = -80;

    // Cada combo y golpe tiene su propia animación (con su propio movimiento de cuerpo, ver BodyMotion): se construyen la primera
    // vez que hacen falta. La clave junta golpe, combo, número de golpe y mano
    private static final Map<Long, KeyframeAnimation> CACHE = new HashMap<>();

    private WeaponAnimations() {
    }

    public static KeyframeAnimation of(Strike strike, boolean leftHanded) {
        return of(strike, leftHanded, -1, 0);
    }

    // El golpe "step" del combo "combo" (combo -1 = sin combo: valores por defecto)
    public static KeyframeAnimation of(Strike strike, boolean leftHanded, int combo, int step) {
        if (strike.kind != Strike.Kind.SWORD) {
            return null;
        }
        long key = ((long) strike.ordinal() << 24) | ((long) (combo + 1) << 12) | ((long) step << 1) | (leftHanded ? 1L : 0L);
        return CACHE.computeIfAbsent(key, k -> create(strike, leftHanded, combo, step));
    }

    private static KeyframeAnimation create(Strike strike, boolean leftHanded, int combo, int step) {
        double m = leftHanded ? -1.0 : 1.0;
        String name = strike.name().toLowerCase() + (leftHanded ? "_left" : "_right") + "_" + combo + "_" + step;
        return build(name, strike.length, false, a -> {
            var main = leftHanded ? a.leftArm : a.rightArm;
            var other = leftHanded ? a.rightArm : a.leftArm;
            // La pierna del lado de la espada y la del otro lado
            var mainLeg = leftHanded ? a.leftLeg : a.rightLeg;
            var otherLeg = leftHanded ? a.rightLeg : a.leftLeg;
            stance(a, main, other, 0, Ease.LINEAR, m);
            int end = strike.length;
            switch (strike) {
                // Tajo de derecha a izquierda: la espada sale abierta por el lado de la mano y cruza por delante
                // Barrido largo: se abre atrás (tick 1), el golpe llega justo al cruzar por delante (tick 3, el centro) y sigue
                // hasta el otro lado (tick 5), todo en un solo movimiento
                case SLASH_R -> {
                    key(main.pitch, 1, -80, Ease.OUTQUAD);
                    key(main.pitch, 3, -98, Ease.LINEAR);
                    key(main.pitch, 5, -100, Ease.OUTCUBIC);
                    key(main.pitch, 6, -100, Ease.LINEAR);
                    key(main.yaw, 1, 100 * m, Ease.OUTQUAD);
                    key(main.yaw, 3, 0, Ease.LINEAR);
                    key(main.yaw, 5, -100 * m, Ease.OUTCUBIC);
                    key(main.yaw, 6, -100 * m, Ease.LINEAR);
                    key(main.roll, 0, 0, Ease.LINEAR);
                    key(main.roll, 1, 25 * m, Ease.OUTQUAD);
                    key(main.roll, 5, 0, Ease.OUTCUBIC);
                    key(main.roll, end, 0, Ease.INOUTSINE);
                    key(a.body.yaw, 1, -40 * m, Ease.OUTQUAD);
                    key(a.body.yaw, 3, 4 * m, Ease.LINEAR);
                    key(a.body.yaw, 5, 48 * m, Ease.OUTCUBIC);
                    key(a.body.yaw, 6, 48 * m, Ease.LINEAR);
                }
                // Revés: de dentro hacia fuera, con el codo abriéndose
                case SLASH_L -> {
                    key(main.pitch, 1, -85, Ease.OUTQUAD);
                    key(main.pitch, 3, -98, Ease.LINEAR);
                    key(main.pitch, 5, -100, Ease.OUTCUBIC);
                    key(main.pitch, 6, -100, Ease.LINEAR);
                    key(main.yaw, 1, -90 * m, Ease.OUTQUAD);
                    key(main.yaw, 3, 0, Ease.LINEAR);
                    key(main.yaw, 5, 105 * m, Ease.OUTCUBIC);
                    key(main.yaw, 6, 105 * m, Ease.LINEAR);
                    key(main.roll, 0, 0, Ease.LINEAR);
                    key(main.roll, 5, 18 * m, Ease.OUTCUBIC);
                    key(main.roll, end, 0, Ease.INOUTSINE);
                    key(a.body.yaw, 1, 36 * m, Ease.OUTQUAD);
                    key(a.body.yaw, 3, -4 * m, Ease.LINEAR);
                    key(a.body.yaw, 5, -46 * m, Ease.OUTCUBIC);
                    key(a.body.yaw, 6, -46 * m, Ease.LINEAR);
                }
                // Tajo desde arriba: las dos manos suben la espada echándose atrás y bajan con todo el cuerpo
                case OVERHEAD -> {
                    key(main.pitch, 2, -170, Ease.OUTQUAD);
                    key(main.pitch, 5, -55, Ease.INCUBIC);
                    key(main.pitch, 7, -55, Ease.LINEAR);
                    key(main.yaw, 2, -5 * m, Ease.OUTQUAD);
                    key(main.yaw, 5, -8 * m, Ease.INCUBIC);
                    key(main.yaw, 7, -8 * m, Ease.LINEAR);
                    key(other.pitch, 2, -150, Ease.OUTQUAD);
                    key(other.pitch, 5, -60, Ease.INCUBIC);
                    key(other.pitch, 7, -60, Ease.LINEAR);
                    key(other.yaw, 2, 10 * m, Ease.OUTQUAD);
                    key(other.yaw, 5, 12 * m, Ease.INCUBIC);
                    key(other.yaw, 7, 12 * m, Ease.LINEAR);
                    key(a.body.pitch, 2, 10, Ease.OUTQUAD);
                    key(a.body.pitch, 5, -22, Ease.INCUBIC);
                    key(a.body.pitch, 7, -22, Ease.LINEAR);
                    key(a.body.y, 0, 0, Ease.LINEAR);
                    key(a.body.y, 5, -0.1, Ease.INCUBIC);
                    key(a.body.y, 7, -0.1, Ease.LINEAR);
                    key(a.body.y, end, 0, Ease.INOUTSINE);
                }
                // Tajo ascendente: se agacha con la espada abajo y la sube de golpe hasta arriba, levantándose
                case RISING_SLASH -> {
                    key(main.pitch, 2, -20, Ease.OUTQUAD);
                    key(main.pitch, 4, -165, Ease.OUTCUBIC);
                    key(main.pitch, 6, -160, Ease.LINEAR);
                    key(main.yaw, 2, -15 * m, Ease.OUTQUAD);
                    key(main.yaw, 4, -5 * m, Ease.OUTCUBIC);
                    key(main.yaw, 6, -5 * m, Ease.LINEAR);
                    key(a.body.pitch, 2, -14, Ease.OUTQUAD);
                    key(a.body.pitch, 4, 8, Ease.OUTCUBIC);
                    key(a.body.pitch, 6, 8, Ease.LINEAR);
                    key(a.body.yaw, 2, -15 * m, Ease.OUTQUAD);
                    key(a.body.yaw, 4, 15 * m, Ease.OUTCUBIC);
                    key(a.body.yaw, 6, 15 * m, Ease.LINEAR);
                    key(a.body.y, 0, 0, Ease.LINEAR);
                    key(a.body.y, 2, -0.12, Ease.OUTQUAD);
                    key(a.body.y, 4, 0.04, Ease.OUTCUBIC);
                    key(a.body.y, 6, 0.04, Ease.LINEAR);
                    key(a.body.y, end, 0, Ease.INOUTSINE);
                    // Agachado, las piernas se abren para que los pies no se hundan en el suelo
                    key(mainLeg.pitch, 0, 0, Ease.LINEAR);
                    key(mainLeg.pitch, 2, 25, Ease.OUTQUAD);
                    key(mainLeg.pitch, 4, 0, Ease.OUTCUBIC);
                    key(mainLeg.pitch, end, 0, Ease.LINEAR);
                    key(otherLeg.pitch, 0, 0, Ease.LINEAR);
                    key(otherLeg.pitch, 2, -25, Ease.OUTQUAD);
                    key(otherLeg.pitch, 4, 0, Ease.OUTCUBIC);
                    key(otherLeg.pitch, end, 0, Ease.LINEAR);
                }
                // Estocada: el brazo se echa atrás con el hombro y sale recto
                case THRUST -> {
                    key(main.pitch, 1, -55, Ease.OUTQUAD);
                    key(main.pitch, 3, -95, Ease.OUTCUBIC);
                    key(main.pitch, 5, -95, Ease.LINEAR);
                    key(main.yaw, 1, -5 * m, Ease.OUTQUAD);
                    key(main.yaw, 3, -2 * m, Ease.OUTCUBIC);
                    key(main.yaw, 5, -2 * m, Ease.LINEAR);
                    key(a.body.yaw, 1, -22 * m, Ease.OUTQUAD);
                    key(a.body.yaw, 3, 28 * m, Ease.OUTCUBIC);
                    key(a.body.yaw, 5, 28 * m, Ease.LINEAR);
                    key(a.body.pitch, 3, -12, Ease.OUTCUBIC);
                    key(a.body.pitch, 5, -12, Ease.LINEAR);
                }
                // Estocada con zancada: baja y se lanza hacia delante con la pierna contraria
                case LUNGE_STAB -> {
                    key(main.pitch, 2, -50, Ease.OUTQUAD);
                    key(main.pitch, 4, -92, Ease.OUTCUBIC);
                    key(main.pitch, 6, -92, Ease.LINEAR);
                    key(main.yaw, 2, -5 * m, Ease.OUTQUAD);
                    key(main.yaw, 4, -2 * m, Ease.OUTCUBIC);
                    key(main.yaw, 6, -2 * m, Ease.LINEAR);
                    key(a.body.yaw, 2, -25 * m, Ease.OUTQUAD);
                    key(a.body.yaw, 4, 30 * m, Ease.OUTCUBIC);
                    key(a.body.yaw, 6, 30 * m, Ease.LINEAR);
                    key(a.body.pitch, 2, -4, Ease.OUTQUAD);
                    key(a.body.pitch, 4, -18, Ease.OUTCUBIC);
                    key(a.body.pitch, 6, -18, Ease.LINEAR);
                    key(a.body.y, 0, 0, Ease.LINEAR);
                    key(a.body.y, 2, -0.1, Ease.OUTQUAD);
                    key(a.body.y, 4, -0.14, Ease.OUTCUBIC);
                    key(a.body.y, 6, -0.14, Ease.LINEAR);
                    key(a.body.y, end, 0, Ease.INOUTSINE);
                    // La pierna de la espada atrás y la otra bien adelante
                    key(mainLeg.pitch, 0, 0, Ease.LINEAR);
                    key(mainLeg.pitch, 4, 28, Ease.OUTCUBIC);
                    key(mainLeg.pitch, 6, 28, Ease.LINEAR);
                    key(mainLeg.pitch, end, 0, Ease.INOUTSINE);
                    key(otherLeg.pitch, 0, 0, Ease.LINEAR);
                    key(otherLeg.pitch, 4, -38, Ease.OUTCUBIC);
                    key(otherLeg.pitch, 6, -38, Ease.LINEAR);
                    key(otherLeg.pitch, end, 0, Ease.INOUTSINE);
                }
                // Dos tajos en cruz: ida (tick 3) y vuelta (tick 7)
                // (los dos impactos, ticks 3 y 7, caen al cruzar por el centro en cada barrido)
                case X_SLASH -> {
                    key(main.pitch, 1, -80, Ease.OUTQUAD);
                    key(main.pitch, 3, -98, Ease.LINEAR);
                    key(main.pitch, 5, -108, Ease.OUTCUBIC);
                    key(main.pitch, 7, -98, Ease.LINEAR);
                    key(main.pitch, 9, -100, Ease.OUTCUBIC);
                    key(main.pitch, 10, -100, Ease.LINEAR);
                    key(main.yaw, 1, 100 * m, Ease.OUTQUAD);
                    key(main.yaw, 3, 0, Ease.LINEAR);
                    key(main.yaw, 5, -105 * m, Ease.OUTCUBIC);
                    key(main.yaw, 7, 0, Ease.INOUTSINE);
                    key(main.yaw, 9, 105 * m, Ease.OUTCUBIC);
                    key(main.yaw, 10, 105 * m, Ease.LINEAR);
                    key(a.body.yaw, 1, -40 * m, Ease.OUTQUAD);
                    key(a.body.yaw, 3, 4 * m, Ease.LINEAR);
                    key(a.body.yaw, 5, 48 * m, Ease.OUTCUBIC);
                    key(a.body.yaw, 7, 2 * m, Ease.INOUTSINE);
                    key(a.body.yaw, 9, -46 * m, Ease.OUTCUBIC);
                    key(a.body.yaw, 10, -46 * m, Ease.LINEAR);
                }
                // Ráfaga de esgrima: seis estocadas, una cada dos ticks, cada una hacia su dirección (ángulos del mundo, la
                // izquierda es positiva: el brazo apunta a -ángulo, cuanto más negativo, más a la izquierda, y el torso
                // acompaña girando medio ángulo). Entre estocada y estocada el brazo se recoge
                case FLURRY -> {
                    key(a.body.pitch, 1, -10, Ease.OUTQUAD);
                    key(a.body.y, 0, 0, Ease.LINEAR);
                    key(a.body.y, 1, -0.05, Ease.OUTQUAD);
                    for (int i = 0; i < strike.impactCount(); i++) {
                        int tick = strike.impactTick(i);
                        int angle = strike.impactAngle(i);
                        // El brazo va siempre estirado hacia el enemigo: entre estocadas solo se recoge un poco
                        key(main.pitch, tick - 1, -84, Ease.OUTQUAD);
                        key(main.pitch, tick, -97, Ease.OUTCUBIC);
                        key(main.yaw, tick - 1, -angle * 0.9 - 5 * m, Ease.OUTQUAD);
                        key(main.yaw, tick, -angle * 0.9 - 5 * m, Ease.OUTCUBIC);
                        key(a.body.yaw, tick - 1, angle * 0.5, Ease.OUTQUAD);
                        key(a.body.yaw, tick, angle * 0.5, Ease.OUTCUBIC);
                    }
                    // Postura de esgrima: la pierna de la espada atrás y la otra adelante, mientras dura la ráfaga
                    key(a.body.y, end, 0, Ease.INOUTSINE);
                    int last = strike.impactTick(strike.impactCount() - 1);
                    key(mainLeg.pitch, 0, 0, Ease.LINEAR);
                    key(mainLeg.pitch, 1, 20, Ease.OUTQUAD);
                    key(mainLeg.pitch, last, 20, Ease.LINEAR);
                    key(mainLeg.pitch, end, 0, Ease.INOUTSINE);
                    key(otherLeg.pitch, 0, 0, Ease.LINEAR);
                    key(otherLeg.pitch, 1, -25, Ease.OUTQUAD);
                    key(otherLeg.pitch, last, -25, Ease.LINEAR);
                    key(otherLeg.pitch, end, 0, Ease.INOUTSINE);
                }
                default -> {
                }
            }
            // La hoja gira con el golpe y el cuerpo entero acompaña (cabeza, pies, cadera, inclinación y paso)
            blade(a, strike, leftHanded ? a.leftItem : a.rightItem, m);
            BodyMotion.apply(a, strike, BodyMotion.specOf(combo, step), m);
            stance(a, main, other, end, Ease.INOUTSINE, m);
        });
    }

    // La rotación de la espada en la mano durante el golpe (pieza "item" de Player Animator; pitch positivo = la punta baja y
    // apunta hacia delante). Sin esto la espada va rígida, siempre igual respecto a la mano:
    // - estocadas y ráfaga: la hoja se alinea con el brazo y la PUNTA APUNTA AL ENEMIGO
    // - tajos: la hoja se tumba hacia delante y el filo gira siguiendo el barrido
    // - tajo desde arriba y ascendente: la hoja se echa atrás y cae (o sube) con el golpe
    private static void blade(AnimationBuilder a, Strike strike, KeyframeAnimation.StateCollection item, double m) {
        int end = strike.length;
        switch (strike) {
            case SLASH_R, SLASH_L -> {
                double side = strike == Strike.SLASH_R ? 1.0 : -1.0;
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 1, 20, Ease.OUTQUAD);
                key(item.pitch, 3, 80, Ease.OUTCUBIC);
                key(item.pitch, 5, 90, Ease.LINEAR);
                key(item.pitch, end, 0, Ease.INOUTSINE);
                key(item.roll, 0, 0, Ease.LINEAR);
                key(item.roll, 1, -35 * side * m, Ease.OUTQUAD);
                key(item.roll, 3, 0, Ease.LINEAR);
                key(item.roll, 5, 35 * side * m, Ease.OUTCUBIC);
                key(item.roll, end, 0, Ease.INOUTSINE);
            }
            case X_SLASH -> {
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 1, 20, Ease.OUTQUAD);
                key(item.pitch, 3, 80, Ease.OUTCUBIC);
                key(item.pitch, 5, 90, Ease.LINEAR);
                key(item.pitch, 7, 80, Ease.INOUTSINE);
                key(item.pitch, 9, 90, Ease.LINEAR);
                key(item.pitch, end, 0, Ease.INOUTSINE);
                key(item.roll, 0, 0, Ease.LINEAR);
                key(item.roll, 1, -35 * m, Ease.OUTQUAD);
                key(item.roll, 3, 0, Ease.LINEAR);
                key(item.roll, 5, 35 * m, Ease.OUTCUBIC);
                key(item.roll, 7, 0, Ease.LINEAR);
                key(item.roll, 9, -35 * m, Ease.OUTCUBIC);
                key(item.roll, end, 0, Ease.INOUTSINE);
            }
            case OVERHEAD -> {
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 2, -35, Ease.OUTQUAD);
                key(item.pitch, 5, 100, Ease.INCUBIC);
                key(item.pitch, 7, 100, Ease.LINEAR);
                key(item.pitch, end, 0, Ease.INOUTSINE);
            }
            case RISING_SLASH -> {
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 2, 90, Ease.OUTQUAD);
                key(item.pitch, 4, -10, Ease.OUTCUBIC);
                key(item.pitch, 6, -10, Ease.LINEAR);
                key(item.pitch, end, 0, Ease.INOUTSINE);
            }
            // Estocadas: la hoja se alinea con el brazo y la punta mira al enemigo
            case THRUST -> {
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 1, BLADE_ALIGNED * 0.4, Ease.OUTQUAD);
                key(item.pitch, 3, BLADE_ALIGNED, Ease.OUTCUBIC);
                key(item.pitch, 5, BLADE_ALIGNED, Ease.LINEAR);
                key(item.pitch, end, 0, Ease.INOUTSINE);
            }
            case LUNGE_STAB -> {
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 2, BLADE_ALIGNED * 0.45, Ease.OUTQUAD);
                key(item.pitch, 4, BLADE_ALIGNED, Ease.OUTCUBIC);
                key(item.pitch, 6, BLADE_ALIGNED, Ease.LINEAR);
                key(item.pitch, end, 0, Ease.INOUTSINE);
            }
            // Ráfaga: desde el primer momento la hoja queda alineada con el brazo estirado, y en cada estocada se inclina un poco
            // más hacia el lado al que va (el brazo ya apunta a cada dirección)
            case FLURRY -> {
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 1, BLADE_ALIGNED * 0.7, Ease.OUTQUAD);
                key(item.pitch, 2, BLADE_ALIGNED, Ease.OUTCUBIC);
                int last = strike.impactTick(strike.impactCount() - 1);
                key(item.pitch, last, BLADE_ALIGNED, Ease.LINEAR);
                key(item.pitch, end, 0, Ease.INOUTSINE);
                key(item.roll, 0, 0, Ease.LINEAR);
                for (int i = 0; i < strike.impactCount(); i++) {
                    // (el filo se inclina hacia donde apunta cada estocada)
                    key(item.roll, strike.impactTick(i), strike.impactAngle(i) * 0.25, Ease.OUTQUAD);
                }
                key(item.roll, end, 0, Ease.INOUTSINE);
            }
            default -> {
            }
        }
    }

    private static void stance(AnimationBuilder a, KeyframeAnimation.StateCollection main, KeyframeAnimation.StateCollection other,
            int tick, Ease ease, double m) {
        key(main.pitch, tick, STANCE_ARM_PITCH, ease);
        key(main.yaw, tick, STANCE_ARM_YAW * m, ease);
        key(other.pitch, tick, STANCE_OTHER_PITCH, ease);
        key(other.yaw, tick, STANCE_OTHER_YAW * m, ease);
        key(a.body.pitch, tick, STANCE_LEAN, ease);
        key(a.body.yaw, tick, 0, ease);
    }
}
