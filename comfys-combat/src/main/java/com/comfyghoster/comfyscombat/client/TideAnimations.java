package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation.AnimationBuilder;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection;
import dev.kosmx.playerAnim.core.util.Ease;

// Las animaciones del TRIDENTE, el estilo MAREA (las llama WeaponAnimations, como MaceAnimations; TwoHandGrip cierra la otra mano en el asta).
// Se mueve como el agua: nada se para en seco. Cada golpe toma impulso retirándose (la resaca), rompe acelerando y se deja llevar hasta el otro lado,
// que es donde empieza el siguiente. El cuerpo entero se mece: el peso pasa de una pierna a la otra y la cadera sube y baja como una ola.
// Escrito para un diestro; "m" = -1 espeja para los zurdos
final class TideAnimations {
    private TideAnimations() {
    }

    // Un eje entero: {tick, grados} de cada fotograma. Sale frenando hasta el impulso, acelera hasta el golpe y se va apagando
    private static void flow(dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection.State axis, int hit, double m, double... frames) {
        for (int i = 0; i < frames.length; i += 2) {
            int tick = (int) frames[i];
            // (el easing de un fotograma es el del tramo que SALE de él)
            Ease ease = tick >= hit ? Ease.OUTQUAD : i + 2 < frames.length && frames[i + 2] >= hit ? Ease.INQUAD : Ease.INOUTSINE;
            key(axis, tick, frames[i + 1] * m, ease);
        }
    }

    // Lo mismo para lo que empieza y acaba en reposo (las piernas y la altura del cuerpo)
    private static void sway(dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection.State axis, int end, double... frames) {
        key(axis, 0, 0, Ease.INOUTSINE);
        for (int i = 0; i < frames.length; i += 2) {
            key(axis, (int) frames[i], frames[i + 1], Ease.INOUTSINE);
        }
        key(axis, end, 0, Ease.INOUTSINE);
    }

