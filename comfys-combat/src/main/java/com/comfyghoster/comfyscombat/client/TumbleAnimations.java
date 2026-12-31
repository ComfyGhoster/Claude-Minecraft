package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.build;
import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;

// LAS ANIMACIONES DEL DERRIBO (Tumble). Dos juegos: de ESPALDAS (el golpe vino de delante, lo normal en una pelea) y de BOCA ABAJO
// (te dieron por detrás). Cada uno: en el aire dando tumbos, el golpe contra el suelo (con rebote) y tirado, levantarse despacio
// (incorporarse, apoyar una rodilla, de pie) y levantarse de un salto con Espacio.
// El cuerpo inclinado hacia atrás es positivo (90 = tumbado de espaldas) y hacia delante negativo; brazos y piernas van respecto al
// cuerpo. Rodillas dobladas en positivo y codos en negativo (bendy-lib). La altura del cuerpo (body.y) va en bloques
final class TumbleAnimations {
    // Lo que baja el cuerpo para quedar tumbado en el suelo
    private static final double LIE_Y = -0.62;

    private TumbleAnimations() {
    }

    // ---- DE ESPALDAS

    // Despedido hacia atrás: el cuerpo se echa atrás, brazos al aire y piernas por delante, encogidas
    static final KeyframeAnimation AIR_BACK = build("tumble_air_back", 9, true, a -> {
        key(a.body.pitch, 0, 0, Ease.LINEAR);
        key(a.body.pitch, 3, 30, Ease.OUTCUBIC);
        key(a.body.pitch, 9, 62, Ease.INOUTSINE);
        key(a.body.y, 0, 0, Ease.LINEAR);
        key(a.body.y, 9, -0.25, Ease.INOUTSINE);
        key(a.head.pitch, 0, 0, Ease.LINEAR);
        key(a.head.pitch, 3, 25, Ease.OUTBACK);
        key(a.head.pitch, 9, -30, Ease.INOUTSINE);
        arms(a, 0, 0, 5, 0, Ease.LINEAR);
        arms(a, 3, -165, 40, -35, Ease.OUTBACK);
        arms(a, 9, -130, 55, -20, Ease.INOUTSINE);
        legs(a, 0, 0, 0, 0, 0, Ease.LINEAR);
        legs(a, 3, -55, -20, 55, 35, Ease.OUTBACK);
        legs(a, 9, -45, -10, 40, 20, Ease.INOUTSINE);
    });

    // El golpe contra el suelo: cae de espaldas, el cuerpo se pasa (se hunde un poco) y rebota; brazos abiertos, piernas que se
    // asientan. Luego se queda tumbado respirando
    static final KeyframeAnimation LAND_BACK = build("tumble_land_back", 12, true, a -> {
        key(a.body.pitch, 0, 62, Ease.LINEAR);
        key(a.body.pitch, 2, 93, Ease.INQUAD);
        key(a.body.pitch, 4, 86, Ease.OUTQUAD);
        key(a.body.pitch, 7, 90, Ease.INOUTSINE);
        key(a.body.y, 0, -0.25, Ease.LINEAR);
        key(a.body.y, 2, LIE_Y - 0.04, Ease.INQUAD);
        key(a.body.y, 4, LIE_Y + 0.06, Ease.OUTQUAD);
        key(a.body.y, 7, LIE_Y, Ease.INOUTSINE);
        key(a.head.pitch, 0, -30, Ease.LINEAR);
        key(a.head.pitch, 2, 10, Ease.INQUAD);
        key(a.head.pitch, 5, -25, Ease.OUTBACK);
        key(a.head.pitch, 12, -12, Ease.INOUTSINE);
        arms(a, 0, -130, 55, -20, Ease.LINEAR);
        arms(a, 2, -40, 85, -5, Ease.INQUAD);
        arms(a, 5, -15, 62, -25, Ease.OUTBACK);
        arms(a, 12, -10, 55, -15, Ease.INOUTSINE);
        legs(a, 0, -45, -10, 40, 20, Ease.LINEAR);
        legs(a, 2, -30, 5, 10, 5, Ease.INQUAD);
        legs(a, 5, -8, -28, 8, 40, Ease.OUTBACK);
        legs(a, 12, -4, -24, 5, 35, Ease.INOUTSINE);
    });

