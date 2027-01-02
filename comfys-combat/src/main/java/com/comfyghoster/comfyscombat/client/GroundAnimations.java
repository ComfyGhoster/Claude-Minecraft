package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.build;
import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;

// LAS ANIMACIONES DE LOS REMATES AL SUELO (mirando abajo a un derribado) Y DE LOS LANZADORES de las herramientas (mirando arriba).
// Van aparte de WeaponAnimations y FistAnimations porque cada una lleva todo el cuerpo a mano: las PATADAS y PISOTONES (valen con
// cualquier cosa en la mano: con un arma, el brazo del arma se queda en guardia sujetándola bien y el otro brazo hace de contrapeso),
// los golpes al suelo de cada arma (el cuerpo se dobla, las rodillas ceden, la cadera acompaña) y los golpes de abajo arriba.
// Para un diestro; los zurdos, en espejo (m = -1). Signos como en el resto del mod: cuerpo hacia delante = pitch negativo, brazo alzado
// = pitch negativo (-90 al frente, -180 arriba), pierna adelantada = pitch negativo, rodillas dobladas en positivo y codos en negativo
// (bendy-lib). body.y en bloques (negativo = agacharse)
final class GroundAnimations {
    private static final Map<Long, KeyframeAnimation> CACHE = new ConcurrentHashMap<>();

    private GroundAnimations() {
    }

    // ¿Es uno de los golpes que anima esta clase?
    static boolean handles(Strike strike) {
        // (el remate al suelo del mazo va con los demás golpes de mazo: MaceAnimations)
        return (strike.isGroundFinisher() && !strike.isMace() && !strike.isTide()) || strike == Strike.PICK_UPPER || strike == Strike.SHOVEL_UPPER || strike == Strike.HOE_UPPER
                || strike == Strike.SHIELD_UPPERCUT;
    }

    // armed = lleva algo en la mano principal (las patadas lo mantienen sujeto en guardia)
    static KeyframeAnimation of(Strike strike, boolean leftHanded, boolean armed) {
        long key = ((long) strike.ordinal() << 2) | (leftHanded ? 1L : 0L) | (armed ? 2L : 0L);
        return CACHE.computeIfAbsent(key, k -> build("ground_" + strike.name().toLowerCase() + (leftHanded ? "_left" : "_right")
                + (armed ? "_armed" : ""), strike.length, false, a -> {
                    animate(a, strike, leftHanded, armed);
                    BladeRig.apply(a, strike, leftHanded);
                }));
    }