    static void animate(AnimationBuilder a, Strike strike, StateCollection main, StateCollection other, StateCollection mainLeg,
            StateCollection otherLeg, double m) {
        int end = strike.length;
        int hit = strike.impact;
        switch (strike) {
            // Barridos: el asta se retira a un lado a la altura del pecho y cruza entera por delante, con el cuerpo meciéndose detrás
            case TIDE_SWEEP_R, TIDE_SWEEP_L -> {
                double s = (strike == Strike.TIDE_SWEEP_R ? 1.0 : -1.0) * m;
                flow(main.pitch, hit, 1, 3, -84, hit, -80, hit + 3, -70);
                flow(main.yaw, hit, s, 3, 100, hit, 0, hit + 3, -88);
                flow(other.pitch, hit, 1, 3, -80, hit, -78, hit + 3, -72);
                flow(other.yaw, hit, s, 3, 80, hit, 15, hit + 3, -66);
                flow(a.body.yaw, hit, s, 3, -48, hit, 6, hit + 3, 56);
                flow(a.body.pitch, hit, 1, 3, 4, hit, -10, hit + 3, -7);
                flow(a.body.roll, hit, s, 3, -5, hit, 0, hit + 3, 6);
                sway(a.body.y, end, 3, -0.03, hit, -0.14, hit + 3, -0.08);
                sway(mainLeg.pitch, end, 3, 14, hit + 2, -12);
                sway(otherLeg.pitch, end, 3, -12, hit + 2, 16);
                sway(mainLeg.bend, end, 3, 28, hit + 2, 14);
                sway(otherLeg.bend, end, 3, 12, hit + 2, 30);
            }
            // Estocada larga: recoge el asta junto a la cadera, de lado, y la lanza recta con todo el cuerpo en una zancada larga
            case TIDE_THRUST -> {
                flow(main.pitch, hit, 1, 2, 24, 3, 28, hit, -84, hit + 2, -86);
                flow(main.yaw, hit, m, 2, 22, hit, -24, hit + 2, -26);
                flow(other.pitch, hit, 1, 2, -44, hit, -70, hit + 2, -70);
                flow(other.yaw, hit, m, 2, 36, hit, 34, hit + 2, 34);
                flow(a.body.yaw, hit, m, 2, -42, hit, 30, hit + 2, 32);
                flow(a.body.pitch, hit, 1, 2, 4, hit, -20, hit + 2, -18);
                sway(a.body.y, end, 2, -0.08, hit, -0.24, hit + 2, -0.22);
                sway(mainLeg.pitch, end, 2, -8, hit, 38, hit + 2, 38);
                sway(otherLeg.pitch, end, 2, 6, hit, -44, hit + 2, -42);
                sway(mainLeg.bend, end, 2, 26, hit, 14, hit + 2, 14);
                sway(otherLeg.bend, end, 2, 18, hit, 58, hit + 2, 54);
            }
            // Remolino: con el asta abierta a un lado, da una vuelta entera sobre la punta de los pies (WeaponAnimations cierra la vuelta)
            case TIDE_TWIRL -> {
                flow(main.pitch, 15, 1, 3, -78, 8, -86, 15, -80);
                flow(main.yaw, 15, m, 3, 70, 8, 58, 15, 40);
                flow(other.pitch, 15, 1, 3, -70, 8, -76, 15, -70);
                flow(other.yaw, 15, m, 3, 60, 8, 52, 15, 46);
                key(a.body.yaw, 3, -38 * m, Ease.INOUTSINE);
                // (dos fotogramas en el mismo tick: la vuelta entera y 0, que se ven igual, para no desgirar al acabar)
                key(a.body.yaw, 15, 360 * m, Ease.LINEAR);
                key(a.body.yaw, 15, 0, Ease.OUTQUAD);
                flow(a.body.pitch, 15, 1, 3, -4, 8, -12, 15, -8);
                sway(a.body.y, end, 3, -0.12, 8, 0.05, 14, -0.12);
                sway(mainLeg.pitch, end, 3, 10, 8, 26, 14, 8);
                sway(otherLeg.pitch, end, 3, -10, 8, -6, 14, -12);
                sway(mainLeg.bend, end, 3, 24, 8, 62, 14, 22);
                sway(otherLeg.bend, end, 3, 26, 8, 8, 14, 28);
            }
            // Marejada: se agacha con las puntas abajo y atrás y las sube de golpe hasta quedar estirado, de puntillas
            case TIDE_RISE -> {
                flow(main.pitch, hit, 1, 4, 34, hit, -100, hit + 3, -164);
                flow(main.yaw, hit, m, 4, 20, hit, 0, hit + 3, -8);
                flow(other.pitch, hit, 1, 4, 24, hit, -94, hit + 3, -152);
                flow(other.yaw, hit, m, 4, 20, hit, 24, hit + 3, 20);
                flow(a.body.yaw, hit, m, 4, 24, hit, 0, hit + 3, -16);
                flow(a.body.pitch, hit, 1, 4, -28, hit, -4, hit + 3, 16);
                sway(a.body.y, end, 4, -0.3, hit, -0.04, hit + 3, 0.1);
                sway(mainLeg.pitch, end, 4, -42, hit + 3, 6);
                sway(otherLeg.pitch, end, 4, -38, hit + 3, 10);
                sway(mainLeg.bend, end, 4, 84, hit + 3, 4);
                sway(otherLeg.bend, end, 4, 78, hit + 3, 6);
            }
            // ROMPIENTE: la ola crece (sube con el tridente en alto, un saltito, arqueado atrás), se queda un instante en la cresta y rompe: clava las
            // puntas en el suelo delante, con una rodilla abajo
            case TIDE_CRASH -> {
                flow(main.pitch, hit, 1, 3, -60, 7, -184, 8, -188, hit, -34, hit + 5, -38);
                flow(main.yaw, hit, m, 3, 20, 7, -6, hit, -12, hit + 5, -12);
                flow(other.pitch, hit, 1, 3, -54, 7, -174, 8, -178, hit, -38, hit + 5, -42);
                flow(other.yaw, hit, m, 3, 26, 7, 14, hit, 20, hit + 5, 20);
                flow(a.body.yaw, hit, m, 3, -20, 7, 0, hit, 8, hit + 5, 6);
                flow(a.body.pitch, hit, 1, 3, -8, 7, 20, 8, 22, hit, -44, hit + 5, -38);
                sway(a.body.y, end, 3, -0.16, 7, 0.34, hit, -0.36, hit + 5, -0.32);
                sway(mainLeg.pitch, end, 3, 8, 7, -20, hit, 30, hit + 5, 30);
                sway(otherLeg.pitch, end, 3, -8, 7, -36, hit, -50, hit + 5, -50);
                sway(mainLeg.bend, end, 3, 36, 7, 54, hit, 84, hit + 5, 80);
                sway(otherLeg.bend, end, 3, 36, 7, 66, hit, 72, hit + 5, 68);
            }
            // Al derribado: sube el asta derecha con las dos manos y la clava a plomo entre los pies
            case TIDE_GROUND_STAB -> {
                flow(main.pitch, hit, 1, 4, -138, 5, -142, hit, -40, hit + 3, -42);
                flow(main.yaw, hit, m, 4, -18, hit, -22, hit + 3, -22);
                flow(other.pitch, hit, 1, 4, -128, 5, -132, hit, -36, hit + 3, -38);
                flow(other.yaw, hit, m, 4, 26, hit, 28, hit + 3, 28);
                flow(a.body.pitch, hit, 1, 4, 14, hit, -46, hit + 3, -42);
                sway(a.body.y, end, 4, 0.06, hit, -0.36, hit + 3, -0.32);
                sway(mainLeg.pitch, end, hit, 26, hit + 3, 26);
                sway(otherLeg.pitch, end, hit, -46, hit + 3, -46);
                sway(mainLeg.bend, end, hit, 70, hit + 3, 66);
                sway(otherLeg.bend, end, hit, 66, hit + 3, 62);
            }
            // En el aire: cae en diagonal, de arriba al lado del arma hasta abajo al otro
            case TIDE_AIR -> {
                flow(main.pitch, hit, 1, 3, -168, hit, -62, hit + 3, -36);
                flow(main.yaw, hit, m, 3, 54, hit, -14, hit + 3, -58);
                flow(other.pitch, hit, 1, 3, -150, hit, -60, hit + 3, -42);
                flow(other.yaw, hit, m, 3, 40, hit, 20, hit + 3, -30);
                flow(a.body.yaw, hit, m, 3, -38, hit, 14, hit + 3, 42);
                flow(a.body.pitch, hit, 1, 3, 12, hit, -22, hit + 3, -18);
                sway(mainLeg.bend, end, 3, 62, hit + 3, 30);
                sway(otherLeg.bend, end, 3, 48, hit + 3, 60);
                sway(mainLeg.pitch, end, 3, 20, hit + 3, -14);
                sway(otherLeg.pitch, end, 3, -18, hit + 3, 16);
            }
            default -> {
            }
        }
    }

