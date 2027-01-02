package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation.AnimationBuilder;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection;
import dev.kosmx.playerAnim.core.util.Ease;

// Las animaciones de los golpes del MAZO (las llama WeaponAnimations, que les pone luego la guardia, los codos, el movimiento del cuerpo y
// las piernas de BodyMotion; TwoHandGrip cierra la otra mano en el mango). Mismo convenio que ToolAnimations (escrito para un diestro;
// "m" = -1 espeja para los zurdos).
// El mazo es lo MÁS PESADO: cada golpe tiene una anticipación larga (el peso se carga atrás, el cuerpo se enrosca y se queda un instante
// arriba), un golpe que acelera hasta el final y un seguimiento que arrastra al cuerpo entero (la cadera baja, las rodillas se doblan) antes
// de volver despacio
final class MaceAnimations {
    private MaceAnimations() {
    }

    static boolean handles(Strike strike) {
        return strike.isMace() || strike == Strike.BOOK_TOSS;
    }

    static void animate(AnimationBuilder a, Strike strike, StateCollection main, StateCollection other, StateCollection mainLeg,
            StateCollection otherLeg, double m) {
        int end = strike.length;
        int hit = strike.impact;
        switch (strike) {
            // Mazazo de lado: el mazo se va muy atrás, al lado del arma y a la altura del hombro (el torso enroscado, el peso en la pierna de
            // atrás), se queda un instante y cruza por delante con las dos manos arrastrando al cuerpo hasta el otro lado. El revés, igual
            // al otro lado
            case MACE_SWING_R, MACE_SWING_L -> {
                double s = strike == Strike.MACE_SWING_R ? 1.0 : -1.0;
                key(main.pitch, 3, -112, Ease.OUTQUAD);
                key(main.pitch, 5, -118, Ease.INQUAD);
                key(main.pitch, hit, -92, Ease.OUTQUAD);
                key(main.pitch, hit + 3, -80, Ease.OUTBACK);
                key(main.yaw, 3, 118 * s * m, Ease.OUTQUAD);
                key(main.yaw, 5, 124 * s * m, Ease.INQUAD);
                key(main.yaw, hit, 0, Ease.OUTQUAD);
                key(main.yaw, hit + 3, -95 * s * m, Ease.OUTBACK);
                key(other.pitch, 3, -100, Ease.OUTQUAD);
                key(other.pitch, 5, -104, Ease.INQUAD);
                key(other.pitch, hit, -88, Ease.OUTQUAD);
                key(other.pitch, hit + 3, -78, Ease.OUTBACK);
                key(other.yaw, 3, 95 * s * m, Ease.OUTQUAD);
                key(other.yaw, 5, 100 * s * m, Ease.INQUAD);
                key(other.yaw, hit, 22 * s * m, Ease.OUTQUAD);
                key(other.yaw, hit + 3, -70 * s * m, Ease.OUTBACK);
                key(a.body.yaw, 3, -55 * s * m, Ease.OUTQUAD);
                key(a.body.yaw, 5, -60 * s * m, Ease.INQUAD);
                key(a.body.yaw, hit, 8 * s * m, Ease.OUTQUAD);
                key(a.body.yaw, hit + 3, 62 * s * m, Ease.OUTBACK);
                key(a.body.pitch, 3, 6, Ease.OUTQUAD);
                key(a.body.pitch, hit, -14, Ease.OUTQUAD);
                key(a.body.pitch, hit + 3, -10, Ease.LINEAR);
                key(a.body.y, 0, 0, Ease.LINEAR);
                key(a.body.y, 4, -0.06, Ease.INQUAD);
                key(a.body.y, hit + 1, -0.16, Ease.OUTQUAD);
                key(a.body.y, end, 0, Ease.INOUTSINE);
                // (el peso pasa de la pierna de atrás a la de delante)
                key(mainLeg.pitch, 0, 0, Ease.LINEAR);
                key(mainLeg.pitch, 4, 16, Ease.INQUAD);
                key(mainLeg.pitch, hit + 2, -10, Ease.OUTQUAD);
                key(mainLeg.pitch, end, 0, Ease.INOUTSINE);
                key(otherLeg.pitch, 0, 0, Ease.LINEAR);
                key(otherLeg.pitch, 4, -14, Ease.INQUAD);
                key(otherLeg.pitch, hit + 2, 18, Ease.OUTQUAD);
                key(otherLeg.pitch, end, 0, Ease.INOUTSINE);
                key(mainLeg.bend, 0, 0, Ease.LINEAR);
                key(mainLeg.bend, 4, 30, Ease.INQUAD);
                key(mainLeg.bend, hit + 2, 18, Ease.OUTQUAD);
                key(mainLeg.bend, end, 0, Ease.INOUTSINE);
                key(otherLeg.bend, 0, 0, Ease.LINEAR);
                key(otherLeg.bend, 4, 14, Ease.INQUAD);
                key(otherLeg.bend, hit + 2, 34, Ease.OUTQUAD);
                key(otherLeg.bend, end, 0, Ease.INOUTSINE);
            }
            // Mazazo vertical: las dos manos suben el mazo muy por detrás de la cabeza (el cuerpo arqueado atrás, de puntillas), se queda
            // arriba un instante y cae con todo el peso: el cuerpo se dobla, la cadera baja y las rodillas se clavan
            case MACE_OVERHEAD -> {
                key(main.pitch, 5, -190, Ease.OUTQUAD);
                key(main.pitch, 7, -196, Ease.INCUBIC);
                key(main.pitch, hit, -38, Ease.OUTQUAD);
                key(main.pitch, hit + 4, -42, Ease.LINEAR);
                key(main.yaw, 5, -8 * m, Ease.OUTQUAD);
                key(main.yaw, hit, -10 * m, Ease.LINEAR);
                key(other.pitch, 5, -182, Ease.OUTQUAD);
                key(other.pitch, 7, -188, Ease.INCUBIC);
                key(other.pitch, hit, -42, Ease.OUTQUAD);
                key(other.pitch, hit + 4, -46, Ease.LINEAR);
                key(other.yaw, 5, 14 * m, Ease.OUTQUAD);
                key(other.yaw, hit, 16 * m, Ease.LINEAR);
                key(a.body.pitch, 5, 22, Ease.OUTQUAD);
                key(a.body.pitch, 7, 25, Ease.INCUBIC);
                key(a.body.pitch, hit, -42, Ease.OUTQUAD);
                key(a.body.pitch, hit + 4, -36, Ease.LINEAR);
                key(a.body.y, 0, 0, Ease.LINEAR);
                key(a.body.y, 5, 0.08, Ease.OUTQUAD);
                key(a.body.y, hit, -0.32, Ease.OUTQUAD);
                key(a.body.y, hit + 4, -0.28, Ease.LINEAR);
                key(a.body.y, end, 0, Ease.INOUTSINE);
                key(mainLeg.pitch, 0, 0, Ease.LINEAR);
                key(mainLeg.pitch, hit, 28, Ease.OUTQUAD);
                key(mainLeg.pitch, hit + 4, 28, Ease.LINEAR);
                key(mainLeg.pitch, end, 0, Ease.INOUTSINE);
                key(otherLeg.pitch, 0, 0, Ease.LINEAR);
                key(otherLeg.pitch, hit, -40, Ease.OUTQUAD);
                key(otherLeg.pitch, hit + 4, -40, Ease.LINEAR);
                key(otherLeg.pitch, end, 0, Ease.INOUTSINE);
                key(mainLeg.bend, 0, 0, Ease.LINEAR);
                key(mainLeg.bend, hit, 55, Ease.OUTQUAD);
                key(mainLeg.bend, hit + 4, 52, Ease.LINEAR);
                key(mainLeg.bend, end, 0, Ease.INOUTSINE);
                key(otherLeg.bend, 0, 0, Ease.LINEAR);
                key(otherLeg.bend, hit, 62, Ease.OUTQUAD);
                key(otherLeg.bend, hit + 4, 58, Ease.LINEAR);
                key(otherLeg.bend, end, 0, Ease.INOUTSINE);
            }
            // El LANZADOR: se agacha mucho con el mazo abajo y atrás, entre las piernas casi (rodillas muy dobladas), y lo sube de golpe por
            // delante hasta por encima de la cabeza, estirándose de puntillas y arqueándose atrás: el enemigo sale volando
            case MACE_UPPER -> {
                key(main.pitch, 4, 38, Ease.OUTQUAD);
                key(main.pitch, 6, 42, Ease.INQUAD);
                key(main.pitch, hit, -110, Ease.OUTQUAD);
                key(main.pitch, hit + 3, -175, Ease.OUTBACK);
                key(main.yaw, 4, 18 * m, Ease.OUTQUAD);
                key(main.yaw, hit + 3, -6 * m, Ease.LINEAR);
                key(other.pitch, 4, 30, Ease.OUTQUAD);
                key(other.pitch, 6, 34, Ease.INQUAD);
                key(other.pitch, hit, -105, Ease.OUTQUAD);
                key(other.pitch, hit + 3, -168, Ease.OUTBACK);
                key(other.yaw, 4, -10 * m, Ease.OUTQUAD);
                key(other.yaw, hit + 3, 12 * m, Ease.LINEAR);
                key(a.body.pitch, 4, -30, Ease.OUTQUAD);
                key(a.body.pitch, 6, -34, Ease.INQUAD);
                key(a.body.pitch, hit, -4, Ease.OUTQUAD);
                key(a.body.pitch, hit + 3, 20, Ease.OUTBACK);
                key(a.body.yaw, 4, 20 * m, Ease.OUTQUAD);
                key(a.body.yaw, hit + 3, -12 * m, Ease.OUTBACK);
                key(a.body.y, 0, 0, Ease.LINEAR);
                key(a.body.y, 5, -0.34, Ease.OUTQUAD);
                key(a.body.y, hit, -0.05, Ease.OUTQUAD);
                key(a.body.y, hit + 3, 0.14, Ease.OUTBACK);
                key(a.body.y, end, 0, Ease.INOUTSINE);
                key(mainLeg.pitch, 0, 0, Ease.LINEAR);
                key(mainLeg.pitch, 5, -48, Ease.OUTQUAD);
                key(mainLeg.pitch, hit + 3, 4, Ease.OUTQUAD);
                key(mainLeg.pitch, end, 0, Ease.INOUTSINE);
                key(otherLeg.pitch, 0, 0, Ease.LINEAR);
                key(otherLeg.pitch, 5, -40, Ease.OUTQUAD);
                key(otherLeg.pitch, hit + 3, 10, Ease.OUTQUAD);
                key(otherLeg.pitch, end, 0, Ease.INOUTSINE);
                key(mainLeg.bend, 0, 0, Ease.LINEAR);
                key(mainLeg.bend, 5, 92, Ease.OUTQUAD);
                key(mainLeg.bend, hit + 3, 4, Ease.OUTQUAD);
                key(mainLeg.bend, end, 0, Ease.INOUTSINE);
                key(otherLeg.bend, 0, 0, Ease.LINEAR);
                key(otherLeg.bend, 5, 84, Ease.OUTQUAD);
                key(otherLeg.bend, hit + 3, 6, Ease.OUTQUAD);
                key(otherLeg.bend, end, 0, Ease.INOUTSINE);
            }
            // Golpe al suelo: un saltito con el mazo en alto con las dos manos y cae hundiéndolo en el suelo delante, una rodilla abajo
            case MACE_SLAM -> {
                int up = 6;
                key(main.pitch, up, -192, Ease.OUTQUAD);
                key(main.pitch, up + 1, -196, Ease.INCUBIC);
                key(main.pitch, hit, -22, Ease.OUTQUAD);
                key(main.pitch, hit + 5, -26, Ease.LINEAR);
                key(main.yaw, up, -5 * m, Ease.OUTQUAD);
                key(main.yaw, hit, -12 * m, Ease.LINEAR);
                key(other.pitch, up, -184, Ease.OUTQUAD);
                key(other.pitch, up + 1, -188, Ease.INCUBIC);
                key(other.pitch, hit, -26, Ease.OUTQUAD);
                key(other.pitch, hit + 5, -30, Ease.LINEAR);
                key(other.yaw, up, 10 * m, Ease.OUTQUAD);
                key(other.yaw, hit, 16 * m, Ease.LINEAR);
                key(a.body.pitch, up, 20, Ease.OUTQUAD);
                key(a.body.pitch, hit, -48, Ease.OUTQUAD);
                key(a.body.pitch, hit + 5, -42, Ease.LINEAR);
                key(a.body.y, 0, 0, Ease.LINEAR);
                key(a.body.y, 2, -0.14, Ease.OUTQUAD);
                key(a.body.y, up, 0.4, Ease.OUTQUAD);
                key(a.body.y, hit, -0.36, Ease.INCUBIC);
                key(a.body.y, hit + 5, -0.32, Ease.LINEAR);
                key(a.body.y, end, 0, Ease.INOUTSINE);
                key(mainLeg.pitch, 0, 0, Ease.LINEAR);
                key(mainLeg.pitch, up, -34, Ease.OUTQUAD);
                key(mainLeg.pitch, hit, 30, Ease.INCUBIC);
                key(mainLeg.pitch, hit + 5, 30, Ease.LINEAR);
                key(mainLeg.pitch, end, 0, Ease.INOUTSINE);
                key(otherLeg.pitch, 0, 0, Ease.LINEAR);
                key(otherLeg.pitch, up, -44, Ease.OUTQUAD);
                key(otherLeg.pitch, hit, -50, Ease.INCUBIC);
                key(otherLeg.pitch, hit + 5, -50, Ease.LINEAR);
                key(otherLeg.pitch, end, 0, Ease.INOUTSINE);
                key(mainLeg.bend, 0, 0, Ease.LINEAR);
                key(mainLeg.bend, 2, 40, Ease.OUTQUAD);
                key(mainLeg.bend, up, 60, Ease.OUTQUAD);
                key(mainLeg.bend, hit, 85, Ease.INCUBIC);
                key(mainLeg.bend, hit + 5, 80, Ease.LINEAR);
                key(mainLeg.bend, end, 0, Ease.INOUTSINE);
                key(otherLeg.bend, 0, 0, Ease.LINEAR);
                key(otherLeg.bend, 2, 40, Ease.OUTQUAD);
                key(otherLeg.bend, up, 70, Ease.OUTQUAD);
                key(otherLeg.bend, hit, 70, Ease.INCUBIC);
                key(otherLeg.bend, end, 0, Ease.INOUTSINE);
            }
            // En el aire: mazazo en diagonal, de arriba al lado del arma hasta abajo al otro, girando la cadera
            case MACE_AIR -> {
                key(main.pitch, 3, -178, Ease.OUTQUAD);
                key(main.pitch, hit, -50, Ease.INQUAD);
                key(main.pitch, hit + 3, -32, Ease.OUTCUBIC);
                key(main.yaw, 3, 60 * m, Ease.OUTQUAD);
                key(main.yaw, hit, -18 * m, Ease.INQUAD);
                key(main.yaw, hit + 3, -62 * m, Ease.OUTCUBIC);
                key(other.pitch, 3, -164, Ease.OUTQUAD);
                key(other.pitch, hit, -54, Ease.INQUAD);
                key(other.pitch, hit + 3, -40, Ease.OUTCUBIC);
                key(a.body.yaw, 3, -40 * m, Ease.OUTQUAD);
                key(a.body.yaw, hit, 16 * m, Ease.INQUAD);
                key(a.body.yaw, hit + 3, 44 * m, Ease.OUTCUBIC);
                key(a.body.pitch, 3, 14, Ease.OUTQUAD);
                key(a.body.pitch, hit, -26, Ease.INQUAD);
                key(a.body.pitch, hit + 3, -22, Ease.LINEAR);
                key(mainLeg.bend, 0, 0, Ease.LINEAR);
                key(mainLeg.bend, 3, 50, Ease.OUTQUAD);
                key(mainLeg.bend, end, 0, Ease.INOUTSINE);
                key(otherLeg.bend, 0, 0, Ease.LINEAR);
                key(otherLeg.bend, 3, 70, Ease.OUTQUAD);
                key(otherLeg.bend, end, 0, Ease.INOUTSINE);
            }
            // Remate al suelo (al derribado de los pies): por encima de la cabeza y abajo del todo, doblado entero, una rodilla en el suelo
            case MACE_GROUND_SMASH -> {
                key(main.pitch, 5, -186, Ease.OUTQUAD);
                key(main.pitch, 6, -190, Ease.INCUBIC);
                key(main.pitch, hit, -8, Ease.OUTQUAD);
                key(main.pitch, hit + 4, -12, Ease.LINEAR);
                key(main.yaw, hit, -8 * m, Ease.LINEAR);
                key(other.pitch, 5, -178, Ease.OUTQUAD);
                key(other.pitch, 6, -182, Ease.INCUBIC);
                key(other.pitch, hit, -14, Ease.OUTQUAD);
                key(other.pitch, hit + 4, -16, Ease.LINEAR);
                key(other.yaw, hit, 14 * m, Ease.LINEAR);
                key(a.body.pitch, 5, 20, Ease.OUTQUAD);
                key(a.body.pitch, hit, -62, Ease.OUTQUAD);
                key(a.body.pitch, hit + 4, -56, Ease.LINEAR);
                key(a.body.y, 0, 0, Ease.LINEAR);
                key(a.body.y, 5, 0.06, Ease.OUTQUAD);
                key(a.body.y, hit, -0.5, Ease.OUTQUAD);
                key(a.body.y, hit + 4, -0.46, Ease.LINEAR);
                key(a.body.y, end, 0, Ease.INOUTSINE);
                key(mainLeg.pitch, 0, 0, Ease.LINEAR);
                key(mainLeg.pitch, hit, -55, Ease.OUTQUAD);
                key(mainLeg.pitch, end, 0, Ease.INOUTSINE);
                key(otherLeg.pitch, 0, 0, Ease.LINEAR);
                key(otherLeg.pitch, hit, 40, Ease.OUTQUAD);
                key(otherLeg.pitch, end, 0, Ease.INOUTSINE);
                key(mainLeg.bend, 0, 0, Ease.LINEAR);
                key(mainLeg.bend, hit, 95, Ease.OUTQUAD);
                key(mainLeg.bend, end, 0, Ease.INOUTSINE);
                key(otherLeg.bend, 0, 0, Ease.LINEAR);
                key(otherLeg.bend, hit, 110, Ease.OUTQUAD);
                key(otherLeg.bend, end, 0, Ease.INOUTSINE);
            }
            // El BUMERÁN: el brazo del arma lleva el mazo atrás por encima del hombro (el torso enroscado, el otro brazo apunta al enemigo),
            // lo suelta de un latigazo hacia delante y arriba y se queda con el brazo estirado mientras el mazo vuela; cuando vuelve, la
            // mano sube a cogerlo y el peso le hace retroceder un poco al atraparlo
            case MACE_TOSS, BOOK_TOSS -> {
                int release = hit;
                int catchAt = end - 6;
                key(main.pitch, 3, -168, Ease.OUTQUAD);
                key(main.pitch, 5, -176, Ease.INQUAD);
                key(main.pitch, release + 1, -118, Ease.OUTQUAD);
                key(main.pitch, release + 4, -100, Ease.LINEAR);
                key(main.pitch, catchAt - 2, -112, Ease.INOUTSINE);
                key(main.pitch, catchAt, -128, Ease.OUTQUAD);
                key(main.pitch, catchAt + 2, -95, Ease.OUTBACK);
                key(main.yaw, 3, 35 * m, Ease.OUTQUAD);
                key(main.yaw, release + 1, -4 * m, Ease.OUTQUAD);
                key(main.yaw, catchAt, 6 * m, Ease.LINEAR);
                key(other.pitch, 3, -88, Ease.OUTQUAD);
                key(other.pitch, release + 1, -40, Ease.OUTQUAD);
                key(other.pitch, catchAt - 2, -60, Ease.INOUTSINE);
                key(other.pitch, catchAt + 2, -55, Ease.LINEAR);
                key(other.yaw, 3, -25 * m, Ease.OUTQUAD);
                key(other.yaw, release + 1, 30 * m, Ease.OUTQUAD);
                key(other.yaw, catchAt + 2, 20 * m, Ease.LINEAR);
                key(a.body.yaw, 3, -42 * m, Ease.OUTQUAD);
                key(a.body.yaw, 5, -46 * m, Ease.INQUAD);
                key(a.body.yaw, release + 1, 30 * m, Ease.OUTQUAD);
                key(a.body.yaw, release + 5, 18 * m, Ease.LINEAR);
                key(a.body.yaw, catchAt, 4 * m, Ease.OUTQUAD);
                key(a.body.yaw, catchAt + 2, -10 * m, Ease.OUTBACK);
                key(a.body.pitch, 3, 14, Ease.OUTQUAD);
                key(a.body.pitch, release + 1, -16, Ease.OUTQUAD);
                key(a.body.pitch, release + 5, -8, Ease.LINEAR);
                key(a.body.pitch, catchAt, -4, Ease.OUTQUAD);
                key(a.body.pitch, catchAt + 2, 10, Ease.OUTBACK);
                key(a.body.y, 0, 0, Ease.LINEAR);
                key(a.body.y, release + 1, -0.1, Ease.OUTQUAD);
                key(a.body.y, catchAt, -0.04, Ease.LINEAR);
                key(a.body.y, catchAt + 2, -0.16, Ease.OUTQUAD);
                key(a.body.y, end, 0, Ease.INOUTSINE);
                key(mainLeg.pitch, 0, 0, Ease.LINEAR);
                key(mainLeg.pitch, 4, 18, Ease.OUTQUAD);
                key(mainLeg.pitch, release + 2, -16, Ease.OUTQUAD);
                key(mainLeg.pitch, catchAt + 2, 10, Ease.OUTQUAD);
                key(mainLeg.pitch, end, 0, Ease.INOUTSINE);
                key(otherLeg.pitch, 0, 0, Ease.LINEAR);
                key(otherLeg.pitch, 4, -16, Ease.OUTQUAD);
                key(otherLeg.pitch, release + 2, 20, Ease.OUTQUAD);
                key(otherLeg.pitch, catchAt + 2, -6, Ease.OUTQUAD);
                key(otherLeg.pitch, end, 0, Ease.INOUTSINE);
                key(mainLeg.bend, 0, 0, Ease.LINEAR);
                key(mainLeg.bend, 4, 28, Ease.OUTQUAD);
                key(mainLeg.bend, release + 2, 16, Ease.OUTQUAD);
                key(mainLeg.bend, catchAt + 2, 34, Ease.OUTQUAD);
                key(mainLeg.bend, end, 0, Ease.INOUTSINE);
                key(otherLeg.bend, 0, 0, Ease.LINEAR);
                key(otherLeg.bend, 4, 12, Ease.OUTQUAD);
                key(otherLeg.bend, release + 2, 36, Ease.OUTQUAD);
                key(otherLeg.bend, catchAt + 2, 22, Ease.OUTQUAD);
                key(otherLeg.bend, end, 0, Ease.INOUTSINE);
            }
            default -> {
            }
        }
    }