    // Levantarse despacio: se incorpora sentado apoyando las manos atrás, gira a una rodilla y se pone de pie (con un pequeño rebote)
    static final KeyframeAnimation RISE_BACK = build("tumble_rise_back", 16, false, a -> {
        key(a.body.pitch, 0, 90, Ease.LINEAR);
        key(a.body.pitch, 5, 25, Ease.INOUTSINE);
        key(a.body.pitch, 10, -22, Ease.INOUTSINE);
        key(a.body.pitch, 14, 4, Ease.OUTBACK);
        key(a.body.pitch, 16, 0, Ease.INOUTSINE);
        key(a.body.y, 0, LIE_Y, Ease.LINEAR);
        key(a.body.y, 5, -0.6, Ease.INOUTSINE);
        key(a.body.y, 10, -0.42, Ease.INOUTSINE);
        key(a.body.y, 14, 0.02, Ease.OUTBACK);
        key(a.body.y, 16, 0, Ease.INOUTSINE);
        key(a.head.pitch, 0, -12, Ease.LINEAR);
        key(a.head.pitch, 5, 10, Ease.INOUTSINE);
        key(a.head.pitch, 10, 15, Ease.INOUTSINE);
        key(a.head.pitch, 16, 0, Ease.INOUTSINE);
        arms(a, 0, -10, 55, -15, Ease.LINEAR);
        arms(a, 5, 40, 25, -10, Ease.INOUTSINE);
        arms(a, 10, -35, 18, -40, Ease.INOUTSINE);
        arms(a, 14, 8, 6, -12, Ease.OUTBACK);
        arms(a, 16, 0, 5, 0, Ease.INOUTSINE);
        legs(a, 0, -4, -24, 5, 35, Ease.LINEAR);
        legs(a, 5, -85, -70, 25, 60, Ease.INOUTSINE);
        legs(a, 10, -70, 25, 95, 105, Ease.INOUTSINE);
        legs(a, 14, 4, -4, 6, 6, Ease.OUTBACK);
        legs(a, 16, 0, 0, 0, 0, Ease.INOUTSINE);
    });

    // Espacio: levantarse de un salto (como un resorte). Encoge las piernas sobre el pecho, las lanza adelante y arriba y cae de pie
    // agachado, con rebote
    static final KeyframeAnimation QUICK_BACK = build("tumble_quick_back", 10, false, a -> {
        key(a.body.pitch, 0, 90, Ease.LINEAR);
        key(a.body.pitch, 2, 115, Ease.OUTQUAD);
        key(a.body.pitch, 5, 15, Ease.INQUAD);
        key(a.body.pitch, 7, -18, Ease.OUTQUAD);
        key(a.body.pitch, 10, 0, Ease.OUTBACK);
        key(a.body.y, 0, LIE_Y, Ease.LINEAR);
        key(a.body.y, 2, LIE_Y + 0.05, Ease.OUTQUAD);
        key(a.body.y, 5, -0.2, Ease.INQUAD);
        key(a.body.y, 7, -0.24, Ease.OUTQUAD);
        key(a.body.y, 10, 0, Ease.OUTBACK);
        key(a.head.pitch, 0, -12, Ease.LINEAR);
        key(a.head.pitch, 2, -35, Ease.OUTQUAD);
        key(a.head.pitch, 7, 15, Ease.OUTQUAD);
        key(a.head.pitch, 10, 0, Ease.OUTBACK);
        arms(a, 0, -10, 55, -15, Ease.LINEAR);
        arms(a, 2, -170, 20, -70, Ease.OUTQUAD);
        arms(a, 5, -120, 30, -10, Ease.INQUAD);
        arms(a, 7, -40, 30, -30, Ease.OUTQUAD);
        arms(a, 10, 0, 5, 0, Ease.OUTBACK);
        legs(a, 0, -4, -24, 5, 35, Ease.LINEAR);
        legs(a, 2, -135, -130, 110, 115, Ease.OUTQUAD);
        legs(a, 5, -30, -45, 70, 75, Ease.INQUAD);
        legs(a, 7, -30, 10, 55, 50, Ease.OUTQUAD);
        legs(a, 10, 0, 0, 0, 0, Ease.OUTBACK);
    });

    // ---- BOCA ABAJO

