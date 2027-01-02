package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.TideRig.v;

import java.util.HashMap;
import java.util.Map;

import com.comfyghoster.comfyscombat.SpinAction;
import com.comfyghoster.comfyscombat.Strike;
import com.comfyghoster.comfyscombat.TideRide;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.AnimationBuilder;

// Todas las animaciones del TRIDENTE, el estilo MAREA: reposo, golpes, guardia, bloqueo, parry, carga, giros y la ola montada. Cada pose dice dónde va el
// asta y TideRig coloca los brazos (ver ahí las medidas). Se mueve como el agua: cada golpe se retira (la resaca) y rompe. Los normales pinchan con las puntas; los remates barren o giran
// con el mango. Todos salen de la misma GUARDIA y vuelven a ella: de perfil, el hombro del arma por delante y el asta cruzada a la cintura
final class TideAnimations {
    // La guardia: {giro, inclinación, ladeo, altura}, agarre, puntas y piernas
    private static final double[] GUARD_BODY = v(56, -6, 0, -0.08);
    private static final double[] GUARD_GRIP = v(4, -6.5, 8.6);
    private static final double[] GUARD_TIPS = v(-0.05, 0.26, 0.96);
    private static final double[] GUARD_LEGS = v(-20, 34, 18, 24);

    private static final Map<String, KeyframeAnimation> CACHE = new HashMap<>();
    static final int BLOCK_LENGTH = 10;
    static final int PARRY_LENGTH = 17;

    private TideAnimations() {
    }

    private static TideRig rig(int end, boolean left) {
        return new TideRig(end, left ? -1.0 : 1.0);
    }

    private static TideRig fromGuard(int end, boolean left) {
        return rig(end, left).at(0, GUARD_BODY, GUARD_GRIP, GUARD_TIPS, GUARD_LEGS);
    }

    private static TideRig toGuard(TideRig rig, int end) {
        return rig.at(end, GUARD_BODY, GUARD_GRIP, GUARD_TIPS, GUARD_LEGS);
    }

    // ================================================================================================================ Los golpes
    static KeyframeAnimation strike(Strike strike, boolean left) {
        return CACHE.computeIfAbsent(strike.name() + left, k -> SpinAnimations.build("tide_" + k.toLowerCase(java.util.Locale.ROOT), strike.length, false,
                a -> strikeRig(strike, left).bake(a)));
    }