    // El asta en la mano: 0 = sale recta del puño, perpendicular al brazo; -90 = sigue la línea del brazo, con las puntas por delante (en positivo, las
    // puntas irían hacia el hombro). Lo que suben las puntas sobre la horizontal = este giro menos el del brazo
    static void shaft(Strike strike, StateCollection item, double m) {
        int end = strike.length;
        int hit = strike.impact;
        switch (strike) {
            case TIDE_SWEEP_R, TIDE_SWEEP_L -> {
                double side = strike == Strike.TIDE_SWEEP_R ? 1.0 : -1.0;
                sway(item.pitch, end, 3, -66, hit, -86, hit + 3, -84);
                sway(item.roll, end, 3, -35 * side * m, hit, 0, hit + 3, 30 * side * m);
            }
            case TIDE_THRUST -> sway(item.pitch, end, 3, 28, hit, -80, hit + 2, -82);
            case TIDE_TWIRL -> sway(item.pitch, end, 3, -80, 15, -84);
            case TIDE_RISE -> sway(item.pitch, end, 4, -20, hit, -66, hit + 3, -64);
            case TIDE_CRASH -> sway(item.pitch, end, 7, -72, hit, -58, hit + 5, -58);
            case TIDE_AIR -> sway(item.pitch, end, 3, -58, hit, -68, hit + 3, -86);
            // (a plomo: las puntas hacia el suelo)
            case TIDE_GROUND_STAB -> sway(item.pitch, end, 4, -215, hit, -86, hit + 3, -86);
            default -> {
            }
        }
    }
}