    // Despedido hacia delante: el cuerpo se va adelante, brazos estirados para frenar la caída, piernas atrás
    static final KeyframeAnimation AIR_FRONT = build("tumble_air_front", 9, true, a -> {
        key(a.body.pitch, 0, 0, Ease.LINEAR);
        key(a.body.pitch, 3, -30, Ease.OUTCUBIC);
        key(a.body.pitch, 9, -60, Ease.INOUTSINE);
        key(a.body.y, 0, 0, Ease.LINEAR);
        key(a.body.y, 9, -0.25, Ease.INOUTSINE);
        key(a.head.pitch, 0, 0, Ease.LINEAR);
        key(a.head.pitch, 3, -30, Ease.OUTBACK);
        key(a.head.pitch, 9, -45, Ease.INOUTSINE);
        arms(a, 0, 0, 5, 0, Ease.LINEAR);
        arms(a, 3, -60, 30, -10, Ease.OUTBACK);
        arms(a, 9, -95, 25, -15, Ease.INOUTSINE);
        legs(a, 0, 0, 0, 0, 0, Ease.LINEAR);
        legs(a, 3, 35, 10, 30, 45, Ease.OUTBACK);
        legs(a, 9, 25, 5, 25, 35, Ease.INOUTSINE);
    });

    // De bruces contra el suelo, con las manos por delante (los codos ceden), rebote y quieto
    static final KeyframeAnimation LAND_FRONT = build("tumble_land_front", 12, true, a -> {
        key(a.body.pitch, 0, -60, Ease.LINEAR);
        key(a.body.pitch, 2, -93, Ease.INQUAD);
        key(a.body.pitch, 4, -86, Ease.OUTQUAD);
        key(a.body.pitch, 7, -90, Ease.INOUTSINE);
        key(a.body.y, 0, -0.25, Ease.LINEAR);
        key(a.body.y, 2, LIE_Y - 0.04, Ease.INQUAD);
        key(a.body.y, 4, LIE_Y + 0.06, Ease.OUTQUAD);
        key(a.body.y, 7, LIE_Y, Ease.INOUTSINE);
        key(a.head.pitch, 0, -45, Ease.LINEAR);
        key(a.head.pitch, 2, -20, Ease.INQUAD);
        key(a.head.pitch, 5, -55, Ease.OUTBACK);
        key(a.head.pitch, 12, -48, Ease.INOUTSINE);
        arms(a, 0, -95, 25, -15, Ease.LINEAR);
        arms(a, 2, -150, 35, -70, Ease.INQUAD);
        arms(a, 5, -165, 30, -95, Ease.OUTBACK);
        arms(a, 12, -160, 32, -90, Ease.INOUTSINE);
        legs(a, 0, 25, 5, 25, 35, Ease.LINEAR);
        legs(a, 2, 5, -5, 10, 5, Ease.INQUAD);
        legs(a, 5, 4, -6, 0, 18, Ease.OUTBACK);
        legs(a, 12, 2, -6, 0, 15, Ease.INOUTSINE);
    });

    // Levantarse despacio desde boca abajo: flexión de brazos, una rodilla adelante y de pie
    static final KeyframeAnimation RISE_FRONT = build("tumble_rise_front", 16, false, a -> {
        key(a.body.pitch, 0, -90, Ease.LINEAR);
        key(a.body.pitch, 5, -70, Ease.INOUTSINE);
        key(a.body.pitch, 10, -28, Ease.INOUTSINE);
        key(a.body.pitch, 14, 4, Ease.OUTBACK);
        key(a.body.pitch, 16, 0, Ease.INOUTSINE);
        key(a.body.y, 0, LIE_Y, Ease.LINEAR);
        key(a.body.y, 5, -0.4, Ease.INOUTSINE);
        key(a.body.y, 10, -0.4, Ease.INOUTSINE);
        key(a.body.y, 14, 0.02, Ease.OUTBACK);
        key(a.body.y, 16, 0, Ease.INOUTSINE);
        key(a.head.pitch, 0, -48, Ease.LINEAR);
        key(a.head.pitch, 5, -40, Ease.INOUTSINE);
        key(a.head.pitch, 10, -10, Ease.INOUTSINE);
        key(a.head.pitch, 16, 0, Ease.INOUTSINE);
        arms(a, 0, -160, 32, -90, Ease.LINEAR);
        arms(a, 5, -80, 15, -5, Ease.INOUTSINE);
        arms(a, 10, -25, 15, -35, Ease.INOUTSINE);
        arms(a, 14, 8, 6, -12, Ease.OUTBACK);
        arms(a, 16, 0, 5, 0, Ease.INOUTSINE);
        legs(a, 0, 2, -6, 0, 15, Ease.LINEAR);
        legs(a, 5, 20, 15, 60, 70, Ease.INOUTSINE);
        legs(a, 10, -75, 30, 95, 100, Ease.INOUTSINE);
        legs(a, 14, 4, -4, 6, 6, Ease.OUTBACK);
        legs(a, 16, 0, 0, 0, 0, Ease.INOUTSINE);
    });