    static TideRig strikeRig(Strike strike, boolean left) {
        int end = strike.length;
        int hit = strike.impact;
        TideRig rig = fromGuard(end, left);
        switch (strike) {
            // Barrido de fuera adentro: se abre hacia el lado del arma con el peso atrás y cruza todo el frente, arrastrando la cadera
            case TIDE_SWEEP_R -> rig
                    .at(3, v(-26, 2, -5, -0.05), v(6.5, -5, 7, 7), v(0.94, 0.16, -0.2), v(16, 34, -14, 20))
                    .at(hit, v(22, -12, 0, -0.16), v(3.5, -5, 9.4, 11), v(0.1, -0.02, 1), v(-10, 30, 12, 34))
                    .at(hit + 3, v(70, -8, 6, -0.1), v(1.5, -6, 9.6, 11), v(-0.95, 0.06, 0.25), v(-24, 42, 22, 20))
                    .at(end - 1.5, v(66, -7, 2, -0.09), v(3, -6.4, 9.3, 8), v(-0.3, 0.22, 0.93), v(-21, 36, 19, 23));
            // ...y de dentro afuera: la ola que vuelve
            case TIDE_SWEEP_L -> rig
                    .at(1.3, v(68, -5, 3, -0.07), v(3, -6, 9.3, 8), v(-0.42, 0.22, 0.88), v(-21, 37, 19, 24))
                    .at(3, v(76, -4, 5, -0.06), v(1.5, -5, 9.6, 11), v(-0.95, 0.14, -0.05), v(-22, 40, 20, 24))
                    .at(hit, v(26, -12, 0, -0.16), v(3.5, -5, 9.4, 11), v(-0.05, -0.02, 1), v(-12, 32, 14, 34))
                    .at(hit + 3, v(-28, -6, -6, -0.08), v(6.5, -5.5, 7, 7), v(0.94, 0.08, 0.1), v(14, 24, -18, 36));
            // Estocada: recoge el asta junto a la cadera y la lanza recta, con el brazo y la zancada enteros detrás
            case TIDE_THRUST -> rig
                    .at(2.5, v(66, 5, 0, -0.14), v(3, -8.5, 7), v(0, 0.06, 1), v(-8, 44, 12, 40))
                    .at(hit, v(74, -15, 0, -0.24), v(12.5, -4, 6), v(0, -0.02, 1), v(-46, 50, 36, 10))
                    .at(hit + 2, v(74, -15, 0, -0.24), v(12.5, -4.3, 6), v(0, -0.04, 1), v(-45, 50, 35, 12));
            // Remolino: una vuelta entera con el asta abierta a la altura de la cintura, subiendo y bajando como el agua
            case TIDE_TWIRL -> {
                rig.atBody(3, v(-8, -2, -4, -0.14), v(6, -6, 7.5), v(0.92, -0.14, 0.38), v(10, 34, -10, 34));
                rig.atBody(hit - 5, v(140, -8, 3, 0.02), v(6, -4.5, 7.6), v(0.92, 0.12, 0.36), v(4, 20, -4, 62));
                rig.atBody(hit, v(330, -12, -3, -0.1), v(6, -6, 7.6), v(0.92, -0.1, 0.38), v(-12, 30, 12, 40));
                rig.atBody(hit + 3, v(408, -10, 2, -0.12), v(5, -6.5, 8.2), v(0.9, 0.1, 0.45), v(-18, 36, 16, 28));
                return rig.at(end, v(360 + GUARD_BODY[0], GUARD_BODY[1], GUARD_BODY[2], GUARD_BODY[3]), GUARD_GRIP, GUARD_TIPS, GUARD_LEGS);
            }
            // Marejada: agachado, las puntas casi en el suelo a un lado; sube por delante hasta quedar estirado de puntillas
            case TIDE_RISE -> rig
                    .at(4, v(36, -20, -4, -0.3), v(5.5, -7, 8, 10), v(0.45, -0.6, 0.66), v(-52, 92, -10, 74))
                    .at(hit, v(16, -6, 0, -0.06), v(3.5, -3.5, 9.4, 11), v(0.1, 0.3, 0.95), v(-22, 34, 16, 20))
                    .at(hit + 3, v(0, 12, 4, 0.1), v(3, 2.5, 8.6, 9), v(0.16, 0.93, 0.35), v(-4, 6, 12, 8));
            // ROMPIENTE: se recoge, la ola crece (salta con el tridente en alto), y rompe clavando las puntas en el suelo delante, con una rodilla abajo
            case TIDE_CRASH -> rig
                    .at(3, v(40, -10, 0, -0.2), v(4, -7, 9, 6), v(0.1, 0.34, 0.94), v(-30, 62, 4, 54))
                    .at(8, v(4, 16, 0, 0.34), v(2.5, 4.5, 8, 10), v(0.12, 0.94, -0.3), v(-18, 64, -34, 74))
                    .at(hit, v(12, -38, 0, -0.38), v(2.5, -5, 9.6, 11), v(0.04, -0.62, 0.78), v(22, 84, -56, 78))
                    .at(hit + 5, v(14, -34, 0, -0.35), v(2.5, -5.4, 9.6, 11), v(0.04, -0.64, 0.77), v(20, 80, -54, 74))
                    .at(end - 2, v(50, -14, 0, -0.16), v(3.4, -6.2, 9.2, 8), v(-0.05, 0.02, 1), v(-8, 48, -2, 40));
            // Al derribado: el asta derecha, con las puntas abajo, sube con las dos manos y baja a plomo
            case TIDE_GROUND_STAB -> rig
                    .at(4, v(18, 8, 0, 0.06), v(2, -1, 9, 2), v(0.36, -0.9, 0.24), v(-4, 12, 8, 14))
                    .at(hit, v(14, -30, 0, -0.34), v(1.5, -7, 9.4, 4), v(0.3, -0.92, 0.26), v(24, 70, -48, 70))
                    .at(hit + 3, v(14, -28, 0, -0.31), v(1.5, -6.7, 9.4, 4), v(0.3, -0.92, 0.26), v(22, 66, -46, 66));
            // ---- LAS ESTOCADAS: recogen el asta junto a la cadera y la disparan, resbalando por la mano de atrás; cada una con su cuerpo
            // Al pecho: seca y corta
            case TIDE_STAB -> rig
                    .at(1.7, v(62, 1, 0, -0.1), v(2.5, -7.4, 7.8), v(-0.02, 0.1, 1), v(-14, 40, 16, 32))
                    .at(hit, v(68, -12, 0, -0.16), v(11.6, -4.4, 6.6, 2), v(0, 0, 1), v(-34, 42, 28, 12))
                    .at(hit + 1.5, v(68, -12, 0, -0.16), v(11.4, -4.6, 6.6, 2), v(0, -0.01, 1), v(-33, 42, 27, 14));
            // A las piernas: se hunde en la zancada y pincha hacia abajo
            case TIDE_STAB_LOW -> rig
                    .at(1.7, v(52, -6, -3, -0.2), v(3, -5.4, 8.6), v(0.02, -0.06, 1), v(-26, 58, 14, 50))
                    .at(hit, v(64, -22, -4, -0.36), v(10.8, -7.2, 6.8, 3), v(0, -0.3, 0.95), v(-52, 84, 42, 30))
                    .at(hit + 1.5, v(64, -21, -4, -0.35), v(10.6, -7.3, 6.8, 3), v(0, -0.32, 0.95), v(-51, 82, 41, 32));
            // A la cabeza: se agacha un instante y sube con las piernas detrás del asta
            case TIDE_STAB_HIGH -> rig
                    .at(1.7, v(56, -8, 3, -0.2), v(3, -8.4, 8), v(0, 0.3, 0.95), v(-28, 62, 10, 50))
                    .at(hit, v(64, 4, 5, 0.04), v(10.6, 0.4, 6.8, 3), v(0, 0.46, 0.89), v(-20, 14, 24, 6))
                    .at(hit + 1.5, v(64, 4, 5, 0.03), v(10.4, 0.2, 6.8, 3), v(0, 0.47, 0.88), v(-20, 15, 23, 8));
            // Doble: una a cada lado del cuello del enemigo; la segunda con el cuerpo entero
            case TIDE_STAB_DOUBLE -> rig
                    .at(1.7, v(62, 1, 0, -0.1), v(2.8, -7.2, 8.4, 2), v(-0.03, 0.1, 1), v(-14, 40, 16, 32))
                    .at(strike.impactTick(0), v(66, -9, 3, -0.13), v(10.6, -4, 7, 2), v(-0.1, 0.04, 1), v(-28, 38, 22, 16))
                    .at(strike.impactTick(0) + 2.6, v(58, 2, -2, -0.15), v(2.6, -7.6, 8.2), v(0.04, 0.08, 1), v(-16, 46, 18, 40))
                    .at(strike.impactTick(1), v(76, -16, -2, -0.24), v(12.4, -4, 6.2, 3), v(0.07, -0.01, 1), v(-46, 52, 38, 10))
                    .at(strike.impactTick(1) + 1.6, v(76, -15, -2, -0.23), v(12.2, -4.2, 6.2, 3), v(0.07, -0.03, 1), v(-45, 52, 37, 12));
            // En el aire: lo alza sobre el hombro y lo clava hacia abajo y adelante
            case TIDE_AIR -> rig
                    .at(3, v(30, 14, -4, 0), v(4, 1.5, 8.4, 4), v(0.1, -0.25, 0.96), v(24, 70, -16, 46))
                    .at(hit, v(54, -24, 0, 0), v(7, -6, 9, 8), v(0, -0.68, 0.73), v(-8, 40, 24, 62))
                    .at(hit + 2.5, v(54, -24, 0, 0), v(7.4, -6.8, 8.6, 6), v(0, -0.7, 0.71), v(-10, 38, 24, 58));
            // DESLIZÁNDOSE: aún tumbado atrás baja las puntas, las clava en el suelo delante (primer impacto), y el impulso lo levanta agarrado al asta:
            // pasa las dos piernas juntas y patea DE FRENTE (segundo impacto)
            case TIDE_SLIDE -> rig
                    .at(2, v(46, 12, 0, -0.46), v(3.3, -3, 9.3, 9), v(0.05, 0.35, 0.93), v(-58, 52, -66, 40))
                    .at(strike.impactTick(0), v(14, 12, 0, -0.5), v(3, -4, 9.5, 11), v(0.14, -0.6, 0.78), v(-46, 66, -50, 58))
                    .at(strike.impactTick(1) - 2, v(4, 24, 0, -0.1), v(3, -2.5, 9.2, 9), v(0.36, -0.84, 0.4), v(-60, 100, -62, 100))
                    .at(strike.impactTick(1), v(-8, 38, 0, 0.1), v(7, -1.5, 7.5, 4), v(0.42, -0.9, 0), v(-54, 2, -56, 4))
                    .at(strike.impactTick(1) + 2, v(-8, 36, 0, 0.08), v(7, -1.5, 7.5, 4), v(0.42, -0.9, -0.02), v(-52, 6, -54, 8))
                    .at(end - 4, v(24, -6, 0, -0.24), v(4, -6, 9.2, 8), v(0.15, -0.1, 0.97), v(-36, 64, 6, 52));
            default -> {
            }
        }
        return toGuard(rig, end);
    }