    private static void animate(KeyframeAnimation.AnimationBuilder a, Strike strike, boolean leftHanded, boolean armed) {
        double m = leftHanded ? -1.0 : 1.0;
        Parts p = new Parts(a, leftHanded);
        int end = strike.length;
        switch (strike) {
            // ---- PISOTÓN: la rodilla sube muy alta, el cuerpo se echa un poco atrás para cargar y el pie baja con todo el peso;
            // la otra rodilla cede al recibir el golpe. El brazo libre se abre para equilibrar
            case GROUND_STOMP -> {
                body(a, 0, 0, 0, 0, Ease.LINEAR);
                body(a, 3, 8, 6 * m, 0.06, Ease.INQUAD);
                body(a, 5, -16, -4 * m, -0.16, Ease.OUTQUAD);
                body(a, 7, -12, -2 * m, -0.12, Ease.INOUTSINE);
                body(a, end, 0, 0, 0, Ease.INOUTSINE);
                key(a.head.pitch, 0, 0, Ease.LINEAR);
                key(a.head.pitch, 3, 15, Ease.INQUAD);
                key(a.head.pitch, 5, 30, Ease.OUTQUAD);
                key(a.head.pitch, end, 0, Ease.INOUTSINE);
                leg(p.mainLeg, 0, 0, 0, Ease.LINEAR);
                leg(p.mainLeg, 3, -80, 105, Ease.INQUAD);
                leg(p.mainLeg, 5, -22, 18, Ease.OUTQUAD);
                leg(p.mainLeg, 7, -20, 22, Ease.INOUTSINE);
                leg(p.mainLeg, end, 0, 0, Ease.INOUTSINE);
                leg(p.otherLeg, 0, 0, 0, Ease.LINEAR);
                leg(p.otherLeg, 3, 4, 12, Ease.INQUAD);
                leg(p.otherLeg, 5, 14, 38, Ease.OUTQUAD);
                leg(p.otherLeg, 7, 12, 30, Ease.INOUTSINE);
                leg(p.otherLeg, end, 0, 0, Ease.INOUTSINE);
                kickArms(a, p, m, armed, 3, 5, end);
            }
            // ---- PUNTAPIÉ BAJO: la pierna se recoge atrás y sale con la punta del pie a ras de suelo; el cuerpo se echa atrás al patear
            case GROUND_TOE_KICK -> {
                body(a, 0, 0, 0, 0, Ease.LINEAR);
                body(a, 2, -6, -8 * m, -0.04, Ease.INQUAD);
                body(a, 4, 10, 10 * m, -0.06, Ease.OUTQUAD);
                body(a, 6, 6, 6 * m, -0.04, Ease.INOUTSINE);
                body(a, end, 0, 0, 0, Ease.INOUTSINE);
                leg(p.mainLeg, 0, 0, 0, Ease.LINEAR);
                leg(p.mainLeg, 2, 28, 75, Ease.INQUAD);
                leg(p.mainLeg, 4, -58, 8, Ease.OUTQUAD);
                leg(p.mainLeg, 6, -40, 30, Ease.INOUTSINE);
                leg(p.mainLeg, end, 0, 0, Ease.INOUTSINE);
                leg(p.otherLeg, 0, 0, 0, Ease.LINEAR);
                leg(p.otherLeg, 2, -6, 20, Ease.INQUAD);
                leg(p.otherLeg, 4, 8, 28, Ease.OUTQUAD);
                leg(p.otherLeg, end, 0, 0, Ease.INOUTSINE);
                kickArms(a, p, m, armed, 2, 4, end);
            }
            // ---- PATADA QUE APARTA: la cadera gira, la pierna se recoge muy atrás y barre de plano por delante (hace rodar al tirado)
            case GROUND_PUNT -> {
                body(a, 0, 0, 0, 0, Ease.LINEAR);
                body(a, 3, -8, -22 * m, -0.08, Ease.INQUAD);
                body(a, 5, 14, 24 * m, -0.1, Ease.OUTQUAD);
                body(a, 8, 8, 14 * m, -0.06, Ease.INOUTSINE);
                body(a, end, 0, 0, 0, Ease.INOUTSINE);
                leg(p.otherLeg, 0, 0, 0, Ease.LINEAR);
                leg(p.otherLeg, 3, 42, 95, Ease.INQUAD);
                leg(p.otherLeg, 5, -82, 6, Ease.OUTQUAD);
                leg(p.otherLeg, 8, -50, 35, Ease.INOUTSINE);
                leg(p.otherLeg, end, 0, 0, Ease.INOUTSINE);
                key(p.otherLeg.yaw, 0, 0, Ease.LINEAR);
                key(p.otherLeg.yaw, 3, 12 * m, Ease.INQUAD);
                key(p.otherLeg.yaw, 5, -18 * m, Ease.OUTQUAD);
                key(p.otherLeg.yaw, end, 0, Ease.INOUTSINE);
                leg(p.mainLeg, 0, 0, 0, Ease.LINEAR);
                leg(p.mainLeg, 3, -8, 28, Ease.INQUAD);
                leg(p.mainLeg, 5, 10, 32, Ease.OUTQUAD);
                leg(p.mainLeg, end, 0, 0, Ease.INOUTSINE);
                kickArms(a, p, m, armed, 3, 5, end);
            }
            // ---- DOBLE PISOTÓN SALTANDO: un saltito con las rodillas recogidas, los dos pies caen juntos; otra vez, más fuerte
            case JUMP_STOMP -> {
                body(a, 0, 0, 0, 0, Ease.LINEAR);
                body(a, 3, 6, 0, 0.34, Ease.INQUAD);
                body(a, 6, -14, 0, -0.18, Ease.OUTQUAD);
                body(a, 9, 8, 0, 0.3, Ease.INQUAD);
                body(a, 12, -20, 0, -0.24, Ease.OUTQUAD);
                body(a, 14, -12, 0, -0.14, Ease.INOUTSINE);
                body(a, end, 0, 0, 0, Ease.INOUTSINE);
                key(a.head.pitch, 0, 0, Ease.LINEAR);
                key(a.head.pitch, 6, 28, Ease.OUTQUAD);
                key(a.head.pitch, 12, 32, Ease.OUTQUAD);
                key(a.head.pitch, end, 0, Ease.INOUTSINE);
                for (int i = 0; i < 2; i++) {
                    var legPart = i == 0 ? p.mainLeg : p.otherLeg;
                    double d = i == 0 ? 1.0 : 0.85;
                    leg(legPart, 0, 0, 0, Ease.LINEAR);
                    leg(legPart, 3, -55 * d, 95 * d, Ease.INQUAD);
                    leg(legPart, 6, -16 * d, 30, Ease.OUTQUAD);
                    leg(legPart, 9, -60 * d, 100 * d, Ease.INQUAD);
                    leg(legPart, 12, -18 * d, 36, Ease.OUTQUAD);
                    leg(legPart, 14, -14 * d, 30, Ease.INOUTSINE);
                    leg(legPart, end, 0, 0, Ease.INOUTSINE);
                }
                kickArms(a, p, m, armed, 3, 6, end);
            }
            // ---- PUÑETAZO AL SUELO: hinca una rodilla y clava el puño en el que está tirado, con el hombro detrás
            case GROUND_POUND -> {
                body(a, 0, 0, 0, 0, Ease.LINEAR);
                body(a, 3, 6, 14 * m, -0.05, Ease.INQUAD);
                body(a, 6, -52, -10 * m, -0.46, Ease.OUTQUAD);
                body(a, 9, -46, -6 * m, -0.42, Ease.INOUTSINE);
                body(a, end, 0, 0, 0, Ease.INOUTSINE);
                arm(p.main, 0, 0, 0, 0, 0, Ease.LINEAR);
                arm(p.main, 3, -165, 10 * m, 15 * m, -70, Ease.INQUAD);
                // (el cuerpo ya va doblado 50°: el brazo casi recto respecto a él = el puño al suelo)
                arm(p.main, 6, 12, -6 * m, 4 * m, -4, Ease.OUTQUAD);
                arm(p.main, 9, 8, -4 * m, 4 * m, -12, Ease.INOUTSINE);
                arm(p.main, end, 0, 0, 0, 0, Ease.INOUTSINE);
                arm(p.other, 0, 0, 0, 0, 0, Ease.LINEAR);
                arm(p.other, 3, -40, 0, -25 * m, -40, Ease.INQUAD);
                arm(p.other, 6, -20, 10 * m, -30 * m, -55, Ease.OUTQUAD);
                arm(p.other, end, 0, 0, 0, 0, Ease.INOUTSINE);
                leg(p.otherLeg, 0, 0, 0, Ease.LINEAR);
                leg(p.otherLeg, 3, -20, 30, Ease.INQUAD);
                leg(p.otherLeg, 6, -62, 100, Ease.OUTQUAD);
                leg(p.otherLeg, 9, -60, 98, Ease.INOUTSINE);
                leg(p.otherLeg, end, 0, 0, Ease.INOUTSINE);
                leg(p.mainLeg, 0, 0, 0, Ease.LINEAR);
                leg(p.mainLeg, 3, 10, 20, Ease.INQUAD);
                leg(p.mainLeg, 6, 38, 112, Ease.OUTQUAD);
                leg(p.mainLeg, 9, 36, 108, Ease.INOUTSINE);
                leg(p.mainLeg, end, 0, 0, Ease.INOUTSINE);
            }
            // ---- ESPADA: ESTOCADA ABAJO con las dos manos en la empuñadura, la punta al suelo, el cuerpo doblado en zancada
            case GROUND_STAB -> {
                body(a, 0, 0, 0, 0, Ease.LINEAR);
                body(a, 3, 10, 8 * m, 0.05, Ease.INQUAD);
                body(a, 6, -42, -6 * m, -0.32, Ease.OUTQUAD);
                body(a, 9, -38, -4 * m, -0.3, Ease.INOUTSINE);
                body(a, end, 0, 0, 0, Ease.INOUTSINE);
                arm(p.main, 0, 0, 0, 0, 0, Ease.LINEAR);
                arm(p.main, 3, -170, 6 * m, 0, -35, Ease.INQUAD);
                arm(p.main, 6, -8, -8 * m, 0, -6, Ease.OUTQUAD);
                arm(p.main, 9, -10, -8 * m, 0, -10, Ease.INOUTSINE);
                arm(p.main, end, 0, 0, 0, 0, Ease.INOUTSINE);
                arm(p.other, 0, 0, 0, 0, 0, Ease.LINEAR);
                arm(p.other, 3, -165, 14 * m, -6 * m, -40, Ease.INQUAD);
                arm(p.other, 6, -12, 16 * m, -6 * m, -10, Ease.OUTQUAD);
                arm(p.other, 9, -14, 16 * m, -6 * m, -12, Ease.INOUTSINE);
                arm(p.other, end, 0, 0, 0, 0, Ease.INOUTSINE);
                item(p.item, 0, 0, Ease.LINEAR);
                item(p.item, 3, -30, Ease.INQUAD);
                item(p.item, 6, 105, Ease.OUTQUAD);
                item(p.item, 9, 105, Ease.INOUTSINE);
                item(p.item, end, 0, Ease.INOUTSINE);
                lunge(a, p, 3, 6, 9, end);
            }
            // ---- HACHA: HACHAZO AL SUELO, por encima de la cabeza, a una mano y con todo el peso (el otro brazo equilibra); piernas abiertas
            case AXE_GROUND_CHOP -> {
                body(a, 0, 0, 0, 0, Ease.LINEAR);
                body(a, 5, 16, 6 * m, 0.06, Ease.INQUAD);
                body(a, 9, -48, -4 * m, -0.34, Ease.OUTQUAD);
                body(a, 12, -44, -2 * m, -0.32, Ease.INOUTSINE);
                body(a, end, 0, 0, 0, Ease.INOUTSINE);
                arm(p.main, 0, 0, 0, 0, 0, Ease.LINEAR);
                arm(p.main, 5, -188, 8 * m, 0, -48, Ease.INQUAD);
                arm(p.main, 9, -10, -6 * m, 0, -4, Ease.OUTQUAD);
                arm(p.main, 12, -8, -6 * m, 0, -8, Ease.INOUTSINE);
                arm(p.main, end, 0, 0, 0, 0, Ease.INOUTSINE);
                arm(p.other, 0, 0, 0, 0, 0, Ease.LINEAR);
                arm(p.other, 5, -84, 4 * m, -28 * m, -20, Ease.INQUAD);
                arm(p.other, 9, 44, 0, -50 * m, -36, Ease.OUTQUAD);
                arm(p.other, 12, 40, 0, -46 * m, -40, Ease.INOUTSINE);
                arm(p.other, end, 0, 0, 0, 0, Ease.INOUTSINE);
                item(p.item, 0, 0, Ease.LINEAR);
                item(p.item, 5, -45, Ease.INQUAD);
                item(p.item, 9, 70, Ease.OUTQUAD);
                item(p.item, 12, 70, Ease.INOUTSINE);
                item(p.item, end, 0, Ease.INOUTSINE);
                leg(p.otherLeg, 0, 0, 0, Ease.LINEAR);
                leg(p.otherLeg, 5, -12, 18, Ease.INQUAD);
                leg(p.otherLeg, 9, -38, 58, Ease.OUTQUAD);
                leg(p.otherLeg, 12, -36, 55, Ease.INOUTSINE);
                leg(p.otherLeg, end, 0, 0, Ease.INOUTSINE);
                leg(p.mainLeg, 0, 0, 0, Ease.LINEAR);
                leg(p.mainLeg, 5, 6, 10, Ease.INQUAD);
                leg(p.mainLeg, 9, 28, 24, Ease.OUTQUAD);
                leg(p.mainLeg, 12, 26, 22, Ease.INOUTSINE);
                leg(p.mainLeg, end, 0, 0, Ease.INOUTSINE);
                key(p.otherLeg.roll, 0, 0, Ease.LINEAR);
                key(p.otherLeg.roll, 9, -8 * m, Ease.OUTQUAD);
                key(p.otherLeg.roll, end, 0, Ease.INOUTSINE);
                key(p.mainLeg.roll, 0, 0, Ease.LINEAR);
                key(p.mainLeg.roll, 9, 8 * m, Ease.OUTQUAD);
                key(p.mainLeg.roll, end, 0, Ease.INOUTSINE);
            }
            // ---- PICO: lo alza con una mano y lo clava de punta en el tirado; el brazo libre atrás de contrapeso
            case PICK_GROUND_STRIKE, HOE_GROUND_STRIKE -> {
                boolean hoe = strike == Strike.HOE_GROUND_STRIKE;
                body(a, 0, 0, 0, 0, Ease.LINEAR);
                body(a, 4, 10, (hoe ? 18 : 10) * m, 0.04, Ease.INQUAD);
                body(a, 7, -38, (hoe ? -14 : -6) * m, -0.28, Ease.OUTQUAD);
                body(a, 10, -34, (hoe ? -12 : -4) * m, -0.26, Ease.INOUTSINE);
                body(a, end, 0, 0, 0, Ease.INOUTSINE);
                arm(p.main, 0, 0, 0, 0, 0, Ease.LINEAR);
                arm(p.main, 4, -178, (hoe ? 28 : 10) * m, (hoe ? 22 : 12) * m, -72, Ease.INQUAD);
                arm(p.main, 7, -14, (hoe ? -10 : -4) * m, 2 * m, -4, Ease.OUTQUAD);
                arm(p.main, 10, -16, (hoe ? -10 : -4) * m, 2 * m, -10, Ease.INOUTSINE);
                arm(p.main, end, 0, 0, 0, 0, Ease.INOUTSINE);
                arm(p.other, 0, 0, 0, 0, 0, Ease.LINEAR);
                arm(p.other, 4, -50, 0, -30 * m, -30, Ease.INQUAD);
                arm(p.other, 7, 28, 0, -38 * m, -20, Ease.OUTQUAD);
                arm(p.other, end, 0, 0, 0, 0, Ease.INOUTSINE);
                item(p.item, 0, 0, Ease.LINEAR);
                item(p.item, 4, -30, Ease.INQUAD);
                item(p.item, 7, hoe ? 95 : 75, Ease.OUTQUAD);
                item(p.item, 10, hoe ? 95 : 75, Ease.INOUTSINE);
                item(p.item, end, 0, Ease.INOUTSINE);
                lunge(a, p, 4, 7, 10, end);
            }
            // ---- PALA: la hinca a ras de suelo bajo el tirado (agachado) y la levanta de golpe lanzando tierra
            case SHOVEL_GROUND_SCOOP -> {
                body(a, 0, 0, 0, 0, Ease.LINEAR);
                body(a, 4, -40, -10 * m, -0.34, Ease.INQUAD);
                body(a, 7, -12, 8 * m, -0.18, Ease.OUTQUAD);
                body(a, 10, 6, 12 * m, -0.04, Ease.INOUTSINE);
                body(a, end, 0, 0, 0, Ease.INOUTSINE);
                arm(p.main, 0, 0, 0, 0, 0, Ease.LINEAR);
                arm(p.main, 4, -38, -10 * m, 6 * m, -12, Ease.INQUAD);
                arm(p.main, 7, -118, 4 * m, 6 * m, -20, Ease.OUTQUAD);
                arm(p.main, 10, -140, 6 * m, 6 * m, -24, Ease.INOUTSINE);
                arm(p.main, end, 0, 0, 0, 0, Ease.INOUTSINE);
                arm(p.other, 0, 0, 0, 0, 0, Ease.LINEAR);
                arm(p.other, 4, -48, 22 * m, -6 * m, -30, Ease.INQUAD);
                arm(p.other, 7, -110, 22 * m, -6 * m, -35, Ease.OUTQUAD);
                arm(p.other, 10, -128, 20 * m, -6 * m, -38, Ease.INOUTSINE);
                arm(p.other, end, 0, 0, 0, 0, Ease.INOUTSINE);
                item(p.item, 0, 0, Ease.LINEAR);
                item(p.item, 4, 55, Ease.INQUAD);
                item(p.item, 7, -10, Ease.OUTQUAD);
                item(p.item, end, 0, Ease.INOUTSINE);
                leg(p.otherLeg, 0, 0, 0, Ease.LINEAR);
                leg(p.otherLeg, 4, -50, 85, Ease.INQUAD);
                leg(p.otherLeg, 7, -30, 45, Ease.OUTQUAD);
                leg(p.otherLeg, end, 0, 0, Ease.INOUTSINE);
                leg(p.mainLeg, 0, 0, 0, Ease.LINEAR);
                leg(p.mainLeg, 4, 20, 70, Ease.INQUAD);
                leg(p.mainLeg, 7, 12, 30, Ease.OUTQUAD);
                leg(p.mainLeg, end, 0, 0, Ease.INOUTSINE);
            }
            // ---- ESCUDO EN LA MANO: lo sube con las dos manos y lo deja caer de canto, aplastando; se agacha con el golpe
            case SHIELD_CRUSH -> {
                body(a, 0, 0, 0, 0, Ease.LINEAR);
                body(a, 4, 14, 0, 0.06, Ease.INQUAD);
                body(a, 8, -46, 0, -0.4, Ease.OUTQUAD);
                body(a, 11, -42, 0, -0.38, Ease.INOUTSINE);
                body(a, end, 0, 0, 0, Ease.INOUTSINE);
                arm(p.main, 0, 0, 0, 0, 0, Ease.LINEAR);
                arm(p.main, 4, -176, -8 * m, 0, -30, Ease.INQUAD);
                arm(p.main, 8, -6, -12 * m, 0, -8, Ease.OUTQUAD);
                arm(p.main, end, 0, 0, 0, 0, Ease.INOUTSINE);
                arm(p.other, 0, 0, 0, 0, 0, Ease.LINEAR);
                arm(p.other, 4, -176, 20 * m, -10 * m, -32, Ease.INQUAD);
                arm(p.other, 8, -8, 26 * m, -10 * m, -10, Ease.OUTQUAD);
                arm(p.other, end, 0, 0, 0, 0, Ease.INOUTSINE);
                item(p.item, 0, 0, Ease.LINEAR);
                item(p.item, 4, 20, Ease.INQUAD);
                item(p.item, 8, -40, Ease.OUTQUAD);
                item(p.item, end, 0, Ease.INOUTSINE);
                squat(a, p, 4, 8, 11, end);
            }
            // ---- LANZADORES: agacharse cargando abajo y subir el golpe de abajo arriba estirándose (el enemigo sale volando arriba)
            case PICK_UPPER, HOE_UPPER, SHOVEL_UPPER, SHIELD_UPPERCUT -> {
                boolean twoHands = strike == Strike.SHOVEL_UPPER || strike == Strike.HOE_UPPER;
                int load = strike.impact - 3;
                int hit = strike.impact;
                double turn = strike == Strike.HOE_UPPER ? 20 : strike == Strike.SHIELD_UPPERCUT ? 6 : 12;
                body(a, 0, 0, 0, 0, Ease.LINEAR);
                body(a, load, -22, -turn * m, -0.24, Ease.INQUAD);
                body(a, hit, 14, turn * m, 0.12, Ease.OUTQUAD);
                body(a, hit + 3, 8, turn * 0.6 * m, 0.06, Ease.INOUTSINE);
                body(a, end, 0, 0, 0, Ease.INOUTSINE);
                key(a.head.pitch, 0, 0, Ease.LINEAR);
                key(a.head.pitch, load, 10, Ease.INQUAD);
                key(a.head.pitch, hit, -30, Ease.OUTQUAD);
                key(a.head.pitch, end, 0, Ease.INOUTSINE);
                arm(p.main, 0, 0, 0, 0, 0, Ease.LINEAR);
                arm(p.main, load, 25, -12 * m, 10 * m, -20, Ease.INQUAD);
                arm(p.main, hit, -168, 6 * m, 8 * m, -12, Ease.OUTQUAD);
                arm(p.main, hit + 3, -160, 6 * m, 8 * m, -18, Ease.INOUTSINE);
                arm(p.main, end, 0, 0, 0, 0, Ease.INOUTSINE);
                if (twoHands) {
                    arm(p.other, 0, 0, 0, 0, 0, Ease.LINEAR);
                    arm(p.other, load, 10, 18 * m, -6 * m, -30, Ease.INQUAD);
                    arm(p.other, hit, -150, 18 * m, -6 * m, -30, Ease.OUTQUAD);
                    arm(p.other, end, 0, 0, 0, 0, Ease.INOUTSINE);
                } else {
                    arm(p.other, 0, 0, 0, 0, 0, Ease.LINEAR);
                    arm(p.other, load, -50, 0, -25 * m, -40, Ease.INQUAD);
                    arm(p.other, hit, 30, 0, -40 * m, -15, Ease.OUTQUAD);
                    arm(p.other, end, 0, 0, 0, 0, Ease.INOUTSINE);
                }
                item(p.item, 0, 0, Ease.LINEAR);
                item(p.item, load, -40, Ease.INQUAD);
                item(p.item, hit, 55, Ease.OUTQUAD);
                item(p.item, end, 0, Ease.INOUTSINE);
                leg(p.otherLeg, 0, 0, 0, Ease.LINEAR);
                leg(p.otherLeg, load, -35, 70, Ease.INQUAD);
                leg(p.otherLeg, hit, -8, 6, Ease.OUTQUAD);
                leg(p.otherLeg, end, 0, 0, Ease.INOUTSINE);
                leg(p.mainLeg, 0, 0, 0, Ease.LINEAR);
                leg(p.mainLeg, load, 18, 60, Ease.INQUAD);
                leg(p.mainLeg, hit, 10, 4, Ease.OUTQUAD);
                leg(p.mainLeg, end, 0, 0, Ease.INOUTSINE);
            }
            default -> {
            }
        }
    }