    // Espacio desde boca abajo: un empujón fuerte con los brazos, las piernas pasan por debajo y queda de pie agachado
    static final KeyframeAnimation QUICK_FRONT = build("tumble_quick_front", 10, false, a -> {
        key(a.body.pitch, 0, -90, Ease.LINEAR);
        key(a.body.pitch, 2, -95, Ease.OUTQUAD);
        key(a.body.pitch, 5, -45, Ease.INQUAD);
        key(a.body.pitch, 7, -15, Ease.OUTQUAD);
        key(a.body.pitch, 10, 0, Ease.OUTBACK);
        key(a.body.y, 0, LIE_Y, Ease.LINEAR);
        key(a.body.y, 2, LIE_Y - 0.03, Ease.OUTQUAD);
        key(a.body.y, 5, -0.25, Ease.INQUAD);
        key(a.body.y, 7, -0.22, Ease.OUTQUAD);
        key(a.body.y, 10, 0, Ease.OUTBACK);
        key(a.head.pitch, 0, -48, Ease.LINEAR);
        key(a.head.pitch, 5, -30, Ease.INQUAD);
        key(a.head.pitch, 10, 0, Ease.OUTBACK);
        arms(a, 0, -160, 32, -90, Ease.LINEAR);
        arms(a, 2, -110, 20, -60, Ease.OUTQUAD);
        arms(a, 5, -60, 25, 0, Ease.INQUAD);
        arms(a, 7, -30, 35, -25, Ease.OUTQUAD);
        arms(a, 10, 0, 5, 0, Ease.OUTBACK);
        legs(a, 0, 2, -6, 0, 15, Ease.LINEAR);
        legs(a, 2, 15, 10, 30, 40, Ease.OUTQUAD);
        legs(a, 5, -95, -80, 110, 115, Ease.INQUAD);
        legs(a, 7, -35, 10, 60, 55, Ease.OUTQUAD);
        legs(a, 10, 0, 0, 0, 0, Ease.OUTBACK);
    });

    // ---- LA BARRIDA (patada deslizante): las piernas se van hacia delante de golpe y cae de espaldas casi en el sitio, rápido
    static final KeyframeAnimation SWEEP_AIR = build("tumble_sweep_air", 6, true, a -> {
        key(a.body.pitch, 0, 0, Ease.LINEAR);
        key(a.body.pitch, 2, 35, Ease.OUTQUAD);
        key(a.body.pitch, 6, 72, Ease.INQUAD);
        key(a.body.y, 0, 0, Ease.LINEAR);
        key(a.body.y, 6, -0.4, Ease.INQUAD);
        key(a.head.pitch, 0, 0, Ease.LINEAR);
        key(a.head.pitch, 2, 30, Ease.OUTBACK);
        key(a.head.pitch, 6, -35, Ease.INOUTSINE);
        // Los brazos se van atrás por instinto, para frenar la caída
        arms(a, 0, 0, 5, 0, Ease.LINEAR);
        arms(a, 2, -150, 50, -25, Ease.OUTBACK);
        arms(a, 6, -60, 70, -15, Ease.INOUTSINE);
        // Las piernas, barridas: salen por delante, una más alta que la otra, casi rectas
        legs(a, 0, 0, 0, 0, 0, Ease.LINEAR);
        legs(a, 2, -70, -40, 15, 25, Ease.OUTQUAD);
        legs(a, 6, -40, -20, 15, 30, Ease.INOUTSINE);
    });

    // ---- LA RECUPERACIÓN (pulsar ESQUIVAR justo antes de tocar el suelo). Tres: rodando hacia delante, rodando hacia atrás y en el sitio
    // (apoyando una mano y de pie de un salto). TECH_TICKS de largo: al acabar está de pie