    // ================================================================================================================ La guardia y el parry
    // Cubriéndose: el asta cruzada delante del pecho, agarrada con las dos manos bien separadas
    private static final double[] COVER_BODY = v(-14, -6, 0, -0.12);
    private static final double[] COVER_GRIP = v(5.6, -3.6, 9);
    private static final double[] COVER_TIPS = v(0.9, 0.42, 0.1);
    private static final double[] COVER_LEGS = v(24, 20, -34, 52);

    static KeyframeAnimation cover(boolean left) {
        return CACHE.computeIfAbsent("cover" + left, k -> SpinAnimations.build("tide_cover", 2, true,
                a -> rig(2, left).at(0, COVER_BODY, COVER_GRIP, COVER_TIPS, COVER_LEGS).bake(a)));
    }

    // Un golpe para en el asta: la empuja a su encuentro, cede con el impacto y se rehace
    static KeyframeAnimation block(boolean left) {
        return CACHE.computeIfAbsent("block" + left, k -> SpinAnimations.build("tide_block", BLOCK_LENGTH, false, a -> blockRig(left).bake(a)));
    }

    static TideRig blockRig(boolean left) {
        return rig(BLOCK_LENGTH, left).at(0, COVER_BODY, COVER_GRIP, COVER_TIPS, COVER_LEGS)
                .at(2, v(-18, -12, 0, -0.14), v(5.6, -1.5, 9.3), v(0.95, 0.28, 0.1), v(26, 20, -40, 56))
                .at(4, v(-8, 7, 0, -0.22), v(5.8, -3, 7.2), v(0.93, 0.34, -0.02), v(30, 40, -42, 76))
                .at(BLOCK_LENGTH, COVER_BODY, COVER_GRIP, COVER_TIPS, COVER_LEGS);
    }