    // Las partes del lado del arma y del otro (en espejo para los zurdos)
    private static final class Parts {
        final KeyframeAnimation.StateCollection main;
        final KeyframeAnimation.StateCollection other;
        final KeyframeAnimation.StateCollection mainLeg;
        final KeyframeAnimation.StateCollection otherLeg;
        final KeyframeAnimation.StateCollection item;

        Parts(KeyframeAnimation.AnimationBuilder a, boolean leftHanded) {
            main = leftHanded ? a.leftArm : a.rightArm;
            other = leftHanded ? a.rightArm : a.leftArm;
            mainLeg = leftHanded ? a.leftLeg : a.rightLeg;
            otherLeg = leftHanded ? a.rightLeg : a.leftLeg;
            item = leftHanded ? a.leftItem : a.rightItem;
        }
    }

    // Los brazos durante una patada o un pisotón. Con un arma: el brazo del arma en guardia, sujetándola firme delante del pecho (se
    // mueve poco, solo lo que arrastra el cuerpo); sin nada, los dos puños en guardia. El brazo libre se abre al cargar y baja al golpe
    // (contrapeso). side = hacia qué lado se abre (m del brazo libre)
    private static void kickArms(KeyframeAnimation.AnimationBuilder a, Parts p, double m, boolean armed, int load, int hit, int end) {
        if (armed) {
            arm(p.main, 0, 0, 0, 0, 0, Ease.LINEAR);
            arm(p.main, load, -42, -8 * m, 6 * m, -48, Ease.INQUAD);
            arm(p.main, hit, -50, -12 * m, 4 * m, -40, Ease.OUTQUAD);
            arm(p.main, end, 0, 0, 0, 0, Ease.INOUTSINE);
            item(p.item, 0, 0, Ease.LINEAR);
            item(p.item, load, -20, Ease.INQUAD);
            item(p.item, hit, -14, Ease.OUTQUAD);
            item(p.item, end, 0, Ease.INOUTSINE);
        } else {
            arm(p.main, 0, 0, 0, 0, 0, Ease.LINEAR);
            arm(p.main, load, -70, -12 * m, 4 * m, -95, Ease.INQUAD);
            arm(p.main, hit, -60, -16 * m, 4 * m, -90, Ease.OUTQUAD);
            arm(p.main, end, 0, 0, 0, 0, Ease.INOUTSINE);
        }
        arm(p.other, 0, 0, 0, 0, 0, Ease.LINEAR);
        arm(p.other, load, -70, 10 * m, -48 * m, -30, Ease.INQUAD);
        arm(p.other, hit, -25, 6 * m, -42 * m, -20, Ease.OUTQUAD);
        arm(p.other, end, 0, 0, 0, 0, Ease.INOUTSINE);
    }

