package com.comfyghoster.comfyscombat.client;

import com.comfyghoster.comfyscombat.Combo;
import static com.comfyghoster.comfyscombat.client.SpinAnimations.build;
import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.comfyghoster.comfyscombat.Strike;
import com.comfyghoster.comfyscombat.StrikeShape;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.AnimationBuilder;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.KeyFrame;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection.State;
import dev.kosmx.playerAnim.core.util.Ease;
import net.minecraft.util.Mth;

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
    // Los codos en la guardia (Taijutsu, con bendy-lib): el del arma algo doblado y el otro más recogido. En los golpes, el del arma se
    // recoge antes del tajo y se estira en el impacto
    static final double MAIN_ELBOW = 25;
    static final double OTHER_ELBOW = 55;
    private static final double STANCE_LEAN = -5;
    // Guardia de ESGRIMA (golpes de espada sola): la espada igual que arriba, pero el brazo libre ALZADO atrás y abierto (algo por encima
    // de la horizontal) con el codo apenas doblado (más doblado, el antebrazo se cruzaba delante de la cara), como el contrapeso de un esgrimista. En los golpes se
    // recoge delante (señalando al rival) y en el impacto se lanza atrás y arriba (pitch ~45 y roll ~-105), cerca de esta guardia: así
    // vuelve a ella sin dar vueltas de molino. Roll negativo = abrir el brazo libre hacia fuera (para un diestro, el izquierdo; se espeja
    // con "m"). También la usa la postura en bucle (StanceAnimations)
    static final double FENCE_OTHER_PITCH = 48;
    static final double FENCE_OTHER_YAW = 0;
    static final double FENCE_OTHER_ROLL = -112;
    static final double FENCE_OTHER_ELBOW = 35;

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
        return of(strike, leftHanded, combo, step, false);
    }

    // straight = todos los pinchazos de la ráfaga al frente (con enemigos delante, a cada uno lo apunta StabGuide); si no, en abanico
    static KeyframeAnimation of(Strike strike, boolean leftHanded, int combo, int step, boolean straight) {
        if (strike.kind != Strike.Kind.SWORD) {
            return null;
        }
        boolean plain = straight && strike == Strike.FLURRY;
        long key = (plain ? 1L << 40 : 0L) | ((long) strike.ordinal() << 24) | ((long) (combo + 1) << 12) | ((long) step << 1) | (leftHanded ? 1L : 0L);
        return CACHE.computeIfAbsent(key, k -> {
            fan = plain ? 0.0 : 1.0;
            return create(strike, leftHanded, combo, step);
        });
    }

    // Cuánto se abre el abanico de la ráfaga que se está construyendo (0 = recta)
    private static double fan = 1.0;

    // ¿Este golpe es de ESGRIMA? (espada sola: ni hacha ni escudo). Los de esgrima usan la guardia de esgrima (el brazo libre alzado
    // atrás, abierto como contrapeso) y movimientos de todo el cuerpo; el hacha y el escudo siguen con su guardia de siempre
    private static boolean fencing(Strike strike, int combo) {
        return !strike.isAxe() && !strike.isShield() && !strike.isTool() && !strike.isShieldHand() && !Strike.needsShield(combo);
    }

    // ¿Este golpe lleva una VUELTA COMPLETA del cuerpo (360°)? El doble tajo en cruz (el segundo tajo arrastra al cuerpo a una vuelta
    // entera), el corte bajo (barrido girando agachado) y el tajo desde arriba cuando remata los combos largos de cuatro golpes (7 y 18),
    // que entra girando como un molinete. (Solo es animación: el daño, el alcance y los ticks de impacto no cambian)
    private static boolean spins(Strike strike, int combo) {
        return strike == Strike.X_SLASH || strike == Strike.LOW_CUT || strike == Strike.HOE_SPIN || strike == Strike.AXE_WHIRL || (strike == Strike.OVERHEAD && (combo == Combo.ASCENDING.id || combo == Combo.FEINT.id));
    }

    private static KeyframeAnimation create(Strike strike, boolean leftHanded, int combo, int step) {
        double m = leftHanded ? -1.0 : 1.0;
        String name = strike.name().toLowerCase() + (leftHanded ? "_left" : "_right") + "_" + combo + "_" + step;
        // Los golpes de la espada según la postura (a dos manos quieto, a una mano andando) van aparte: empiezan y acaban en esa postura
        if (StanceStrikes.handles(strike)) {
            return build(name, strike.length, false, a -> {
                StanceStrikes.animate(a, strike, leftHanded, combo, step);
                BladeRig.apply(a, strike, leftHanded);
            });
        }
        // El TRIDENTE va entero aparte (TideAnimations): cada pose dice dónde está el asta y de ahí salen los brazos
        if (strike.isTide()) {
            return TideAnimations.strike(strike, leftHanded);
        }
        boolean fence = fencing(strike, combo);
        boolean spin = spins(strike, combo);
        return build(name, strike.length, false, a -> {
            var main = leftHanded ? a.leftArm : a.rightArm;
            var other = leftHanded ? a.rightArm : a.leftArm;
            // La pierna del lado de la espada y la del otro lado
            var mainLeg = leftHanded ? a.leftLeg : a.rightLeg;
            var otherLeg = leftHanded ? a.rightLeg : a.leftLeg;
            // OJO con los "easing": Player Animator usa el del fotograma DE ANTES para ir al siguiente. Así, en los golpes de esgrima:
            // - en la preparación (wind-up) va el easing del golpe: INQUAD = acelera hasta el impacto (tajos), OUTCUBIC = sale disparado
            //   (estocadas)
            // - en el impacto, OUTQUAD: el seguimiento (follow-through) frena poco a poco
            // - en el último fotograma antes de la guardia, OUTBACK: se pasa un poco y vuelve, el REBOTE al asentarse
            stance(a, main, other, 0, fence ? Ease.OUTQUAD : Ease.LINEAR, m, fence);
            int end = strike.length;
            switch (strike) {
                // ---- ESGRIMA
                // Tajo de derecha a izquierda: el torso se enrosca a la derecha con la espada abierta atrás y la otra mano señala al rival;
                // el brazo cruza por delante en el impacto (tick 3) y sigue hasta el otro lado mientras la mano libre sale disparada atrás
                case SLASH_R -> {
                    arm(main, 1, -84, 108 * m, 30 * m, Ease.INQUAD);
                    arm(main, 3, -98, 0, 0, Ease.OUTQUAD);
                    arm(main, 5, -94, -108 * m, -12 * m, Ease.OUTBACK);
                    arm(other, 1, -62, 30 * m, -8 * m, Ease.INQUAD);
                    arm(other, 3, 40, -8 * m, -100 * m, Ease.OUTQUAD);
                    arm(other, 5, 48, -10 * m, -110 * m, Ease.OUTBACK);
                    torso(a, 1, -46 * m, 0, Ease.INQUAD);
                    torso(a, 3, 6 * m, -12, Ease.OUTQUAD);
                    torso(a, 5, 54 * m, -14, Ease.OUTBACK);
                }
                // Revés: la espada se recoge cruzada al otro lado (la mano libre al pecho, el torso enroscado a la izquierda) y se abre de
                // dentro hacia fuera; al acabar, la mano libre se lanza atrás y arriba para equilibrar
                case SLASH_L -> {
                    arm(main, 1, -82, -92 * m, -22 * m, Ease.INQUAD);
                    arm(main, 3, -98, 0, 0, Ease.OUTQUAD);
                    arm(main, 5, -96, 110 * m, 20 * m, Ease.OUTBACK);
                    arm(other, 1, -45, 55 * m, 0, Ease.INQUAD);
                    arm(other, 3, 38, -10 * m, -98 * m, Ease.OUTQUAD);
                    arm(other, 5, 46, -12 * m, -108 * m, Ease.OUTBACK);
                    torso(a, 1, 42 * m, -4, Ease.INQUAD);
                    torso(a, 3, -6 * m, -12, Ease.OUTQUAD);
                    torso(a, 5, -50 * m, -12, Ease.OUTBACK);
                }
                // Tajo desde arriba. Normal: las dos manos suben la espada por encima de la cabeza arqueándose atrás (casi de puntillas)
                // y bajan con todo el cuerpo, que se dobla y baja la cadera. Rematando los combos largos (7 y 18): entra GIRANDO, una
                // vuelta entera hacia la izquierda (da la espalda un instante) con los brazos abiertos en cruz, y al cerrar la vuelta
                // sube la espada y la deja caer
                case OVERHEAD -> {
                    if (spin) {
                        key(a.body.yaw, 0, 0, Ease.INOUTSINE);
                        wrapTurn(a.body.yaw, 4, 360 * m, Ease.OUTQUAD);
                        key(a.body.yaw, 5, 8 * m, Ease.OUTBACK);
                        arm(main, 2, -100, 75 * m, 30 * m, Ease.INOUTSINE);
                        arm(other, 2, -95, -65 * m, -20 * m, Ease.INOUTSINE);
                        key(a.body.pitch, 2, -6, Ease.INOUTSINE);
                        key(a.body.y, 0, Taijutsu.HIP, Ease.INOUTSINE);
                        key(a.body.y, 2, Taijutsu.HIP - 0.14, Ease.INOUTSINE);
                    } else {
                        key(a.body.yaw, 2, -10 * m, Ease.INCUBIC);
                        key(a.body.yaw, 5, 6 * m, Ease.OUTQUAD);
                        key(a.body.yaw, 7, 8 * m, Ease.OUTBACK);
                        key(a.body.y, 0, Taijutsu.HIP, Ease.OUTQUAD);
                    }
                    int up = spin ? 4 : 2;
                    arm(main, up, -178, -4 * m, 0, Ease.INCUBIC);
                    arm(main, 5, -58, -8 * m, 0, Ease.OUTQUAD);
                    arm(main, 7, -50, -8 * m, 0, Ease.OUTBACK);
                    // (la otra mano en la empuñadura: casi sin abrir)
                    arm(other, up, -165, 14 * m, -6 * m, Ease.INCUBIC);
                    arm(other, 5, -60, 14 * m, -4 * m, Ease.OUTQUAD);
                    arm(other, 7, -54, 14 * m, -4 * m, Ease.OUTBACK);
                    key(a.body.pitch, up, 14, Ease.INCUBIC);
                    key(a.body.pitch, 5, -26, Ease.OUTQUAD);
                    key(a.body.pitch, 7, -30, Ease.OUTBACK);
                    key(a.body.y, up, Taijutsu.HIP + 0.05, Ease.INCUBIC);
                    key(a.body.y, 5, Taijutsu.HIP - 0.17, Ease.OUTQUAD);
                    key(a.body.y, 7, Taijutsu.HIP - 0.21, Ease.OUTBACK);
                    key(a.body.y, end, Taijutsu.HIP, Ease.INOUTSINE);
                }
                // Tajo ascendente (el que lanza por los aires): agachado de verdad (rodilla de delante muy doblada, la de atrás estirada),
                // con la espada abajo y cruzada al otro lado; sube en diagonal hasta arriba a la derecha levantándose casi de puntillas,
                // y la mano libre sube con él, abierta (los dos brazos en alto al acabar)
                case RISING_SLASH -> {
                    arm(main, 2, -18, -100 * m, -15 * m, Ease.INQUAD);
                    arm(main, 4, -100, -5 * m, 5 * m, Ease.OUTQUAD);
                    arm(main, 6, -168, 55 * m, 20 * m, Ease.OUTBACK);
                    arm(other, 2, 30, 10 * m, -25 * m, Ease.INQUAD);
                    arm(other, 4, -20, -20 * m, -70 * m, Ease.OUTQUAD);
                    arm(other, 6, -60, -35 * m, -95 * m, Ease.OUTBACK);
                    torso(a, 2, 45 * m, -16, Ease.INQUAD);
                    torso(a, 4, 0, -6, Ease.OUTQUAD);
                    torso(a, 6, -45 * m, 10, Ease.OUTBACK);
                    key(a.body.y, 0, Taijutsu.HIP, Ease.OUTQUAD);
                    key(a.body.y, 2, Taijutsu.HIP - 0.16, Ease.INQUAD);
                    key(a.body.y, 4, Taijutsu.HIP, Ease.OUTQUAD);
                    key(a.body.y, 6, Taijutsu.HIP + 0.08, Ease.OUTBACK);
                    key(a.body.y, end, Taijutsu.HIP, Ease.INOUTSINE);
                    // Las piernas (ángulo visto = pieza - inclinación del cuerpo: se compensa para que los pies sigan en el suelo)
                    legsStance(mainLeg, otherLeg, 0, Ease.OUTQUAD);
                    leg(otherLeg, 2, -66, 95, Ease.INQUAD);
                    leg(mainLeg, 2, 29, 10, Ease.INQUAD);
                    leg(otherLeg, 4, -18, 45, Ease.OUTQUAD);
                    leg(mainLeg, 4, 14, 25, Ease.OUTQUAD);
                    leg(otherLeg, 6, -4, 12, Ease.INOUTSINE);
                    leg(mainLeg, 6, 18, 8, Ease.INOUTSINE);
                    legsStance(mainLeg, otherLeg, end, Ease.INOUTSINE);
                }
                // Estocada: el brazo se recoge un instante y sale disparado y estirado; el torso se pone de PERFIL (el hombro de la espada
                // por delante) y la mano libre, que señalaba al rival, se lanza atrás y arriba como contrapeso
                case THRUST -> {
                    arm(main, 1, -72, -10 * m, 0, Ease.OUTCUBIC);
                    arm(main, 3, -100, 34 * m, 0, Ease.OUTQUAD);
                    arm(main, 5, -98, 30 * m, 0, Ease.OUTBACK);
                    arm(other, 1, -55, 30 * m, -15 * m, Ease.OUTCUBIC);
                    arm(other, 3, 45, -8 * m, -105 * m, Ease.OUTQUAD);
                    arm(other, 5, 38, -6 * m, -100 * m, Ease.OUTBACK);
                    torso(a, 1, -14 * m, -2, Ease.OUTCUBIC);
                    torso(a, 3, 36 * m, -14, Ease.OUTQUAD);
                    torso(a, 5, 32 * m, -12, Ease.OUTBACK);
                }
                // Estocada a FONDO (lunge de esgrima), con paso cruzado: primero se estira el brazo y el cuerpo se pone de perfil; luego la
                // pierna de la espada sale muy adelante con la rodilla doblada en ángulo recto, la de atrás se queda estirada, la cadera baja,
                // y la mano libre, que estaba alzada atrás, cae de golpe a lo largo de la pierna de atrás
                case LUNGE_STAB -> {
                    arm(main, 2, -86, 14 * m, 0, Ease.OUTCUBIC);
                    arm(main, 4, -100, 38 * m, 0, Ease.OUTQUAD);
                    arm(main, 6, -98, 36 * m, 0, Ease.OUTBACK);
                    arm(other, 2, -5, -10 * m, -105 * m, Ease.OUTCUBIC);
                    arm(other, 4, 38, -5 * m, -30 * m, Ease.OUTQUAD);
                    arm(other, 6, 34, -5 * m, -35 * m, Ease.OUTBACK);
                    torso(a, 2, 22 * m, -4, Ease.OUTCUBIC);
                    torso(a, 4, 40 * m, -8, Ease.OUTQUAD);
                    torso(a, 6, 38 * m, -8, Ease.OUTBACK);
                    key(a.body.y, 0, Taijutsu.HIP, Ease.OUTQUAD);
                    key(a.body.y, 2, Taijutsu.HIP + 0.02, Ease.OUTCUBIC);
                    key(a.body.y, 4, Taijutsu.HIP - 0.13, Ease.OUTQUAD);
                    key(a.body.y, 6, Taijutsu.HIP - 0.12, Ease.OUTBACK);
                    key(a.body.y, end, Taijutsu.HIP, Ease.INOUTSINE);
                    legsStance(mainLeg, otherLeg, 0, Ease.OUTQUAD);
                    leg(mainLeg, 2, -25, 65, Ease.OUTCUBIC);
                    leg(otherLeg, 2, 10, 25, Ease.OUTCUBIC);
                    leg(mainLeg, 4, -63, 90, Ease.OUTQUAD);
                    leg(otherLeg, 4, 37, 0, Ease.OUTQUAD);
                    leg(mainLeg, 6, -60, 86, Ease.INOUTSINE);
                    leg(otherLeg, 6, 35, 2, Ease.INOUTSINE);
                    legsStance(mainLeg, otherLeg, end, Ease.INOUTSINE);
                }
                // Dos tajos en cruz (impactos en los ticks 3 y 7) y VUELTA COMPLETA: el primero de derecha a izquierda; en el segundo, de
                // izquierda a derecha, el brazo latiguea por delante y arrastra al cuerpo a dar una vuelta entera hacia la derecha con la
                // espada abierta (la hoja va por delante del giro), agachado, y se asienta en la guardia con un pequeño rebote
                case X_SLASH -> {
                    arm(main, 1, -84, 108 * m, 30 * m, Ease.INQUAD);
                    arm(main, 3, -98, 0, 0, Ease.OUTQUAD);
                    arm(main, 5, -104, -106 * m, -15 * m, Ease.INQUAD);
                    arm(main, 7, -98, 30 * m, 10 * m, Ease.OUTQUAD);
                    arm(main, 9, -96, 95 * m, 22 * m, Ease.LINEAR);
                    arm(main, 11, -90, 80 * m, 15 * m, Ease.OUTBACK);
                    arm(other, 1, -62, 30 * m, -8 * m, Ease.INQUAD);
                    arm(other, 3, 40, -8 * m, -100 * m, Ease.OUTQUAD);
                    arm(other, 5, -40, 50 * m, -10 * m, Ease.INQUAD);
                    arm(other, 7, 42, -8 * m, -102 * m, Ease.OUTQUAD);
                    arm(other, 9, -30, 40 * m, -20 * m, Ease.LINEAR);
                    arm(other, 11, 30, 0, -95 * m, Ease.OUTBACK);
                    key(a.body.yaw, 1, -46 * m, Ease.INQUAD);
                    key(a.body.yaw, 3, 6 * m, Ease.OUTQUAD);
                    key(a.body.yaw, 5, 50 * m, Ease.INQUAD);
                    key(a.body.yaw, 7, 30 * m, Ease.OUTQUAD);
                    wrapTurn(a.body.yaw, 11, -360 * m, Ease.OUTQUAD);
                    key(a.body.yaw, 12, -6 * m, Ease.OUTBACK);
                    key(a.body.pitch, 1, 0, Ease.INQUAD);
                    key(a.body.pitch, 3, -12, Ease.OUTQUAD);
                    key(a.body.pitch, 5, -8, Ease.INQUAD);
                    key(a.body.pitch, 7, -14, Ease.OUTQUAD);
                    key(a.body.pitch, 9, -10, Ease.LINEAR);
                    key(a.body.pitch, 11, -8, Ease.OUTBACK);
                    key(a.body.y, 0, Taijutsu.HIP, Ease.OUTQUAD);
                    key(a.body.y, 3, Taijutsu.HIP - 0.1, Ease.OUTQUAD);
                    key(a.body.y, 5, Taijutsu.HIP - 0.06, Ease.INQUAD);
                    key(a.body.y, 7, Taijutsu.HIP - 0.14, Ease.OUTQUAD);
                    key(a.body.y, 9, Taijutsu.HIP - 0.17, Ease.LINEAR);
                    key(a.body.y, 11, Taijutsu.HIP - 0.1, Ease.OUTBACK);
                    key(a.body.y, end, Taijutsu.HIP, Ease.INOUTSINE);
                }
                // Ráfaga de esgrima: seis estocadas, una cada dos ticks, cada una hacia su dirección (ángulos del mundo, la
                // izquierda es positiva: el brazo apunta a -ángulo, cuanto más negativo, más a la izquierda, y el torso
                // acompaña girando medio ángulo). Entre estocada y estocada el brazo se recoge
                // Cada estocada, como una estocada de verdad: el brazo se recoge un instante (toma impulso) y sale ESTIRADO DEL TODO,
                // con el hombro por delante, hacia el punto de su estela (su dirección y su altura, el mismo punto que su anillo).
                // El torso gira hacia cada punto y el brazo pone el resto: así la suma apunta justo a la estela
                case FLURRY -> {
                    key(a.body.y, 0, Taijutsu.HIP, Ease.LINEAR);
                    key(a.body.y, 1, Taijutsu.HIP - 0.1, Ease.OUTQUAD);
                    key(main.z, 0, 0, Ease.LINEAR);
                    key(main.scaleY, 0, 1.0, Ease.LINEAR);
                    for (int i = 0; i < strike.impactCount(); i++) {
                        int tick = strike.impactTick(i);
                        double angle = strike.impactAngle(i) * fan;
                        double[] aim = flurryAim(angle, StrikeShape.flurryOffset(i) * fan, m);
                        double bodyYaw = angle * FLURRY_BODY_FOLLOW;
                        double windYaw = angle * FLURRY_BODY_FOLLOW * 0.65;
                        // Recogido (con el cuerpo menos inclinado: ángulo visto = pieza - inclinación del cuerpo)
                        key(a.body.yaw, tick - 1, windYaw, Ease.OUTQUAD);
                        key(a.body.pitch, tick - 1, -8, Ease.OUTQUAD);
                        key(main.pitch, tick - 1, -62 - 8 - aim[1] * 0.5, Ease.OUTQUAD);
                        key(main.yaw, tick - 1, -(aim[0] - windYaw), Ease.OUTQUAD);
                        key(main.z, tick - 1, 1.5, Ease.OUTQUAD);
                        key(main.scaleY, tick - 1, 0.92, Ease.OUTQUAD);
                        // Estocada: brazo horizontal (más la elevación del punto), hombro adelante y el brazo estirado
                        key(a.body.yaw, tick, bodyYaw, Ease.OUTCUBIC);
                        key(a.body.pitch, tick, -12, Ease.OUTCUBIC);
                        key(main.pitch, tick, -90 - 12 - aim[1], Ease.OUTCUBIC);
                        key(main.yaw, tick, -(aim[0] - bodyYaw), Ease.OUTCUBIC);
                        key(main.z, tick, -3.5, Ease.OUTCUBIC);
                        key(main.scaleY, tick, 1.22, Ease.OUTCUBIC);
                    }
                    key(main.z, end, 0, Ease.INOUTSINE);
                    key(main.scaleY, end, 1.0, Ease.INOUTSINE);
                    // El otro brazo, atrás y levantado para equilibrar (como en esgrima), con un pequeño vaivén a cada estocada
                    key(other.pitch, 1, 40, Ease.OUTQUAD);
                    key(other.roll, 1, -102 * m, Ease.OUTQUAD);
                    key(other.roll, 7, -92 * m, Ease.INOUTSINE);
                    key(other.roll, 12, -106 * m, Ease.OUTBACK);
                    // Postura de esgrima mientras dura la ráfaga: el pie de la espada DELANTE (rodilla doblada) y el otro atrás, casi
                    // estirado, con la cadera baja
                    key(a.body.y, end, Taijutsu.HIP, Ease.INOUTSINE);
                    int last = strike.impactTick(strike.impactCount() - 1);
                    legsStance(mainLeg, otherLeg, 0, Ease.OUTQUAD);
                    leg(mainLeg, 1, -30, 70, Ease.LINEAR);
                    leg(mainLeg, last, -30, 70, Ease.OUTQUAD);
                    leg(otherLeg, 1, 24, 15, Ease.LINEAR);
                    leg(otherLeg, last, 24, 15, Ease.OUTQUAD);
                    legsStance(mainLeg, otherLeg, end, Ease.INOUTSINE);
                }
                // Tajo al cielo (mirando arriba): se agacha con la espada abajo y delante, y la sube de golpe en vertical hasta
                // apuntar al cielo, echándose atrás y estirándose; la otra mano acompaña hacia arriba. (Los brazos se agrandan
                // después un 30 % alrededor de la guardia, Expressive: -150 acaba en unos -180, recto hacia arriba)
                case SKY_SLASH -> {
                    key(main.pitch, 2, -30, Ease.OUTQUAD);
                    key(main.pitch, 5, -152, Ease.OUTCUBIC);
                    key(main.pitch, 8, -148, Ease.LINEAR);
                    key(main.yaw, 2, -12 * m, Ease.OUTQUAD);
                    key(main.yaw, 5, -6 * m, Ease.OUTCUBIC);
                    key(main.yaw, 8, -6 * m, Ease.LINEAR);
                    key(other.pitch, 2, -25, Ease.OUTQUAD);
                    key(other.pitch, 5, -130, Ease.OUTCUBIC);
                    key(other.pitch, 8, -120, Ease.LINEAR);
                    key(other.roll, 2, -15 * m, Ease.OUTQUAD);
                    key(other.roll, 5, -22 * m, Ease.OUTCUBIC);
                    key(other.roll, 8, -22 * m, Ease.LINEAR);
                    key(a.body.pitch, 2, -16, Ease.OUTQUAD);
                    key(a.body.pitch, 5, 14, Ease.OUTCUBIC);
                    key(a.body.pitch, 8, 12, Ease.LINEAR);
                    key(a.body.yaw, 2, -12 * m, Ease.OUTQUAD);
                    key(a.body.yaw, 5, 8 * m, Ease.OUTCUBIC);
                    key(a.body.yaw, 8, 8 * m, Ease.LINEAR);
                    key(a.body.y, 0, 0, Ease.LINEAR);
                    key(a.body.y, 2, -0.15, Ease.OUTQUAD);
                    key(a.body.y, 5, 0.1, Ease.OUTCUBIC);
                    key(a.body.y, 8, 0.08, Ease.LINEAR);
                    key(a.body.y, end, 0, Ease.INOUTSINE);
                    // Agachado, las piernas se abren (y doblan las rodillas) para que los pies no se hundan en el suelo
                    leg(mainLeg, 0, 0, Taijutsu.BACK_KNEE, Ease.LINEAR);
                    leg(mainLeg, 2, 25, 35, Ease.OUTQUAD);
                    leg(mainLeg, 5, 0, 5, Ease.OUTCUBIC);
                    leg(mainLeg, end, 0, Taijutsu.BACK_KNEE, Ease.LINEAR);
                    leg(otherLeg, 0, 0, Taijutsu.KNEE, Ease.LINEAR);
                    leg(otherLeg, 2, -25, 80, Ease.OUTQUAD);
                    leg(otherLeg, 5, 0, 10, Ease.OUTCUBIC);
                    leg(otherLeg, end, 0, Taijutsu.KNEE, Ease.LINEAR);
                }
                // Barrido al cielo en el aire (AirRisingController): anticipación (1-2) recogido, con la espada abajo y cruzada por
                // delante del cuerpo y el torso enroscado hacia ese lado; impacto (5) la espada sube de golpe por delante hasta arriba con
                // el torso arqueándose atrás, el brazo libre lanzado al costado (contrapeso) y las dos piernas abiertas en estrella con las
                // rodillas algo dobladas; seguimiento (8) la espada pasa sobre la cabeza; rebote (11) y vuelta a la guardia.
                // (Ángulo que se ve = el de la pieza menos la inclinación del cuerpo; sin Expressive: grados finales a mano)
                case AIR_RISING -> {
                    // El brazo de la espada: abajo y cruzado al otro lado, y barre hacia arriba por delante
                    arm(main, 2, -8, -38 * m, 12 * m, Ease.INQUAD);
                    arm(main, 5, -128, 6 * m, -4 * m, Ease.OUTQUAD);
                    arm(main, 8, -140, 14 * m, -8 * m, Ease.OUTQUAD);
                    arm(main, 11, -132, 10 * m, -4 * m, Ease.OUTBACK);
                    // El brazo libre: se recoge un poco al prepararse y sale disparado al costado, casi horizontal
                    arm(other, 2, -22, 10 * m, -30 * m, Ease.INQUAD);
                    arm(other, 5, 8, 0, -92 * m, Ease.OUTQUAD);
                    arm(other, 8, 12, -4 * m, -100 * m, Ease.OUTQUAD);
                    arm(other, 11, 10, -2 * m, -90 * m, Ease.OUTBACK);
                    key(other.bend, 2, 30 * Taijutsu.ARM_BEND, Ease.INQUAD);
                    key(other.bend, 5, 6 * Taijutsu.ARM_BEND, Ease.OUTQUAD);
                    key(other.bend, 11, 10 * Taijutsu.ARM_BEND, Ease.OUTBACK);
                    // El torso: encogido y enroscado hacia la espada, y se arquea atrás siguiendo el corte
                    torso(a, 2, 24 * m, -16, Ease.INQUAD);
                    torso(a, 5, -6 * m, 10, Ease.OUTQUAD);
                    torso(a, 8, -10 * m, 13, Ease.OUTQUAD);
                    torso(a, 11, -6 * m, 8, Ease.OUTBACK);
                    // Las piernas: recogidas al prepararse y, en el impacto, abiertas a los dos costados (roll) con las rodillas algo
                    // dobladas, como una estrella; vuelven juntas a la guardia
                    for (var leg : new StateCollection[] { mainLeg, otherLeg }) {
                        double out = leg == a.rightLeg ? 1.0 : -1.0;
                        leg(leg, 0, 0, leg == mainLeg ? Taijutsu.BACK_KNEE : Taijutsu.KNEE, Ease.LINEAR);
                        key(leg.roll, 0, 0, Ease.LINEAR);
                        leg(leg, 2, -24, 62, Ease.INQUAD);
                        key(leg.roll, 2, 6 * out, Ease.INQUAD);
                        leg(leg, 5, -6, 28, Ease.OUTQUAD);
                        key(leg.roll, 5, 30 * out, Ease.OUTQUAD);
                        leg(leg, 8, -4, 32, Ease.OUTQUAD);
                        key(leg.roll, 8, 34 * out, Ease.OUTQUAD);
                        leg(leg, 11, -8, 36, Ease.OUTBACK);
                        key(leg.roll, 11, 26 * out, Ease.OUTBACK);
                        leg(leg, end, 0, leg == mainLeg ? Taijutsu.BACK_KNEE : Taijutsu.KNEE, Ease.INOUTSINE);
                        key(leg.roll, end, 0, Ease.INOUTSINE);
                    }
                }
                // Tajo al suelo (mirando abajo): sube la espada con las dos manos por encima de la cabeza echándose atrás y la
                // baja con todo el cuerpo hasta el suelo, delante: se agacha en zancada (pierna de la espada atrás, la otra delante)
                // y se dobla sobre el golpe. Ángulo que se ve = el de la pieza menos la inclinación del cuerpo: con el cuerpo a -35,
                // los brazos a -75 apuntan abajo y adelante, al suelo
                case GROUND_SLASH -> {
                    key(main.pitch, 2, -148, Ease.OUTQUAD);
                    key(main.pitch, 5, -75, Ease.INCUBIC);
                    key(main.pitch, 8, -75, Ease.LINEAR);
                    key(main.yaw, 2, -5 * m, Ease.OUTQUAD);
                    key(main.yaw, 5, -10 * m, Ease.INCUBIC);
                    key(main.yaw, 8, -10 * m, Ease.LINEAR);
                    key(other.pitch, 2, -140, Ease.OUTQUAD);
                    key(other.pitch, 5, -80, Ease.INCUBIC);
                    key(other.pitch, 8, -80, Ease.LINEAR);
                    key(other.yaw, 2, 10 * m, Ease.OUTQUAD);
                    key(other.yaw, 5, 15 * m, Ease.INCUBIC);
                    key(other.yaw, 8, 15 * m, Ease.LINEAR);
                    // (las dos manos en la empuñadura: el brazo libre se cierra)
                    key(other.roll, 2, -6 * m, Ease.OUTQUAD);
                    key(other.roll, 8, -6 * m, Ease.LINEAR);
                    key(a.body.pitch, 2, 12, Ease.OUTQUAD);
                    key(a.body.pitch, 5, -35, Ease.INCUBIC);
                    key(a.body.pitch, 8, -35, Ease.LINEAR);
                    key(a.body.y, 0, 0, Ease.LINEAR);
                    key(a.body.y, 2, 0.03, Ease.OUTQUAD);
                    key(a.body.y, 5, -0.25, Ease.INCUBIC);
                    key(a.body.y, 8, -0.25, Ease.LINEAR);
                    key(a.body.y, end, 0, Ease.INOUTSINE);
                    leg(mainLeg, 0, 0, Taijutsu.BACK_KNEE, Ease.LINEAR);
                    leg(mainLeg, 5, 30, 8, Ease.INCUBIC);
                    leg(mainLeg, 8, 30, 8, Ease.LINEAR);
                    leg(mainLeg, end, 0, Taijutsu.BACK_KNEE, Ease.INOUTSINE);
                    leg(otherLeg, 0, 0, Taijutsu.KNEE, Ease.LINEAR);
                    leg(otherLeg, 5, -45, 65, Ease.INCUBIC);
                    leg(otherLeg, 8, -45, 65, Ease.LINEAR);
                    leg(otherLeg, end, 0, Taijutsu.KNEE, Ease.INOUTSINE);
                }
                // TAJO EN EL AIRE (rehecho para que se lea mejor): una MEDIA LUNA vertical. Al saltar, el cuerpo se arquea atrás con la espada
                // levantada por detrás de la cabeza (las rodillas recogidas, el brazo libre delante para el equilibrio) y, de golpe, se
                // enrosca hacia delante como una voltereta a medias: la espada pasa por encima de la cabeza y cae delante, con el torso
                // doblado y las piernas muy recogidas; el brazo libre sale disparado atrás. Para un diestro; los zurdos, en espejo
                case AIR_SLASH -> {
                    arm(main, 1, -176, 22 * m, 8 * m, Ease.INQUAD);
                    arm(main, 4, -48, -12 * m, -4 * m, Ease.OUTQUAD);
                    arm(main, 6, -26, -22 * m, -8 * m, Ease.LINEAR);
                    arm(main, 7, -40, -16 * m, -4 * m, Ease.OUTBACK);
                    arm(other, 1, -70, 26 * m, -6 * m, Ease.INQUAD);
                    arm(other, 4, 36, -10 * m, -70 * m, Ease.OUTQUAD);
                    arm(other, 6, 30, -8 * m, -62 * m, Ease.LINEAR);
                    key(a.body.yaw, 1, -14 * m, Ease.INQUAD);
                    key(a.body.yaw, 4, 12 * m, Ease.OUTQUAD);
                    key(a.body.yaw, 6, 10 * m, Ease.LINEAR);
                    key(a.body.pitch, 1, 18, Ease.INQUAD);
                    key(a.body.pitch, 4, -34, Ease.OUTQUAD);
                    key(a.body.pitch, 6, -30, Ease.LINEAR);
                    key(a.body.pitch, 7, -22, Ease.OUTBACK);
                    // En el aire, las piernas recogidas (más al enroscarse: como una voltereta a medias)
                    leg(mainLeg, 0, 0, Taijutsu.BACK_KNEE, Ease.LINEAR);
                    leg(mainLeg, 1, 10, 60, Ease.INQUAD);
                    leg(mainLeg, 4, -48, 100, Ease.OUTQUAD);
                    leg(mainLeg, 6, -44, 96, Ease.LINEAR);
                    leg(mainLeg, end, 0, Taijutsu.BACK_KNEE, Ease.INOUTSINE);
                    leg(otherLeg, 0, 0, Taijutsu.KNEE, Ease.LINEAR);
                    leg(otherLeg, 1, -20, 70, Ease.INQUAD);
                    leg(otherLeg, 4, -60, 110, Ease.OUTQUAD);
                    leg(otherLeg, 6, -56, 104, Ease.LINEAR);
                    leg(otherLeg, end, 0, Taijutsu.KNEE, Ease.INOUTSINE);
                }
                // Barrido con dash: durante el dash va agachado y lanzado hacia delante, con la espada recogida al otro lado del
                // cuerpo (cruzada a la izquierda, el torso girado hacia allí cogiendo impulso). Al llegar barre en horizontal de
                // izquierda a derecha con el brazo estirado y todo el torso girando, y se queda un instante abierto a la derecha.
                // Para un diestro; los zurdos, en espejo (yaw positivo del brazo = hacia fuera)
                case DASH_SLASH -> {
                    key(main.pitch, 2, -70, Ease.OUTQUAD);
                    key(main.pitch, 5, -95, Ease.LINEAR);
                    key(main.pitch, 7, -100, Ease.OUTCUBIC);
                    key(main.pitch, 9, -100, Ease.LINEAR);
                    key(main.yaw, 2, -105 * m, Ease.OUTQUAD);
                    key(main.yaw, 3, -100 * m, Ease.LINEAR);
                    key(main.yaw, 5, 0, Ease.INQUAD);
                    key(main.yaw, 7, 115 * m, Ease.OUTCUBIC);
                    key(main.yaw, 9, 115 * m, Ease.LINEAR);
                    key(main.roll, 0, 0, Ease.LINEAR);
                    key(main.roll, 2, -15 * m, Ease.OUTQUAD);
                    key(main.roll, 7, 20 * m, Ease.OUTCUBIC);
                    key(main.roll, end, 0, Ease.INOUTSINE);
                    // El otro brazo, atrás para el equilibrio durante el dash y abriéndose con el barrido
                    key(other.pitch, 2, 35, Ease.OUTQUAD);
                    key(other.pitch, 7, -20, Ease.OUTCUBIC);
                    key(other.pitch, 9, -20, Ease.LINEAR);
                    key(other.roll, 2, -20 * m, Ease.OUTQUAD);
                    key(other.roll, 7, -35 * m, Ease.OUTCUBIC);
                    key(a.body.yaw, 2, 45 * m, Ease.OUTQUAD);
                    key(a.body.yaw, 3, 42 * m, Ease.LINEAR);
                    key(a.body.yaw, 5, -5 * m, Ease.INQUAD);
                    key(a.body.yaw, 7, -55 * m, Ease.OUTCUBIC);
                    key(a.body.yaw, 9, -55 * m, Ease.LINEAR);
                    key(a.body.pitch, 2, -18, Ease.OUTQUAD);
                    key(a.body.pitch, 5, -14, Ease.LINEAR);
                    key(a.body.pitch, 7, -8, Ease.OUTCUBIC);
                    key(a.body.pitch, 9, -8, Ease.LINEAR);
                    key(a.body.y, 0, 0, Ease.LINEAR);
                    key(a.body.y, 2, -0.14, Ease.OUTQUAD);
                    key(a.body.y, 7, -0.1, Ease.LINEAR);
                    key(a.body.y, end, 0, Ease.INOUTSINE);
                }
                // ---- DESDE LA GUARDIA CON ESPADA
                // Estocada rápida desde la guardia: la espada sale recta del pecho sin abrirse, el torso se pone de perfil y la mano libre
                // salta atrás y arriba
                case GUARD_THRUST -> {
                    arm(main, 1, -58, -14 * m, 0, Ease.OUTCUBIC);
                    arm(main, 2, -100, 30 * m, 0, Ease.OUTQUAD);
                    arm(main, 4, -97, 26 * m, 0, Ease.OUTBACK);
                    arm(other, 1, -45, 30 * m, -20 * m, Ease.OUTCUBIC);
                    arm(other, 2, 45, -8 * m, -105 * m, Ease.OUTQUAD);
                    arm(other, 4, 38, -4 * m, -98 * m, Ease.OUTBACK);
                    torso(a, 1, -12 * m, -3, Ease.OUTCUBIC);
                    torso(a, 2, 32 * m, -12, Ease.OUTQUAD);
                    torso(a, 4, 28 * m, -10, Ease.OUTBACK);
                }
                // Contraataque (parada y respuesta): la muñeca hace un círculo que aparta la hoja del rival, el cuerpo se recoge agachado
                // y sale en una media estocada a fondo (la pierna de delante doblada, la de atrás estirada), con la mano libre cayendo atrás
                case RIPOSTE -> {
                    arm(main, 1, -48, 26 * m, 18 * m, Ease.OUTCUBIC);
                    arm(main, 3, -100, 36 * m, 0, Ease.OUTQUAD);
                    arm(main, 5, -98, 32 * m, 0, Ease.OUTBACK);
                    arm(other, 1, -15, 0, -95 * m, Ease.OUTCUBIC);
                    arm(other, 3, 40, -5 * m, -28 * m, Ease.OUTQUAD);
                    arm(other, 5, 34, -5 * m, -35 * m, Ease.OUTBACK);
                    torso(a, 1, -24 * m, 4, Ease.OUTCUBIC);
                    torso(a, 3, 40 * m, -12, Ease.OUTQUAD);
                    torso(a, 5, 36 * m, -10, Ease.OUTBACK);
                    key(a.body.y, 0, Taijutsu.HIP, Ease.OUTQUAD);
                    key(a.body.y, 1, Taijutsu.HIP - 0.06, Ease.OUTCUBIC);
                    key(a.body.y, 3, Taijutsu.HIP - 0.09, Ease.OUTQUAD);
                    key(a.body.y, 5, Taijutsu.HIP - 0.08, Ease.OUTBACK);
                    key(a.body.y, end, Taijutsu.HIP, Ease.INOUTSINE);
                    legsStance(mainLeg, otherLeg, 0, Ease.OUTQUAD);
                    leg(otherLeg, 1, -26, 70, Ease.OUTCUBIC);
                    leg(mainLeg, 1, 18, 35, Ease.OUTCUBIC);
                    leg(otherLeg, 3, -62, 85, Ease.OUTQUAD);
                    leg(mainLeg, 3, 28, 0, Ease.OUTQUAD);
                    leg(otherLeg, 5, -58, 82, Ease.INOUTSINE);
                    leg(mainLeg, 5, 26, 4, Ease.INOUTSINE);
                    legsStance(mainLeg, otherLeg, end, Ease.INOUTSINE);
                }
                // Rompeguardias: las dos manos en la empuñadura, la espada abajo al centro y un tajo seco hacia arriba que levanta la
                // guardia del rival; el cuerpo se agacha y se levanta con el golpe
                case GUARD_BREAKER -> {
                    arm(main, 2, -22, -30 * m, 0, Ease.INQUAD);
                    arm(main, 4, -150, 5 * m, 15 * m, Ease.OUTQUAD);
                    arm(main, 6, -160, 10 * m, 10 * m, Ease.OUTBACK);
                    arm(other, 2, -55, 40 * m, -5 * m, Ease.INQUAD);
                    arm(other, 4, -140, 20 * m, -5 * m, Ease.OUTQUAD);
                    arm(other, 6, -145, 20 * m, -5 * m, Ease.OUTBACK);
                    torso(a, 2, 20 * m, -18, Ease.INQUAD);
                    torso(a, 4, -15 * m, 8, Ease.OUTQUAD);
                    torso(a, 6, -15 * m, 8, Ease.OUTBACK);
                    key(a.body.y, 0, Taijutsu.HIP, Ease.OUTQUAD);
                    key(a.body.y, 2, Taijutsu.HIP - 0.14, Ease.INQUAD);
                    key(a.body.y, 4, Taijutsu.HIP + 0.04, Ease.OUTQUAD);
                    key(a.body.y, 6, Taijutsu.HIP + 0.03, Ease.OUTBACK);
                    key(a.body.y, end, Taijutsu.HIP, Ease.INOUTSINE);
                }
                // Golpe de pomo: el codo doblado y las dos manos empujan la empuñadura hacia delante con el hombro
                case POMMEL_STRIKE -> {
                    arm(main, 1, -60, 12 * m, 0, Ease.OUTCUBIC);
                    arm(main, 3, -88, -12 * m, 0, Ease.OUTQUAD);
                    arm(main, 5, -85, -12 * m, 0, Ease.OUTBACK);
                    arm(other, 1, -70, 20 * m, -4 * m, Ease.OUTCUBIC);
                    arm(other, 3, -88, 35 * m, -4 * m, Ease.OUTQUAD);
                    arm(other, 5, -85, 35 * m, -4 * m, Ease.OUTBACK);
                    torso(a, 1, -20 * m, 5, Ease.OUTCUBIC);
                    torso(a, 3, 18 * m, -14, Ease.OUTQUAD);
                    torso(a, 5, 18 * m, -14, Ease.OUTBACK);
                }
                // Corte bajo GIRATORIO: se agacha mucho (rodilla de delante muy doblada, la de atrás estirada) con la espada abierta a ras de
                // las piernas y da una vuelta completa hacia la derecha: la hoja, por delante del giro, pasa por detrás, por la izquierda y
                // barre por delante de izquierda a derecha justo en el impacto (tick 4, como su estela), y el giro acaba de cerrarse después
                case LOW_CUT -> {
                    key(a.body.yaw, 1, 32 * m, Ease.LINEAR);
                    key(a.body.yaw, 4, -270 * m, Ease.OUTQUAD);
                    key(a.body.yaw, 6, -345 * m, Ease.INOUTSINE);
                    wrapTurn(a.body.yaw, 7, -360 * m, Ease.OUTQUAD);
                    arm(main, 1, -30, 85 * m, 25 * m, Ease.LINEAR);
                    arm(main, 4, -50, 90 * m, 10 * m, Ease.OUTQUAD);
                    arm(main, 6, -60, 80 * m, 0, Ease.INOUTSINE);
                    arm(other, 1, -60, 40 * m, -10 * m, Ease.LINEAR);
                    arm(other, 4, 35, -15 * m, -105 * m, Ease.OUTQUAD);
                    arm(other, 6, 30, -10 * m, -98 * m, Ease.OUTBACK);
                    key(a.body.pitch, 1, -10, Ease.LINEAR);
                    key(a.body.pitch, 4, -14, Ease.OUTQUAD);
                    key(a.body.pitch, 6, -12, Ease.OUTBACK);
                    key(a.body.y, 0, Taijutsu.HIP, Ease.OUTQUAD);
                    key(a.body.y, 1, Taijutsu.HIP - 0.12, Ease.LINEAR);
                    key(a.body.y, 4, Taijutsu.HIP - 0.17, Ease.OUTQUAD);
                    key(a.body.y, 6, Taijutsu.HIP - 0.15, Ease.OUTBACK);
                    key(a.body.y, end, Taijutsu.HIP, Ease.INOUTSINE);
                    legsStance(mainLeg, otherLeg, 0, Ease.OUTQUAD);
                    leg(otherLeg, 1, -60, 90, Ease.LINEAR);
                    leg(mainLeg, 1, 30, 10, Ease.LINEAR);
                    leg(otherLeg, 4, -74, 100, Ease.OUTQUAD);
                    leg(mainLeg, 4, 36, 5, Ease.OUTQUAD);
                    leg(otherLeg, 6, -70, 95, Ease.INOUTSINE);
                    leg(mainLeg, 6, 34, 8, Ease.INOUTSINE);
                    legsStance(mainLeg, otherLeg, end, Ease.INOUTSINE);
                }
                // ---- ESCUDO (en la otra mano): el brazo del escudo hace el golpe; la espada se queda atrás, lista
                // Golpe de escudo: el escudo sale de frente con el hombro y todo el cuerpo detrás
                case SHIELD_BASH_HIT -> {
                    key(other.pitch, 1, -50, Ease.OUTQUAD);
                    key(other.pitch, 2, -55, Ease.LINEAR);
                    key(other.pitch, 4, -95, Ease.OUTCUBIC);
                    key(other.pitch, 6, -95, Ease.LINEAR);
                    key(other.yaw, 1, 25 * m, Ease.OUTQUAD);
                    key(other.yaw, 4, 5 * m, Ease.OUTCUBIC);
                    key(other.yaw, 6, 5 * m, Ease.LINEAR);
                    key(main.pitch, 1, -20, Ease.OUTQUAD);
                    key(main.pitch, 4, 15, Ease.OUTCUBIC);
                    key(main.pitch, 6, 15, Ease.LINEAR);
                    key(main.yaw, 4, -30 * m, Ease.OUTCUBIC);
                    key(main.yaw, 6, -30 * m, Ease.LINEAR);
                    key(a.body.yaw, 1, 25 * m, Ease.OUTQUAD);
                    key(a.body.yaw, 4, -30 * m, Ease.OUTCUBIC);
                    key(a.body.yaw, 6, -30 * m, Ease.LINEAR);
                    key(a.body.pitch, 1, 5, Ease.OUTQUAD);
                    key(a.body.pitch, 4, -15, Ease.OUTCUBIC);
                    key(a.body.pitch, 6, -15, Ease.LINEAR);
                    key(a.body.y, 0, 0, Ease.LINEAR);
                    key(a.body.y, 4, -0.05, Ease.OUTCUBIC);
                    key(a.body.y, end, 0, Ease.INOUTSINE);
                }
                // Escudo hacia arriba: agachado, sube el escudo con el canto por delante y levanta al rival
                case SHIELD_UPPER -> {
                    key(other.pitch, 1, -20, Ease.OUTQUAD);
                    key(other.pitch, 2, -25, Ease.LINEAR);
                    key(other.pitch, 4, -150, Ease.OUTCUBIC);
                    key(other.pitch, 6, -150, Ease.LINEAR);
                    key(other.yaw, 1, 30 * m, Ease.OUTQUAD);
                    key(other.yaw, 4, 10 * m, Ease.OUTCUBIC);
                    key(other.yaw, 6, 10 * m, Ease.LINEAR);
                    key(main.pitch, 4, 20, Ease.OUTCUBIC);
                    key(main.pitch, 6, 20, Ease.LINEAR);
                    key(a.body.yaw, 1, 15 * m, Ease.OUTQUAD);
                    key(a.body.yaw, 4, -20 * m, Ease.OUTCUBIC);
                    key(a.body.yaw, 6, -20 * m, Ease.LINEAR);
                    key(a.body.pitch, 1, -18, Ease.OUTQUAD);
                    key(a.body.pitch, 4, 10, Ease.OUTCUBIC);
                    key(a.body.pitch, 6, 10, Ease.LINEAR);
                    key(a.body.y, 0, 0, Ease.LINEAR);
                    key(a.body.y, 1, -0.12, Ease.OUTQUAD);
                    key(a.body.y, 4, 0.05, Ease.OUTCUBIC);
                    key(a.body.y, 6, 0.05, Ease.LINEAR);
                    key(a.body.y, end, 0, Ease.INOUTSINE);
                }
                // ---- HACHA: todo más PESADO que con espada. Una preparación larga (se carga el peso), un golpe muy rápido que sigue de largo
                // con el cuerpo, y una vuelta a la guardia más lenta. Como la espada, el hacha pelea a UNA mano (a dos solo al talar o picar: ToolSwing)
                // Hachazo de derecha a izquierda: se abre mucho atrás por el lado de la mano, retorciendo el torso, y barre de lado a lado
                case AXE_SWING_R, AXE_SWING_L -> {
                    double s = strike == Strike.AXE_SWING_R ? 1.0 : -1.0;
                    key(main.pitch, 3, -85, Ease.OUTQUAD);
                    key(main.pitch, 6, -98, Ease.INQUAD);
                    key(main.pitch, 8, -95, Ease.OUTCUBIC);
                    key(main.pitch, 10, -92, Ease.LINEAR);
                    key(main.yaw, 3, 120 * s * m, Ease.OUTQUAD);
                    key(main.yaw, 6, 0, Ease.INQUAD);
                    key(main.yaw, 8, -115 * s * m, Ease.OUTCUBIC);
                    key(main.yaw, 10, -115 * s * m, Ease.LINEAR);
                    key(main.roll, 0, 0, Ease.LINEAR);
                    key(main.roll, 3, 30 * s * m, Ease.OUTQUAD);
                    key(main.roll, 8, -10 * s * m, Ease.OUTCUBIC);
                    key(main.roll, end, 0, Ease.INOUTSINE);
                    // El otro brazo acompaña el mango (las dos manos cerca)
                    // (a una mano: el otro brazo equilibra el golpe)
                    key(other.roll, 0, 0, Ease.LINEAR);
                    // De derecha a izquierda, la mano libre señala delante y sale atrás; en el revés se recoge al pecho y se abre
                    arm(other, 3, s > 0 ? -58 : -42, (s > 0 ? 22 : 48) * m, -8 * m, Ease.INQUAD);
                    key(other.bend, 3, (s > 0 ? 22 : 70) * Taijutsu.ARM_BEND, Ease.INQUAD);
                    arm(other, 6, 18, 0, -42 * m, Ease.OUTCUBIC);
                    key(other.bend, 6, 34 * Taijutsu.ARM_BEND, Ease.OUTCUBIC);
                    arm(other, 8, 36, 0, -62 * m, Ease.LINEAR);
                    key(other.bend, 8, 30 * Taijutsu.ARM_BEND, Ease.LINEAR);
                    arm(other, 10, 34, 0, -58 * m, Ease.INOUTSINE);
                    key(other.bend, 10, 32 * Taijutsu.ARM_BEND, Ease.INOUTSINE);
                    key(other.roll, end, 0, Ease.INOUTSINE);
                    key(a.body.yaw, 3, -55 * s * m, Ease.OUTQUAD);
                    key(a.body.yaw, 6, 5 * s * m, Ease.INQUAD);
                    key(a.body.yaw, 8, 60 * s * m, Ease.OUTCUBIC);
                    key(a.body.yaw, 10, 60 * s * m, Ease.LINEAR);
                    key(a.body.pitch, 3, 4, Ease.OUTQUAD);
                    key(a.body.pitch, 7, -12, Ease.OUTCUBIC);
                    key(a.body.pitch, 10, -10, Ease.LINEAR);
                    key(a.body.y, 0, 0, Ease.LINEAR);
                    key(a.body.y, 6, -0.1, Ease.INQUAD);
                    key(a.body.y, 10, -0.08, Ease.LINEAR);
                    key(a.body.y, end, 0, Ease.INOUTSINE);
                }
                // Hachazo vertical: el brazo sube el hacha muy por detrás de la cabeza, el cuerpo se arquea y se queda un instante
                // arriba (el peso), y cae de golpe doblándose hasta abajo
                case AXE_CHOP -> {
                    key(main.pitch, 5, -178, Ease.OUTQUAD);
                    key(main.pitch, 6, -180, Ease.LINEAR);
                    key(main.pitch, 9, -40, Ease.INCUBIC);
                    key(main.pitch, 13, -42, Ease.LINEAR);
                    key(main.yaw, 5, -8 * m, Ease.OUTQUAD);
                    key(main.yaw, 9, -10 * m, Ease.INCUBIC);
                    key(main.yaw, 13, -10 * m, Ease.LINEAR);
                    // (a una mano: el otro brazo equilibra el golpe)
                    key(other.roll, 0, 0, Ease.LINEAR);
                    arm(other, 5, -88, 4 * m, -24 * m, Ease.OUTQUAD);
                    key(other.bend, 5, 18 * Taijutsu.ARM_BEND, Ease.OUTQUAD);
                    arm(other, 6, -90, 4 * m, -24 * m, Ease.INCUBIC);
                    key(other.bend, 6, 18 * Taijutsu.ARM_BEND, Ease.INCUBIC);
                    arm(other, 9, 38, 0, -44 * m, Ease.LINEAR);
                    key(other.bend, 9, 42 * Taijutsu.ARM_BEND, Ease.LINEAR);
                    arm(other, 13, 34, 0, -40 * m, Ease.INOUTSINE);
                    key(other.bend, 13, 44 * Taijutsu.ARM_BEND, Ease.INOUTSINE);
                    key(other.roll, end, 0, Ease.INOUTSINE);
                    key(a.body.pitch, 5, 16, Ease.OUTQUAD);
                    key(a.body.pitch, 6, 17, Ease.LINEAR);
                    key(a.body.pitch, 9, -32, Ease.INCUBIC);
                    key(a.body.pitch, 13, -30, Ease.LINEAR);
                    key(a.body.y, 0, 0, Ease.LINEAR);
                    key(a.body.y, 5, 0.04, Ease.OUTQUAD);
                    key(a.body.y, 9, -0.2, Ease.INCUBIC);
                    key(a.body.y, 13, -0.18, Ease.LINEAR);
                    key(a.body.y, end, 0, Ease.INOUTSINE);
                }
                // Hachazo ascendente: agachado, el hacha abajo y atrás, y la sube de golpe por delante hasta lo alto,
                // levantándose de puntillas
                case AXE_RISING -> {
                    key(main.pitch, 4, 30, Ease.OUTQUAD);
                    key(main.pitch, 5, 28, Ease.LINEAR);
                    key(main.pitch, 8, -110, Ease.INQUAD);
                    key(main.pitch, 10, -172, Ease.OUTCUBIC);
                    key(main.pitch, 12, -170, Ease.LINEAR);
                    key(main.yaw, 4, -25 * m, Ease.OUTQUAD);
                    key(main.yaw, 8, -5 * m, Ease.INQUAD);
                    key(main.yaw, 12, 10 * m, Ease.LINEAR);
                    // (a una mano: el otro brazo equilibra el golpe)
                    key(other.roll, 0, 0, Ease.LINEAR);
                    arm(other, 4, -48, 14 * m, -16 * m, Ease.INQUAD);
                    key(other.bend, 4, 40 * Taijutsu.ARM_BEND, Ease.INQUAD);
                    arm(other, 8, 10, 0, -40 * m, Ease.OUTCUBIC);
                    key(other.bend, 8, 30 * Taijutsu.ARM_BEND, Ease.OUTCUBIC);
                    arm(other, 10, 30, 0, -52 * m, Ease.LINEAR);
                    key(other.bend, 10, 26 * Taijutsu.ARM_BEND, Ease.LINEAR);
                    arm(other, 12, 28, 0, -50 * m, Ease.INOUTSINE);
                    key(other.bend, 12, 28 * Taijutsu.ARM_BEND, Ease.INOUTSINE);
                    key(other.roll, end, 0, Ease.INOUTSINE);
                    key(a.body.pitch, 4, -24, Ease.OUTQUAD);
                    key(a.body.pitch, 5, -24, Ease.LINEAR);
                    key(a.body.pitch, 8, 0, Ease.INQUAD);
                    key(a.body.pitch, 10, 14, Ease.OUTCUBIC);
                    key(a.body.pitch, 12, 12, Ease.LINEAR);
                    key(a.body.yaw, 4, 25 * m, Ease.OUTQUAD);
                    key(a.body.yaw, 8, 0, Ease.INQUAD);
                    key(a.body.yaw, 12, -10 * m, Ease.LINEAR);
                    key(a.body.y, 0, 0, Ease.LINEAR);
                    key(a.body.y, 4, -0.22, Ease.OUTQUAD);
                    key(a.body.y, 5, -0.22, Ease.LINEAR);
                    key(a.body.y, 10, 0.08, Ease.OUTCUBIC);
                    key(a.body.y, 12, 0.06, Ease.LINEAR);
                    key(a.body.y, end, 0, Ease.INOUTSINE);
                }
                // Torbellino: se retuerce hacia atrás con el hacha estirada al lado y da DOS vueltas, el gran giro (de -770 a 0 grados: así acaba
                // mirando al frente sin "desgirar"), con el brazo abierto; el otro brazo pegado al pecho
                case AXE_WHIRL -> {
                    key(main.pitch, 0, STANCE_ARM_PITCH, Ease.LINEAR);
                    key(main.pitch, 4, -88, Ease.OUTQUAD);
                    key(main.pitch, 14, -92, Ease.LINEAR);
                    key(main.pitch, 16, -85, Ease.OUTCUBIC);
                    key(main.yaw, 4, 85 * m, Ease.OUTQUAD);
                    key(main.yaw, 14, 80 * m, Ease.LINEAR);
                    key(main.yaw, 16, 20 * m, Ease.OUTCUBIC);
                    key(main.roll, 0, 0, Ease.LINEAR);
                    key(main.roll, 4, 20 * m, Ease.OUTQUAD);
                    key(main.roll, 14, 20 * m, Ease.LINEAR);
                    key(main.roll, end, 0, Ease.INOUTSINE);
                    key(other.pitch, 4, -50, Ease.OUTQUAD);
                    key(other.pitch, 14, -50, Ease.LINEAR);
                    key(other.yaw, 4, -30 * m, Ease.OUTQUAD);
                    key(other.yaw, 14, -30 * m, Ease.LINEAR);
                    key(a.body.yaw, 0, -360 * m, Ease.LINEAR);
                    key(a.body.yaw, 4, -410 * m, Ease.OUTQUAD);
                    key(a.body.yaw, 16, 0, Ease.OUTQUAD);
                    key(a.body.pitch, 4, -8, Ease.OUTQUAD);
                    key(a.body.pitch, 14, -10, Ease.LINEAR);
                    key(a.body.y, 0, 0, Ease.LINEAR);
                    key(a.body.y, 4, -0.15, Ease.OUTQUAD);
                    key(a.body.y, 14, -0.12, Ease.LINEAR);
                    key(a.body.y, end, 0, Ease.INOUTSINE);
                }
                // Golpe al suelo: un saltito con el hacha en alto, y cae clavándola en el suelo delante, rodilla abajo
                case AXE_SMASH, AXE_LEAP -> {
                    int up = 6;
                    int hit = strike.impact;
                    key(main.pitch, up, -185, Ease.OUTQUAD);
                    key(main.pitch, hit, -25, Ease.INCUBIC);
                    key(main.pitch, hit + 4, -28, Ease.LINEAR);
                    key(main.yaw, up, -5 * m, Ease.OUTQUAD);
                    key(main.yaw, hit, -12 * m, Ease.INCUBIC);
                    key(main.yaw, hit + 4, -12 * m, Ease.LINEAR);
                    // (a una mano: el otro brazo equilibra el golpe)
                    key(other.roll, 0, 0, Ease.LINEAR);
                    arm(other, up, -78, 0, -52 * m, Ease.INCUBIC);
                    key(other.bend, up, 22 * Taijutsu.ARM_BEND, Ease.INCUBIC);
                    arm(other, hit, 46, 0, -56 * m, Ease.LINEAR);
                    key(other.bend, hit, 34 * Taijutsu.ARM_BEND, Ease.LINEAR);
                    arm(other, hit + 4, 42, 0, -52 * m, Ease.INOUTSINE);
                    key(other.bend, hit + 4, 38 * Taijutsu.ARM_BEND, Ease.INOUTSINE);
                    key(other.roll, end, 0, Ease.INOUTSINE);
                    key(a.body.pitch, up, 18, Ease.OUTQUAD);
                    key(a.body.pitch, hit, -40, Ease.INCUBIC);
                    key(a.body.pitch, hit + 4, -36, Ease.LINEAR);
                    key(a.body.y, 0, 0, Ease.LINEAR);
                    key(a.body.y, 2, -0.12, Ease.OUTQUAD);
                    key(a.body.y, up, 0.35, Ease.OUTQUAD);
                    key(a.body.y, hit, -0.3, Ease.INCUBIC);
                    key(a.body.y, hit + 4, -0.26, Ease.LINEAR);
                    key(a.body.y, end, 0, Ease.INOUTSINE);
                    // Las piernas: recogidas en el aire; al caer, una rodilla adelante y la otra atrás
                    key(mainLeg.pitch, 0, 0, Ease.LINEAR);
                    key(mainLeg.pitch, up, -30, Ease.OUTQUAD);
                    key(mainLeg.pitch, hit, 25, Ease.INCUBIC);
                    key(mainLeg.pitch, hit + 4, 25, Ease.LINEAR);
                    key(mainLeg.pitch, end, 0, Ease.INOUTSINE);
                    key(otherLeg.pitch, 0, 0, Ease.LINEAR);
                    key(otherLeg.pitch, up, -40, Ease.OUTQUAD);
                    key(otherLeg.pitch, hit, -45, Ease.INCUBIC);
                    key(otherLeg.pitch, hit + 4, -45, Ease.LINEAR);
                    key(otherLeg.pitch, end, 0, Ease.INOUTSINE);
                }
                // Hachazo en el aire: en diagonal, de arriba a la derecha hasta abajo a la izquierda
                case AXE_AIR -> {
                    key(main.pitch, 3, -165, Ease.OUTQUAD);
                    key(main.pitch, 6, -45, Ease.INQUAD);
                    key(main.pitch, 9, -30, Ease.OUTCUBIC);
                    key(main.yaw, 3, 55 * m, Ease.OUTQUAD);
                    key(main.yaw, 6, -20 * m, Ease.INQUAD);
                    key(main.yaw, 9, -60 * m, Ease.OUTCUBIC);
                    // (a una mano: el otro brazo equilibra el golpe)
                    key(other.roll, 0, 0, Ease.LINEAR);
                    arm(other, 3, -72, 10 * m, -36 * m, Ease.INQUAD);
                    key(other.bend, 3, 24 * Taijutsu.ARM_BEND, Ease.INQUAD);
                    arm(other, 6, 16, 0, -56 * m, Ease.OUTCUBIC);
                    key(other.bend, 6, 30 * Taijutsu.ARM_BEND, Ease.OUTCUBIC);
                    arm(other, 9, 38, 0, -66 * m, Ease.INOUTSINE);
                    key(other.bend, 9, 28 * Taijutsu.ARM_BEND, Ease.INOUTSINE);
                    key(other.roll, end, 0, Ease.INOUTSINE);
                    key(a.body.yaw, 3, -35 * m, Ease.OUTQUAD);
                    key(a.body.yaw, 6, 15 * m, Ease.INQUAD);
                    key(a.body.yaw, 9, 40 * m, Ease.OUTCUBIC);
                    key(a.body.pitch, 3, 10, Ease.OUTQUAD);
                    key(a.body.pitch, 6, -22, Ease.INQUAD);
                    key(a.body.pitch, 9, -20, Ease.LINEAR);
                }
                // Hachazo corto: el hacha sube al hombro y cae recta al frente, cortando, seco y rápido (antes era un empujón con el palo: el hacha iba
                // atravesada y la estela recta, y no se entendía el golpe)
                case HAFT_BASH -> {
                    key(main.pitch, 2, -142, Ease.INQUAD);
                    key(main.pitch, 4, -80, Ease.OUTQUAD);
                    key(main.pitch, 6, -62, Ease.LINEAR);
                    key(main.yaw, 2, 6 * m, Ease.INQUAD);
                    key(main.yaw, 4, -6 * m, Ease.OUTQUAD);
                    key(main.yaw, 6, -8 * m, Ease.LINEAR);
                    // (a una mano: el otro brazo equilibra el golpe)
                    key(other.roll, 0, 0, Ease.LINEAR);
                    arm(other, 2, -52, 26 * m, 0, Ease.OUTCUBIC);
                    key(other.bend, 2, 72 * Taijutsu.ARM_BEND, Ease.OUTCUBIC);
                    arm(other, 4, 26, 0, -22 * m, Ease.LINEAR);
                    key(other.bend, 4, 76 * Taijutsu.ARM_BEND, Ease.LINEAR);
                    arm(other, 6, 24, 0, -22 * m, Ease.INOUTSINE);
                    key(other.bend, 6, 74 * Taijutsu.ARM_BEND, Ease.INOUTSINE);
                    key(other.roll, end, 0, Ease.INOUTSINE);
                    key(a.body.pitch, 2, 6, Ease.OUTQUAD);
                    key(a.body.pitch, 4, -14, Ease.OUTCUBIC);
                    key(a.body.pitch, 6, -12, Ease.LINEAR);
                    key(a.body.z, 0, 0, Ease.LINEAR);
                    key(a.body.z, 2, 0.15, Ease.OUTQUAD);
                    key(a.body.z, 4, -0.2, Ease.OUTCUBIC);
                    key(a.body.z, end, 0, Ease.INOUTSINE);
                }
                // Carga con escudo: el escudo por delante todo el rato, el cuerpo echado hacia delante y la espada atrás y abajo
                case SHIELD_CHARGE -> {
                    key(other.pitch, 1, -85, Ease.OUTQUAD);
                    key(other.pitch, 6, -92, Ease.OUTCUBIC);
                    key(other.pitch, 10, -90, Ease.LINEAR);
                    key(other.yaw, 1, 25 * m, Ease.OUTQUAD);
                    key(other.yaw, 10, 25 * m, Ease.LINEAR);
                    key(main.pitch, 1, 25, Ease.OUTQUAD);
                    key(main.pitch, 10, 25, Ease.LINEAR);
                    key(main.yaw, 1, -15 * m, Ease.OUTQUAD);
                    key(main.yaw, 10, -15 * m, Ease.LINEAR);
                    key(a.body.yaw, 1, 35 * m, Ease.OUTQUAD);
                    key(a.body.yaw, 10, 35 * m, Ease.LINEAR);
                    key(a.body.pitch, 1, -22, Ease.OUTQUAD);
                    key(a.body.pitch, 6, -26, Ease.OUTCUBIC);
                    key(a.body.pitch, 10, -20, Ease.LINEAR);
                    key(a.body.y, 0, 0, Ease.LINEAR);
                    key(a.body.y, 1, -0.08, Ease.OUTQUAD);
                    key(a.body.y, 10, -0.08, Ease.LINEAR);
                    key(a.body.y, end, 0, Ease.INOUTSINE);
                }
                // ---- Pico, pala, azada y el escudo en la mano principal (ToolAnimations)
                default -> {
                    if (ToolAnimations.handles(strike)) {
                        ToolAnimations.animate(a, strike, main, other, mainLeg, otherLeg, m);
                    } else if (MaceAnimations.handles(strike)) {
                        // ---- El MAZO (MaceAnimations)
                        MaceAnimations.animate(a, strike, main, other, mainLeg, otherLeg, m);
                    }
                }
            }
            // El brazo libre equilibra el golpe (si el golpe no lo mueve ya a mano): en esgrima, se lanza atrás y arriba; con hacha o
            // escudo, el contrapeso de Taijutsu de siempre
            if (fence) {
                if (untouched(other)) {
                    fencingFreeArm(other, strike, m);
                }
            } else if (Taijutsu.free(other)) {
                Taijutsu.counter(other, leftHanded ? 1 : -1, strike, STANCE_OTHER_PITCH, STANCE_OTHER_YAW * m, 0.8);
            }
            // Los codos: el del arma se recoge antes del tajo y se estira en el impacto; el otro se abre un poco
            Taijutsu.swordElbows(main, other, strike, MAIN_ELBOW, fence ? FENCE_OTHER_ELBOW : OTHER_ELBOW);
            // Más expresivo (ver Expressive): más recorrido de brazos y torso, y el brazo llega más lejos en el impacto con el
            // hombro por delante. (La ráfaga ya trae sus estocadas a medida; las vueltas completas van con sus grados exactos: agrandar
            // el giro lo dejaría en una vuelta "y pico". Los golpes de esgrima rehechos llevan ya sus grados finales, a mano: agrandarlos
            // los pasaba de rosca, con el brazo detrás de la cabeza. En esgrima el brazo libre ya va a mano, con su recorrido)
            boolean handTuned = fence && strike != Strike.SKY_SLASH && strike != Strike.GROUND_SLASH
                    && strike != Strike.DASH_SLASH;
            if (!spin && !handTuned && strike != Strike.FLURRY && strike != Strike.AXE_WHIRL && strike != Strike.SHIELD_DOOR) {
                Expressive.swing(main, STANCE_ARM_PITCH, STANCE_ARM_YAW * m, Expressive.ARM_SWING);
                if (!fence) {
                    Expressive.swing(other, STANCE_OTHER_PITCH, STANCE_OTHER_YAW * m, 1.15);
                }
                Expressive.twist(a.body, Expressive.BODY_TWIST);
            }
            Expressive.reach(main, strike, Expressive.SHOULDER_FORWARD, Expressive.ARM_STRETCH);
            // La hoja gira con el golpe y el cuerpo entero acompaña (cabeza, pies, cadera, inclinación y paso)
            blade(a, strike, leftHanded ? a.leftItem : a.rightItem, m);
            BodyMotion.apply(a, strike, BodyMotion.specOf(combo, step), m);
            if (spin) {
                spinFollow(a, end, BodyMotion.specOf(combo, step).look());
            }
            stance(a, main, other, end, Ease.INOUTSINE, m, fence);
            BladeRig.apply(a, strike, leftHanded);
        });
    }

    // ---- Utilidades de los golpes de esgrima
    // Un brazo entero en un tick: pitch, yaw y roll (grados)
    private static void arm(StateCollection arm, int tick, double pitch, double yaw, double roll, Ease ease) {
        key(arm.pitch, tick, pitch, ease);
        key(arm.yaw, tick, yaw, ease);
        key(arm.roll, tick, roll, ease);
    }

    // El torso en un tick: giro (yaw) e inclinación (pitch)
    private static void torso(AnimationBuilder a, int tick, double yaw, double pitch, Ease ease) {
        key(a.body.yaw, tick, yaw, ease);
        key(a.body.pitch, tick, pitch, ease);
    }

    // Una pierna en un tick: hacia dónde va (pitch: negativo = adelante) y cuánto se dobla la rodilla (bend, positivo)
    private static void leg(StateCollection leg, int tick, double pitch, double knee, Ease ease) {
        key(leg.pitch, tick, pitch, ease);
        key(leg.bend, tick, knee, ease);
    }

    // Las piernas en la postura de combate (Taijutsu: la de la espada detrás, la otra delante, rodillas dobladas)
    private static void legsStance(StateCollection mainLeg, StateCollection otherLeg, int tick, Ease ease) {
        leg(mainLeg, tick, Taijutsu.BACK_LEG, Taijutsu.BACK_KNEE, ease);
        leg(otherLeg, tick, Taijutsu.FRONT_LEG, Taijutsu.KNEE, ease);
    }

    // Cierra una vuelta completa sin "desgirar": dos fotogramas en el MISMO tick, la vuelta entera (±360°) y 0°, que se ven igual.
    // Player Animator llega al primero y sigue desde el segundo. Así el golpe acaba en 0° y, al fundirse con lo de debajo (o con el
    // golpe siguiente), el cuerpo no da la vuelta al revés
    private static void wrapTurn(State axis, int tick, double full, Ease after) {
        key(axis, tick, full, Ease.LINEAR);
        key(axis, tick, 0, after);
    }

    // En las vueltas completas, la cabeza y los pies siguen solo lo que el torso se aparta de una vuelta entera (BodyMotion los gira al
    // revés de TODO el giro: con 360° la cabeza daría media vuelta sobre el cuello). Durante la vuelta, los pies pivotan con el cuerpo
    private static final double SPIN_PLANT = 0.2;

    private static void spinFollow(AnimationBuilder a, int end, double look) {
        List<KeyFrame> frames = new ArrayList<>(a.body.yaw.getKeyFrames());
        a.head.yaw.getKeyFrames().clear();
        a.rightLeg.yaw.getKeyFrames().clear();
        a.leftLeg.yaw.getKeyFrames().clear();
        for (KeyFrame f : frames) {
            if (f.tick >= end) {
                continue;
            }
            // (las claves guardan radianes; lo que se aparta de una vuelta entera, entre -180 y 180)
            double rest = Mth.wrapDegrees(Math.toDegrees(f.value));
            key(a.head.yaw, f.tick, -rest * look, f.ease);
            key(a.rightLeg.yaw, f.tick, -rest * SPIN_PLANT, f.ease);
            key(a.leftLeg.yaw, f.tick, -rest * SPIN_PLANT, f.ease);
        }
        key(a.head.yaw, end, 0, Ease.INOUTSINE);
        key(a.rightLeg.yaw, end, 0, Ease.INOUTSINE);
        key(a.leftLeg.yaw, end, 0, Ease.INOUTSINE);
    }

    // ¿El golpe no ha tocado este brazo? (solo tiene la guardia del principio)
    private static boolean untouched(StateCollection arm) {
        return arm.pitch.getKeyFrames().size() <= 1 && arm.yaw.getKeyFrames().size() <= 1 && arm.roll.getKeyFrames().size() <= 1;
    }

    // El brazo libre en esgrima, si el golpe no lo mueve a mano: antes del golpe se adelanta un poco, como señalando al rival; en el
    // impacto se lanza atrás y arriba (el contrapeso) y vuelve a la guardia con un pequeño rebote
    private static void fencingFreeArm(StateCollection other, Strike strike, double m) {
        int end = strike.length;
        int impact = Math.max(1, Math.min(strike.impactTick(0), end - 1));
        int wind = Math.max(1, impact - 2);
        int follow = Math.min(end - 1, impact + 2);
        if (wind < impact) {
            arm(other, wind, -40, 25 * m, -25 * m, Ease.INQUAD);
        }
        arm(other, impact, 45, -8 * m, -105 * m, Ease.OUTQUAD);
        if (follow > impact) {
            arm(other, follow, 38, -4 * m, -98 * m, Ease.OUTBACK);
        }
    }

    // ---- Estocada en picado (PlungeController): la pose al caer (se mantiene hasta llegar abajo) y el golpe al llegar
    public static final int PLUNGE_LAND_LENGTH = 10;
    private static final Map<Boolean, KeyframeAnimation> PLUNGE_AIR = new HashMap<>();
    private static final Map<Boolean, KeyframeAnimation> PLUNGE_LAND = new HashMap<>();

    public static KeyframeAnimation plungeAir(boolean leftHanded) {
        return PLUNGE_AIR.computeIfAbsent(leftHanded, WeaponAnimations::createPlungeAir);
    }

    public static KeyframeAnimation plungeLand(boolean leftHanded) {
        return PLUNGE_LAND.computeIfAbsent(leftHanded, WeaponAnimations::createPlungeLand);
    }

    // Cayendo (y rebotando), como Link: sube la espada un instante por encima de la cabeza y la clava hacia abajo, y se queda
    // "subido" en ella como en un saltador: las dos manos juntas en la empuñadura delante de la cintura, la hoja recta hacia
    // abajo por debajo de los pies, y las piernas recogidas y juntas por encima de la cruz de la espada
    private static KeyframeAnimation createPlungeAir(boolean leftHanded) {
        double m = leftHanded ? -1.0 : 1.0;
        return build("plunge_air" + (leftHanded ? "_left" : "_right"), 4, true, a -> {
            var main = leftHanded ? a.leftArm : a.rightArm;
            var other = leftHanded ? a.rightArm : a.leftArm;
            var item = leftHanded ? a.leftItem : a.rightItem;
            key(main.pitch, 0, STANCE_ARM_PITCH, Ease.LINEAR);
            key(main.pitch, 1, -165, Ease.OUTQUAD);
            key(main.pitch, 4, -22, Ease.INCUBIC);
            key(main.yaw, 0, STANCE_ARM_YAW * m, Ease.LINEAR);
            key(main.yaw, 4, -18 * m, Ease.INCUBIC);
            key(main.roll, 0, 0, Ease.LINEAR);
            key(main.roll, 4, -22 * m, Ease.INCUBIC);
            key(other.pitch, 0, STANCE_OTHER_PITCH, Ease.LINEAR);
            key(other.pitch, 1, -160, Ease.OUTQUAD);
            key(other.pitch, 4, -22, Ease.INCUBIC);
            key(other.yaw, 0, STANCE_OTHER_YAW * m, Ease.LINEAR);
            key(other.yaw, 4, 18 * m, Ease.INCUBIC);
            key(other.roll, 0, 0, Ease.LINEAR);
            key(other.roll, 4, 22 * m, Ease.INCUBIC);
            // Erguido, algo encogido hacia arriba (la espada va debajo)
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 1, 8, Ease.OUTQUAD);
            key(a.body.pitch, 4, 4, Ease.INCUBIC);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 4, 0.18, Ease.INCUBIC);
            // Las piernas recogidas hacia delante y juntas, con los pies sobre la cruz
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 4, -42, Ease.OUTQUAD);
            key(a.rightLeg.roll, 0, 0, Ease.LINEAR);
            // (juntas, sin meterse una en la otra)
            key(a.rightLeg.roll, 4, -2, Ease.OUTQUAD);
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 4, -42, Ease.OUTQUAD);
            key(a.leftLeg.roll, 0, 0, Ease.LINEAR);
            key(a.leftLeg.roll, 4, 2, Ease.OUTQUAD);
            // La hoja recta hacia abajo (con los brazos 22° adelantados, la espada se gira 90 + 22; negativo = la punta sigue al brazo)
            key(item.pitch, 0, 0, Ease.LINEAR);
            key(item.pitch, 1, -30, Ease.OUTQUAD);
            key(item.pitch, 4, -112, Ease.INCUBIC);
        });
    }

    // Al llegar abajo: cae agachado en zancada con la espada clavada delante, aguanta un instante y se levanta a la guardia
    private static KeyframeAnimation createPlungeLand(boolean leftHanded) {
        double m = leftHanded ? -1.0 : 1.0;
        int end = PLUNGE_LAND_LENGTH;
        return build("plunge_land" + (leftHanded ? "_left" : "_right"), end, false, a -> {
            var main = leftHanded ? a.leftArm : a.rightArm;
            var other = leftHanded ? a.rightArm : a.leftArm;
            var item = leftHanded ? a.leftItem : a.rightItem;
            var mainLeg = leftHanded ? a.leftLeg : a.rightLeg;
            var otherLeg = leftHanded ? a.rightLeg : a.leftLeg;
            key(main.pitch, 0, -22, Ease.LINEAR);
            key(main.pitch, 1, -58, Ease.OUTCUBIC);
            key(main.pitch, 5, -58, Ease.LINEAR);
            key(main.yaw, 0, -18 * m, Ease.LINEAR);
            key(other.pitch, 0, -22, Ease.LINEAR);
            key(other.pitch, 1, -60, Ease.OUTCUBIC);
            key(other.pitch, 5, -60, Ease.LINEAR);
            key(other.yaw, 0, 18 * m, Ease.LINEAR);
            key(a.body.pitch, 0, 4, Ease.LINEAR);
            key(a.body.pitch, 1, -32, Ease.OUTCUBIC);
            key(a.body.pitch, 5, -32, Ease.LINEAR);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 1, -0.35, Ease.OUTCUBIC);
            key(a.body.y, 5, -0.35, Ease.LINEAR);
            key(a.body.y, end, 0, Ease.INOUTSINE);
            key(mainLeg.pitch, 0, -42, Ease.LINEAR);
            key(mainLeg.pitch, 1, 35, Ease.OUTCUBIC);
            key(mainLeg.pitch, 5, 35, Ease.LINEAR);
            key(mainLeg.pitch, end, 0, Ease.INOUTSINE);
            key(otherLeg.pitch, 0, -42, Ease.LINEAR);
            key(otherLeg.pitch, 1, -65, Ease.OUTCUBIC);
            key(otherLeg.pitch, 5, -65, Ease.LINEAR);
            key(otherLeg.pitch, end, 0, Ease.INOUTSINE);
            key(item.pitch, 0, -112, Ease.LINEAR);
            key(item.pitch, 1, BLADE_ALIGNED, Ease.OUTCUBIC);
            key(item.pitch, 5, BLADE_ALIGNED, Ease.LINEAR);
            key(item.pitch, end, 0, Ease.INOUTSINE);
            stance(a, main, other, end, Ease.INOUTSINE, m);
        });
    }

    // Ráfaga: cuánto gira el torso hacia cada estocada (el brazo pone el resto)
    private static final double FLURRY_BODY_FOLLOW = 0.45;
    // Dónde está cada punto de la ráfaga, como lo dibuja su estela (SwingTrails): a su alcance (unos 4 bloques), a la altura de un
    // pecho (1,3) más la de esa estocada, empezando a 0,3 del centro hacia el lado del arma
    private static final double FLURRY_DISTANCE = 4.0;
    private static final double FLURRY_AIM = 1.3;
    private static final double FLURRY_LINE_SIDE = 0.3;
    // Distancia del hombro al centro del cuerpo (a un lado)
    private static final double SHOULDER_SIDE = 0.37;

    // Hacia dónde tiene que apuntar el brazo para llegar al punto de una estocada de la ráfaga: {grados a la izquierda, grados
    // hacia arriba}, medidos desde el hombro del arma (m = -1 para zurdos)
    private static double[] flurryAim(double angleLeft, double heightOffset, double m) {
        double radians = Math.toRadians(angleLeft);
        double forward = FLURRY_DISTANCE * Math.cos(radians);
        // (a la izquierda positivo: el hombro y el inicio de la estela están al lado del arma, a la derecha en un diestro)
        double left = FLURRY_DISTANCE * Math.sin(radians) - FLURRY_LINE_SIDE * m + SHOULDER_SIDE * m;
        double horizontal = Math.sqrt(forward * forward + left * left);
        double yaw = Math.toDegrees(Math.atan2(left, forward));
        double pitch = Math.toDegrees(Math.atan2(FLURRY_AIM + heightOffset - StrikeShape.SHOULDER, horizontal));
        return new double[] { yaw, pitch };
    }

    // La rotación de la espada en la mano durante el golpe (pieza "item" de Player Animator; pitch positivo = la punta baja y
    // apunta hacia delante). Sin esto la espada va rígida, siempre igual respecto a la mano:
    // - estocadas y ráfaga: la hoja se alinea con el brazo y la PUNTA APUNTA AL ENEMIGO
    // - tajos: la hoja se tumba hacia delante y el filo gira siguiendo el barrido
    // - tajo desde arriba y ascendente: la hoja se echa atrás y cae (o sube) con el golpe
    private static void blade(AnimationBuilder a, Strike strike, KeyframeAnimation.StateCollection item, double m) {
        int end = strike.length;
        switch (strike) {
            // ---- Hacha: la cabeza del hacha va por delante en los barridos y cae de filo en los golpes de arriba abajo
            case AXE_SWING_R, AXE_SWING_L -> {
                double side = strike == Strike.AXE_SWING_R ? 1.0 : -1.0;
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 3, 25, Ease.OUTQUAD);
                key(item.pitch, 6, 85, Ease.INQUAD);
                key(item.pitch, 8, 90, Ease.LINEAR);
                key(item.pitch, end, 0, Ease.INOUTSINE);
                key(item.roll, 0, 0, Ease.LINEAR);
                key(item.roll, 3, -40 * side * m, Ease.OUTQUAD);
                key(item.roll, 6, 0, Ease.INQUAD);
                key(item.roll, 8, 35 * side * m, Ease.OUTCUBIC);
                key(item.roll, end, 0, Ease.INOUTSINE);
            }
            case AXE_CHOP, AXE_SMASH, AXE_LEAP, AXE_AIR -> {
                int hit = strike.impact;
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, Math.max(1, hit - 4), -40, Ease.OUTQUAD);
                key(item.pitch, hit, 105, Ease.INCUBIC);
                key(item.pitch, hit + 3, 105, Ease.LINEAR);
                key(item.pitch, end, 0, Ease.INOUTSINE);
            }
            case AXE_RISING -> {
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 4, 95, Ease.OUTQUAD);
                key(item.pitch, 8, 30, Ease.INQUAD);
                key(item.pitch, 10, -15, Ease.OUTCUBIC);
                key(item.pitch, end, 0, Ease.INOUTSINE);
            }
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
            // El barrido con dash, como el revés pero con el impacto en el tick 5
            case DASH_SLASH -> {
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 2, 25, Ease.OUTQUAD);
                key(item.pitch, 5, 85, Ease.INQUAD);
                key(item.pitch, 7, 90, Ease.LINEAR);
                key(item.pitch, end, 0, Ease.INOUTSINE);
                key(item.roll, 0, 0, Ease.LINEAR);
                key(item.roll, 2, 35 * m, Ease.OUTQUAD);
                key(item.roll, 5, 0, Ease.INQUAD);
                key(item.roll, 7, -35 * m, Ease.OUTCUBIC);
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
                key(item.pitch, 4, 40, Ease.INQUAD);
                key(item.pitch, 6, -10, Ease.OUTCUBIC);
                key(item.pitch, 7, -10, Ease.LINEAR);
                key(item.pitch, end, 0, Ease.INOUTSINE);
                // El filo gira siguiendo el barrido en diagonal (como en el barrido con dash)
                key(item.roll, 0, 0, Ease.LINEAR);
                key(item.roll, 2, 35 * m, Ease.OUTQUAD);
                key(item.roll, 4, 0, Ease.INQUAD);
                key(item.roll, 6, -30 * m, Ease.OUTCUBIC);
                key(item.roll, end, 0, Ease.INOUTSINE);
            }
            // Tajo al cielo: como el ascendente (la hoja abajo y adelante, y sube con el golpe)
            case SKY_SLASH -> {
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 2, 90, Ease.OUTQUAD);
                key(item.pitch, 5, -15, Ease.OUTCUBIC);
                key(item.pitch, 8, -15, Ease.LINEAR);
                key(item.pitch, end, 0, Ease.INOUTSINE);
            }
            // Barrido al cielo: la hoja abajo y adelante, sube con el barrido y se echa atrás sobre la cabeza; el filo gira con él
            case AIR_RISING -> {
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 2, 85, Ease.INQUAD);
                key(item.pitch, 5, -10, Ease.OUTQUAD);
                key(item.pitch, 8, -25, Ease.OUTQUAD);
                key(item.pitch, end, 0, Ease.INOUTSINE);
                key(item.roll, 0, 0, Ease.LINEAR);
                key(item.roll, 2, 30 * m, Ease.INQUAD);
                key(item.roll, 5, -10 * m, Ease.OUTQUAD);
                key(item.roll, end, 0, Ease.INOUTSINE);
            }
            // Tajo al suelo: la hoja se echa atrás arriba y cae hasta apuntar al suelo
            case GROUND_SLASH -> {
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 2, -35, Ease.OUTQUAD);
                key(item.pitch, 5, 110, Ease.INCUBIC);
                key(item.pitch, 8, 110, Ease.LINEAR);
                key(item.pitch, end, 0, Ease.INOUTSINE);
            }
            // La media luna en el aire: la hoja apunta atrás por encima de la cabeza y cae delante, de filo (como el tajo desde arriba)
            case AIR_SLASH -> {
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 1, -35, Ease.INQUAD);
                key(item.pitch, 4, 100, Ease.OUTQUAD);
                key(item.pitch, 6, 104, Ease.LINEAR);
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
            // Las estocadas desde la guardia y el contraataque: también con la punta al enemigo
            case GUARD_THRUST -> {
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 1, BLADE_ALIGNED * 0.5, Ease.OUTCUBIC);
                key(item.pitch, 2, BLADE_ALIGNED, Ease.OUTQUAD);
                key(item.pitch, 4, BLADE_ALIGNED, Ease.OUTBACK);
                key(item.pitch, end, 0, Ease.INOUTSINE);
            }
            case RIPOSTE -> {
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 1, BLADE_ALIGNED * 0.3, Ease.OUTCUBIC);
                key(item.pitch, 3, BLADE_ALIGNED, Ease.OUTQUAD);
                key(item.pitch, 5, BLADE_ALIGNED, Ease.OUTBACK);
                key(item.pitch, end, 0, Ease.INOUTSINE);
                // (el círculo de la muñeca que aparta la hoja del rival)
                key(item.roll, 0, 0, Ease.LINEAR);
                key(item.roll, 1, 40 * m, Ease.OUTCUBIC);
                key(item.roll, 3, 0, Ease.OUTQUAD);
                key(item.roll, end, 0, Ease.INOUTSINE);
            }
            // El corte bajo giratorio: la hoja tumbada hacia fuera, a ras de las piernas, con el filo por delante del giro
            case LOW_CUT -> {
                key(item.pitch, 0, 0, Ease.LINEAR);
                key(item.pitch, 1, 55, Ease.LINEAR);
                key(item.pitch, 4, 75, Ease.OUTQUAD);
                key(item.pitch, 6, 70, Ease.INOUTSINE);
                key(item.pitch, end, 0, Ease.INOUTSINE);
                key(item.roll, 0, 0, Ease.LINEAR);
                key(item.roll, 4, -25 * m, Ease.OUTQUAD);
                key(item.roll, end, 0, Ease.INOUTSINE);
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
                    key(item.roll, strike.impactTick(i), strike.impactAngle(i) * 0.25 * fan, Ease.OUTQUAD);
                }
                key(item.roll, end, 0, Ease.INOUTSINE);
            }
            // (pico, pala, azada y el escudo en la mano: ToolAnimations)
            default -> {
                if (MaceAnimations.handles(strike)) {
                    MaceAnimations.blade(strike, item, m);
                } else {
                    ToolAnimations.blade(strike, item, m);
                }
            }
        }
    }

    private static void stance(AnimationBuilder a, KeyframeAnimation.StateCollection main, KeyframeAnimation.StateCollection other,
            int tick, Ease ease, double m) {
        stance(a, main, other, tick, ease, m, false);
    }

    // La guardia entre golpes. fence = guardia de esgrima: la espada igual, pero el brazo libre alzado atrás y abierto (como contrapeso)
    private static void stance(AnimationBuilder a, KeyframeAnimation.StateCollection main, KeyframeAnimation.StateCollection other,
            int tick, Ease ease, double m, boolean fence) {
        key(main.pitch, tick, STANCE_ARM_PITCH, ease);
        key(main.yaw, tick, STANCE_ARM_YAW * m, ease);
        key(main.bend, tick, MAIN_ELBOW * Taijutsu.ARM_BEND, ease);
        if (fence) {
            key(main.roll, tick, 0, ease);
            key(other.pitch, tick, FENCE_OTHER_PITCH, ease);
            key(other.yaw, tick, FENCE_OTHER_YAW * m, ease);
            key(other.roll, tick, FENCE_OTHER_ROLL * m, ease);
            key(other.bend, tick, FENCE_OTHER_ELBOW * Taijutsu.ARM_BEND, ease);
        } else {
            key(other.pitch, tick, STANCE_OTHER_PITCH, ease);
            key(other.yaw, tick, STANCE_OTHER_YAW * m, ease);
            key(other.bend, tick, OTHER_ELBOW * Taijutsu.ARM_BEND, ease);
        }
        key(a.body.pitch, tick, STANCE_LEAN, ease);
        key(a.body.yaw, tick, 0, ease);
    }
}