    // EL PARRY: alza el asta con las dos manos y el mango recibe el golpe de lleno; empuja hacia arriba, y con el rebote el asta gira delante de él como un
    // remolino (las puntas bajan por su lado, pasan por delante y suben por el otro) hasta volver a la guardia
    static KeyframeAnimation parry(boolean left) {
        return CACHE.computeIfAbsent("parry" + left, k -> SpinAnimations.build("tide_parry", PARRY_LENGTH, false, a -> parryRig(left).bake(a)));
    }

    static TideRig parryRig(boolean left) {
        return rig(PARRY_LENGTH, left).at(0, COVER_BODY, COVER_GRIP, COVER_TIPS, COVER_LEGS)
                .at(2, v(-16, -10, 0, -0.16), v(5.8, 1.6, 8.8), v(0.99, 0.08, 0.06), v(28, 26, -44, 66))
                .at(5, v(-18, -4, 0, -0.02), v(5.8, 3, 8.6), v(0.99, 0.1, 0.1), v(22, 12, -32, 36))
                .at(8, v(-30, -4, -5, -0.08), v(5.5, -2, 8.8, 5), v(0.72, -0.5, 0.5), v(20, 24, -26, 40))
                .at(11, v(8, -8, 0, -0.12), v(3.2, -4, 9.6, 11), v(0.15, -0.4, 0.9), v(22, 24, -32, 48))
                .at(14, v(10, -7, 2, -0.12), v(3.6, -3.8, 9.6, 10), v(0.3, 0.55, 0.78), v(24, 20, -34, 52))
                .at(PARRY_LENGTH, COVER_BODY, COVER_GRIP, COVER_TIPS, COVER_LEGS);
    }