    // Zancada al golpear al suelo: la pierna del otro lado adelantada y muy doblada, la del arma atrás
    private static void lunge(KeyframeAnimation.AnimationBuilder a, Parts p, int load, int hit, int hold, int end) {
        leg(p.otherLeg, 0, 0, 0, Ease.LINEAR);
        leg(p.otherLeg, load, -10, 20, Ease.INQUAD);
        leg(p.otherLeg, hit, -48, 72, Ease.OUTQUAD);
        leg(p.otherLeg, hold, -46, 70, Ease.INOUTSINE);
        leg(p.otherLeg, end, 0, 0, Ease.INOUTSINE);
        leg(p.mainLeg, 0, 0, 0, Ease.LINEAR);
        leg(p.mainLeg, load, 6, 12, Ease.INQUAD);
        leg(p.mainLeg, hit, 32, 10, Ease.OUTQUAD);
        leg(p.mainLeg, hold, 30, 12, Ease.INOUTSINE);
        leg(p.mainLeg, end, 0, 0, Ease.INOUTSINE);
    }

    // Sentadillas: las dos rodillas ceden a la vez (pies paralelos, algo abiertos)
    private static void squat(KeyframeAnimation.AnimationBuilder a, Parts p, int load, int hit, int hold, int end) {
        for (var legPart : new KeyframeAnimation.StateCollection[] { p.mainLeg, p.otherLeg }) {
            leg(legPart, 0, 0, 0, Ease.LINEAR);
            leg(legPart, load, -4, 10, Ease.INQUAD);
            leg(legPart, hit, -42, 80, Ease.OUTQUAD);
            leg(legPart, hold, -40, 78, Ease.INOUTSINE);
            leg(legPart, end, 0, 0, Ease.INOUTSINE);
        }
    }