    // Voltereta hacia delante: se hace una bola, rueda una vuelta entera y se levanta en guardia
    static final KeyframeAnimation TECH_FORWARD = build("tumble_tech_forward", 9, false, a -> {
        key(a.body.pitch, 0, 30, Ease.LINEAR);
        key(a.body.pitch, 2, -70, Ease.INQUAD);
        key(a.body.pitch, 5, -250, Ease.LINEAR);
        key(a.body.pitch, 7, -345, Ease.OUTQUAD);
        key(a.body.pitch, 9, -360, Ease.OUTBACK);
        key(a.body.y, 0, -0.2, Ease.LINEAR);
        key(a.body.y, 2, -0.55, Ease.INQUAD);
        key(a.body.y, 5, -0.7, Ease.LINEAR);
        key(a.body.y, 7, -0.35, Ease.OUTQUAD);
        key(a.body.y, 9, 0, Ease.OUTBACK);
        key(a.head.pitch, 0, -10, Ease.LINEAR);
        key(a.head.pitch, 2, 35, Ease.INQUAD);
        key(a.head.pitch, 7, 25, Ease.OUTQUAD);
        key(a.head.pitch, 9, 0, Ease.OUTBACK);
        // Brazos: las manos tocan el suelo primero y luego se recogen, codos doblados
        arms(a, 0, -120, 40, -20, Ease.LINEAR);
        arms(a, 2, -150, 20, -60, Ease.INQUAD);
        arms(a, 5, -40, 15, -100, Ease.LINEAR);
        arms(a, 7, -20, 20, -45, Ease.OUTQUAD);
        arms(a, 9, 0, 5, 0, Ease.OUTBACK);
        // Piernas: recogidas contra el pecho (bola) y a plantarse de pie, una más adelantada
        legs(a, 0, -40, -15, 40, 25, Ease.LINEAR);
        legs(a, 2, -110, -100, 120, 115, Ease.INQUAD);
        legs(a, 5, -120, -110, 130, 125, Ease.LINEAR);
        legs(a, 7, -45, 20, 70, 40, Ease.OUTQUAD);
        legs(a, 9, 0, 0, 0, 0, Ease.OUTBACK);
    });

    // Voltereta hacia atrás: cae sobre la espalda, rueda hacia atrás por encima del hombro y queda de pie agachado
    static final KeyframeAnimation TECH_BACK = build("tumble_tech_back", 9, false, a -> {
        key(a.body.pitch, 0, 40, Ease.LINEAR);
        key(a.body.pitch, 2, 110, Ease.INQUAD);
        key(a.body.pitch, 5, 260, Ease.LINEAR);
        key(a.body.pitch, 7, 345, Ease.OUTQUAD);
        key(a.body.pitch, 9, 360, Ease.OUTBACK);
        key(a.body.y, 0, -0.25, Ease.LINEAR);
        key(a.body.y, 2, -0.6, Ease.INQUAD);
        key(a.body.y, 5, -0.7, Ease.LINEAR);
        key(a.body.y, 7, -0.35, Ease.OUTQUAD);
        key(a.body.y, 9, 0, Ease.OUTBACK);
        key(a.head.pitch, 0, -20, Ease.LINEAR);
        key(a.head.pitch, 2, 40, Ease.INQUAD);
        key(a.head.pitch, 7, 20, Ease.OUTQUAD);
        key(a.head.pitch, 9, 0, Ease.OUTBACK);
        // Las manos junto a las orejas empujan el suelo por encima de la cabeza
        arms(a, 0, -130, 50, -20, Ease.LINEAR);
        arms(a, 2, -170, 25, -110, Ease.INQUAD);
        arms(a, 5, -175, 20, -70, Ease.LINEAR);
        arms(a, 7, -60, 30, -30, Ease.OUTQUAD);
        arms(a, 9, 0, 5, 0, Ease.OUTBACK);
        legs(a, 0, -45, -10, 40, 20, Ease.LINEAR);
        legs(a, 2, -120, -110, 110, 120, Ease.INQUAD);
        legs(a, 5, -100, -115, 120, 130, Ease.LINEAR);
        legs(a, 7, -40, 15, 75, 45, Ease.OUTQUAD);
        legs(a, 9, 0, 0, 0, 0, Ease.OUTBACK);
    });