    // ================================================================================================================ El reposo
    // Tranquilo: el tridente de pie a su lado, con el extremo apoyado en el suelo, la otra mano en la cadera y el peso en una pierna. Respira, y el asta
    // se mece apenas
    static KeyframeAnimation calm(boolean left) {
        return CACHE.computeIfAbsent("calm" + left, k -> SpinAnimations.buildLoop("tide_calm", 90, a -> calmRig(left).bake(a)));
    }

    static TideRig calmRig(boolean left) {
        double[] legs = v(3, 3, -11, 20);
        return rig(90, left).hands(TideRig.Hands.OTHER_ON_HIP)
                .at(0, v(-6, 1, 2, -0.01), v(8.6, -5.8, 4.6), v(0.05, 1, 0.03), legs)
                .at(22, v(-5, 2.5, 2.4, 0), v(8.7, -5.6, 4.7), v(0.07, 1, 0), legs)
                .at(45, v(-7, 1, 1.6, -0.01), v(8.6, -5.8, 4.5), v(0.03, 1, 0.05), v(4, 4, -13, 23))
                .at(68, v(-8, 2.5, 2, 0), v(8.5, -5.6, 4.6), v(0.04, 1, 0.08), v(4, 4, -13, 23))
                .at(90, v(-6, 1, 2, -0.01), v(8.6, -5.8, 4.6), v(0.05, 1, 0.03), legs);
    }

    // En plena pelea: la guardia, respirando, con las puntas dibujando un óvalo pequeño
    static KeyframeAnimation ready(boolean left) {
        return CACHE.computeIfAbsent("ready" + left, k -> SpinAnimations.buildLoop("tide_ready", 48, a -> readyRig(left).bake(a)));
    }

    static TideRig readyRig(boolean left) {
        return fromGuard(48, left)
                .at(12, v(57, -7, 1, -0.1), v(4, -6.8, 8.6), v(0.02, 0.3, 0.95), v(-21, 37, 19, 27))
                .at(24, v(55, -8, 0, -0.12), v(4, -7.1, 8.5), v(0.05, 0.22, 0.96), v(-22, 40, 19, 30))
                .at(36, v(56, -7, -1, -0.1), v(4, -6.8, 8.6), v(-0.02, 0.18, 0.97), v(-21, 37, 19, 27))
                .at(48, GUARD_BODY, GUARD_GRIP, GUARD_TIPS, GUARD_LEGS);
    }

    // Andando y corriendo: a una mano junto al costado, las puntas delante y arriba. Solo ese brazo: lo demás sigue con los pasos
    static KeyframeAnimation carry(boolean left) {
        return CACHE.computeIfAbsent("carry" + left, k -> SpinAnimations.buildLoop("tide_carry", 20, a -> carryRig(left).bake(a)));
    }

    // Andando y corriendo con la otra mano libre: A DOS MANOS, cruzado delante del pecho, las puntas arriba hacia el lado del arma
    static KeyframeAnimation carryBoth(boolean left) {
        return CACHE.computeIfAbsent("carryBoth" + left, k -> SpinAnimations.buildLoop("tide_carry_both", 20, a -> carryBothRig(left).bake(a)));
    }

    static TideRig carryBothRig(boolean left) {
        double[] none = v(0, 0, 0, 0);
        return rig(20, left).armsOnly()
                .at(0, none, v(2.6, -7.6, 7.4), v(0.62, 0.66, 0.42), none)
                .at(10, none, v(2.6, -7.1, 7.7), v(0.58, 0.7, 0.42), none)
                .at(20, none, v(2.6, -7.6, 7.4), v(0.62, 0.66, 0.42), none);
    }

    static TideRig carryRig(boolean left) {
        double[] none = v(0, 0, 0, 0);
        return rig(20, left).hands(TideRig.Hands.MAIN_ONLY).armsOnly()
                .at(0, none, v(8.4, -9.6, 2), v(0.08, 0.5, 0.86), none)
                .at(10, none, v(8.4, -9.2, 2.6), v(0.08, 0.56, 0.82), none)
                .at(20, none, v(8.4, -9.6, 2), v(0.08, 0.5, 0.86), none);
    }

    // ================================================================================================================ La carga, los giros y la ola
    // En los giros el asta va quieta respecto al pecho, abierta al lado del arma (el cuerpo es el que da las vueltas)
    private static final double[] SPIN_GRIP = v(6, -5.5, 7.6);
    private static final double[] SPIN_TIPS = v(0.92, -0.06, 0.38);