    private static void body(KeyframeAnimation.AnimationBuilder a, int tick, double pitch, double yaw, double y, Ease ease) {
        key(a.body.pitch, tick, pitch, ease);
        key(a.body.yaw, tick, yaw, ease);
        key(a.body.y, tick, y, ease);
    }

    // Un brazo: inclinación, giro, apertura y codo (el codo en negativo dobla)
    private static void arm(KeyframeAnimation.StateCollection arm, int tick, double pitch, double yaw, double roll, double elbow, Ease ease) {
        key(arm.pitch, tick, pitch, ease);
        key(arm.yaw, tick, yaw, ease);
        key(arm.roll, tick, roll, ease);
        key(arm.bend, tick, elbow, ease);
    }

    private static void leg(KeyframeAnimation.StateCollection leg, int tick, double pitch, double knee, Ease ease) {
        key(leg.pitch, tick, pitch, ease);
        key(leg.bend, tick, knee, ease);
    }

    // Cómo va el arma en la mano (girada sobre la muñeca: positivo = la punta hacia abajo/delante)
    private static void item(KeyframeAnimation.StateCollection item, int tick, double pitch, Ease ease) {
        // (en Player Animator, para que la punta siga al brazo el giro es negativo)
        key(item.pitch, tick, -pitch, ease);
    }
}