    // El MAZO en la mano: -90 = la cabeza sigue la línea del brazo, por delante (en positivo iría hacia el hombro, con el mango por delante: así estuvo
    // hasta el 2027-01-01). Se queda algo atrás al cargar y llega con el golpe; y gira al lanzarlo
    static void blade(Strike strike, StateCollection item, double m) {
        int end = strike.length;
        int hit = strike.impact;
        switch (strike) {
            case MACE_SWING_R, MACE_SWING_L -> {
                double side = strike == Strike.MACE_SWING_R ? 1.0 : -1.0;
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 4, -58, Ease.OUTQUAD);
                key(item.pitch, hit, -86, Ease.INQUAD);
                key(item.pitch, hit + 3, -84, Ease.LINEAR);
                key(item.pitch, end, 0, Ease.INOUTSINE);
                key(item.roll, 0, 0, Ease.LINEAR);
                key(item.roll, 4, -45 * side * m, Ease.OUTQUAD);
                key(item.roll, hit, 0, Ease.INQUAD);
                key(item.roll, hit + 3, 40 * side * m, Ease.OUTCUBIC);
                key(item.roll, end, 0, Ease.INOUTSINE);
            }
            case MACE_OVERHEAD, MACE_SLAM, MACE_AIR, MACE_GROUND_SMASH -> {
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, Math.max(1, hit - 4), -48, Ease.OUTQUAD);
                key(item.pitch, hit, -72, Ease.INCUBIC);
                key(item.pitch, hit + 4, -70, Ease.LINEAR);
                key(item.pitch, end, 0, Ease.INOUTSINE);
            }
            case MACE_UPPER -> {
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 5, -38, Ease.OUTQUAD);
                key(item.pitch, hit, -72, Ease.INQUAD);
                key(item.pitch, hit + 3, -66, Ease.OUTCUBIC);
                key(item.pitch, end, 0, Ease.INOUTSINE);
            }
            case MACE_TOSS, BOOK_TOSS -> {
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 5, -60, Ease.OUTQUAD);
                key(item.pitch, hit, 40, Ease.INQUAD);
                key(item.pitch, end - 6, 30, Ease.LINEAR);
                key(item.pitch, end - 4, -20, Ease.OUTBACK);
                key(item.pitch, end, 0, Ease.INOUTSINE);
            }
            default -> {
            }
        }
    }
}