    // La animación de espada "base" con los brazos y el asta del tridente (null = esa acción no cambia)
    static KeyframeAnimation spin(SpinAction action, KeyframeAnimation base, boolean running, boolean left) {
        if (base == null || action.isKick() || action.isAxe() || action.isFlurry() || action.isRunSlash()) {
            return base;
        }
        return CACHE.computeIfAbsent("spin" + action + base.endTick + running + left + System.identityHashCode(base), k -> {
            AnimationBuilder b = base.mutableCopy();
            // (borrados, no solo apagados: al escribir los del tridente se volverían a encender, y los brazos saltarían de unos a otros)
            wipe(b.rightArm);
            wipe(b.leftArm);
            wipe(b.rightItem);
            wipe(b.leftItem);
            double[] none = v(0, 0, 0, 0);
            TideRig rig = rig(base.endTick, left).armsOnly();
            if (action.isChargeStart()) {
                // Cargando: quieto, enroscado con el asta baja; corriendo, arrastrándola detrás como quien recoge el agua
                if (running) {
                    rig.atBody(0, none, v(8, -7.5, 3), v(0.66, -0.42, -0.62), none);
                } else {
                    rig.atBody(0, none, v(6.4, -7, 7), v(0.9, -0.24, 0.36), none);
                }
            } else {
                rig.atBody(0, none, v(6.4, -7, 7), v(0.9, -0.24, 0.36), none).atBody(3, none, SPIN_GRIP, SPIN_TIPS, none)
                        .atBody(Math.max(4, base.endTick - 4), none, SPIN_GRIP, SPIN_TIPS, none)
                        .atBody(base.endTick, none, v(4.5, -6.5, 8.4), v(0.84, 0.26, 0.5), none);
            }
            rig.bake(b);
            return b.build();
        });
    }

    private static void wipe(KeyframeAnimation.StateCollection part) {
        for (var axis : new KeyframeAnimation.StateCollection.State[] { part.x, part.y, part.z, part.pitch, part.yaw, part.roll, part.bend, part.bendDirection }) {
            if (axis != null) {
                axis.getKeyFrames().clear();
                axis.setEnabled(false);
            }
        }
    }

    // LA OLA MONTADA (soltar la carga en movimiento): de un salto se sube a la cresta, de perfil y con las rodillas dobladas, las puntas señalando el camino;
    // al romper la ola baja con ella y clava el paso
    static KeyframeAnimation ride(boolean great, boolean left) {
        int end = TideRide.ticks(great) + TideRide.LANDING_TICKS;
        return CACHE.computeIfAbsent("ride" + great + left, k -> SpinAnimations.build("tide_ride", end, false, a -> rideRig(great, left).bake(a)));
    }

    static TideRig rideRig(boolean great, boolean left) {
        int last = TideRide.ticks(great);
        int end = last + TideRide.LANDING_TICKS;
        double top = great ? 0.85 : 0.65;
        TideRig rig = rig(end, left)
                .at(0, v(-20, -14, 0, -0.06), v(8, -7.5, 4), v(0.75, -0.35, -0.5), v(10, 30, -20, 30))
                .at(3, v(50, -4, -4, top * 0.9), v(4, -5, 8.8), v(0, 0.3, 0.95), v(-46, 84, -6, 76));
        // (surfeando: se mece con la ola)
        double sway = 1.0;
        for (int t = 6; t < last - 1; t += 3) {
            rig.at(t, v(66 + 4 * sway, -10 - 3 * sway, 6 * sway, top + 0.05 * sway), v(4.2, -5.5 + 0.5 * sway, 8.8, 3), v(-0.04, 0.02 + 0.08 * sway, 1),
                    v(-50, 80 + 6 * sway, 10, 66 - 6 * sway));
            sway = -sway;
        }
        rig.at(last, v(30, -30, 0, 0.1), v(3, -4.5, 9.5, 11), v(0.08, -0.45, 0.89), v(-34, 74, 20, 40))
                .at(last + 3, v(48, -20, 0, -0.28), v(3.4, -6, 9.4, 8), v(0.05, -0.2, 0.98), v(-40, 84, 26, 40));
        return toGuard(rig, end);
    }
}