    // En el sitio: planta una mano en el suelo justo al caer, el cuerpo rebota sobre ella y queda de pie de un salto (en guardia)
    static final KeyframeAnimation TECH_IN_PLACE = build("tumble_tech_in_place", 9, false, a -> {
        key(a.body.pitch, 0, 45, Ease.LINEAR);
        key(a.body.pitch, 2, 55, Ease.OUTQUAD);
        key(a.body.pitch, 4, 10, Ease.INOUTSINE);
        key(a.body.pitch, 6, -18, Ease.OUTQUAD);
        key(a.body.pitch, 9, 0, Ease.OUTBACK);
        key(a.body.roll, 0, 0, Ease.LINEAR);
        key(a.body.roll, 2, -18, Ease.OUTQUAD);
        key(a.body.roll, 5, 6, Ease.INOUTSINE);
        key(a.body.roll, 9, 0, Ease.OUTBACK);
        key(a.body.y, 0, -0.3, Ease.LINEAR);
        key(a.body.y, 2, -0.5, Ease.OUTQUAD);
        key(a.body.y, 4, -0.3, Ease.INOUTSINE);
        key(a.body.y, 6, -0.18, Ease.OUTQUAD);
        key(a.body.y, 9, 0, Ease.OUTBACK);
        key(a.head.pitch, 0, -25, Ease.LINEAR);
        key(a.head.pitch, 2, 5, Ease.OUTQUAD);
        key(a.head.pitch, 6, 15, Ease.OUTQUAD);
        key(a.head.pitch, 9, 0, Ease.OUTBACK);
        // La mano derecha se planta atrás y abajo (codo que cede y empuja); la izquierda, al aire para equilibrar
        key(a.rightArm.pitch, 0, -120, Ease.LINEAR);
        key(a.rightArm.pitch, 2, 30, Ease.OUTQUAD);
        key(a.rightArm.pitch, 5, -20, Ease.INOUTSINE);
        key(a.rightArm.pitch, 9, 0, Ease.OUTBACK);
        key(a.rightArm.roll, 0, 40, Ease.LINEAR);
        key(a.rightArm.roll, 2, 30, Ease.OUTQUAD);
        key(a.rightArm.roll, 9, 5, Ease.OUTBACK);
        key(a.rightArm.bend, 0, -20, Ease.LINEAR);
        key(a.rightArm.bend, 2, -55, Ease.OUTQUAD);
        key(a.rightArm.bend, 5, -10, Ease.INOUTSINE);
        key(a.rightArm.bend, 9, 0, Ease.OUTBACK);
        key(a.leftArm.pitch, 0, -120, Ease.LINEAR);
        key(a.leftArm.pitch, 2, -150, Ease.OUTQUAD);
        key(a.leftArm.pitch, 5, -60, Ease.INOUTSINE);
        key(a.leftArm.pitch, 9, 0, Ease.OUTBACK);
        key(a.leftArm.roll, 0, -40, Ease.LINEAR);
        key(a.leftArm.roll, 2, -70, Ease.OUTQUAD);
        key(a.leftArm.roll, 9, -5, Ease.OUTBACK);
        key(a.leftArm.bend, 0, -20, Ease.LINEAR);
        key(a.leftArm.bend, 5, -35, Ease.INOUTSINE);
        key(a.leftArm.bend, 9, 0, Ease.OUTBACK);
        legs(a, 0, -45, -10, 40, 20, Ease.LINEAR);
        legs(a, 2, -80, -30, 95, 70, Ease.OUTQUAD);
        legs(a, 4, -55, 15, 90, 60, Ease.INOUTSINE);
        legs(a, 6, -25, 15, 45, 30, Ease.OUTQUAD);
        legs(a, 9, 0, 0, 0, 0, Ease.OUTBACK);
    });

    // Los dos brazos a la vez (abiertos en espejo): inclinación, apertura y codo
    private static void arms(KeyframeAnimation.AnimationBuilder a, int tick, double pitch, double spread, double elbow, Ease ease) {
        key(a.rightArm.pitch, tick, pitch, ease);
        key(a.leftArm.pitch, tick, pitch * 0.92, ease);
        key(a.rightArm.roll, tick, spread, ease);
        key(a.leftArm.roll, tick, -spread, ease);
        key(a.rightArm.bend, tick, elbow, ease);
        key(a.leftArm.bend, tick, elbow, ease);
    }

    // Las piernas, cada una con su ángulo y su rodilla (nunca iguales: así no parece un muñeco rígido)
    private static void legs(KeyframeAnimation.AnimationBuilder a, int tick, double right, double left, double rightKnee, double leftKnee,
            Ease ease) {
        key(a.rightLeg.pitch, tick, right, ease);
        key(a.leftLeg.pitch, tick, left, ease);
        key(a.rightLeg.bend, tick, rightKnee, ease);
        key(a.leftLeg.bend, tick, leftKnee, ease);
    }
}
