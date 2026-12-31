package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import java.util.List;

import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation.KeyFrame;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection;
import dev.kosmx.playerAnim.core.util.Ease;

// El estilo TAIJUTSU de los golpes (2026-11-19, con referencias de un mod de artes marciales "wuxia"): que TODO el cuerpo trabaje en cada
// golpe y que los golpes de un combo se encadenen sin volver a ponerse de pie.
// - Postura de listo: cada golpe empieza y acaba en la postura de combate (StanceAnimations: un pie delante, otro detrás y la cadera
//   baja), no de pie con los pies juntos. El paso de cada golpe va encima (BodyMotion)
// - Más recorrido: pasos más largos, la cadera baja más, más inclinación y más impulso hacia delante (los multiplicadores de BodyMotion)
// - El brazo LIBRE: en los puñetazos vuelve a la barbilla (coverChin); en las patadas, los dos se abren para equilibrar (counter). Solo si
//   el golpe no mueve ya ese brazo a mano
final class Taijutsu {
    // Multiplicadores del movimiento de cuerpo de BodyMotion
    static final double STEP = 1.3;
    static final double DIP = 1.4;
    static final double ROLL = 1.35;
    static final double LUNGE = 1.25;
    // La postura de combate (la de StanceAnimations quieto, en su punto medio): piernas delante y detrás, y la cadera baja
    static final double FRONT_LEG = -12.0;
    static final double BACK_LEG = 12.0;
    static final double HIP = -0.1;

    // Las RODILLAS dobladas (grados; con bendy-lib, que trae Emotecraft: sin ella no se doblan y no pasa nada). En la postura y al
    // empezar y acabar cada golpe; en el impacto, la de delante se dobla más (se lanza) y la de atrás se estira (empuja)
    static final double KNEE = 50.0;
    // (la de atrás, más estirada: si no, ese pie se levanta del suelo)
    static final double BACK_KNEE = 25.0;
    static final double FRONT_KNEE_IMPACT = 80.0;
    static final double BACK_KNEE_IMPACT = 18.0;
    // En los BRAZOS el doblez natural del codo (el antebrazo hacia la cara con el brazo delante) va con el signo contrario que en las
    // rodillas: los valores de codos se escriben en positivo y se multiplican por esto al ponerlos
    static final double ARM_BEND = -1.0;

    private Taijutsu() {
    }

    // Las RODILLAS en una patada: la pierna que golpea "carga" la patada (rodilla arriba con la espinilla recogida) y se estira en el
    // impacto; la de apoyo se dobla algo. En los barridos (la pierna barre estirada por el suelo) la de apoyo se dobla mucho (agachado).
    // Solo si la patada no dobla ya esas piernas a mano
    static void kickKnees(StateCollection kicking, StateCollection support, Strike strike) {
        if (kicking.bend.isEnabled() || support.bend.isEnabled()) {
            return;
        }
        int end = strike.length;
        int impact = Math.max(1, Math.min(strike.impactTick(0), end - 1));
        int chamber = Math.max(1, impact - 2);
        int follow = Math.min(end - 1, impact + 2);
        boolean sweep = strike == Strike.LOW_SWEEP || strike == Strike.SPIN_SWEEP;
        key(kicking.bend, 0, BACK_KNEE, Ease.LINEAR);
        key(support.bend, 0, KNEE, Ease.LINEAR);
        if (sweep) {
            if (chamber < impact) {
                key(kicking.bend, chamber, 15.0, Ease.OUTQUAD);
                key(support.bend, chamber, 85.0, Ease.OUTQUAD);
            }
            key(kicking.bend, impact, 0.0, Ease.OUTCUBIC);
            key(support.bend, impact, 95.0, Ease.OUTCUBIC);
            if (follow > impact) {
                key(kicking.bend, follow, 6.0, Ease.OUTQUAD);
                key(support.bend, follow, 90.0, Ease.OUTQUAD);
            }
        } else {
            if (chamber < impact) {
                key(kicking.bend, chamber, 110.0, Ease.OUTQUAD);
                key(support.bend, chamber, KNEE - 10.0, Ease.OUTQUAD);
            }
            key(kicking.bend, impact, 4.0, Ease.OUTCUBIC);
            key(support.bend, impact, 28.0, Ease.OUTCUBIC);
            if (follow > impact) {
                key(kicking.bend, follow, 60.0, Ease.OUTQUAD);
            }
        }
        key(kicking.bend, end, BACK_KNEE, Ease.INOUTSINE);
        key(support.bend, end, KNEE, Ease.INOUTSINE);
    }

    // Los CODOS con espada: el del arma se recoge antes del tajo y se estira en el impacto (llega más lejos); el otro se abre un poco
    static void swordElbows(StateCollection main, StateCollection other, Strike strike, double mainGuard, double otherGuard) {
        int end = strike.length;
        int impact = Math.max(1, Math.min(strike.impactTick(0), end - 1));
        int wind = Math.max(1, impact - 2);
        int follow = Math.min(end - 1, impact + 2);
        if (wind < impact) {
            key(main.bend, wind, (mainGuard + 30.0) * ARM_BEND, Ease.INOUTSINE);
            key(other.bend, wind, (otherGuard + 8.0) * ARM_BEND, Ease.INOUTSINE);
        }
        key(main.bend, impact, 4.0 * ARM_BEND, Ease.OUTCUBIC);
        key(other.bend, impact, otherGuard * 0.55 * ARM_BEND, Ease.OUTCUBIC);
        if (follow > impact) {
            key(main.bend, follow, 10.0 * ARM_BEND, Ease.OUTQUAD);
            key(other.bend, follow, otherGuard * 0.7 * ARM_BEND, Ease.OUTQUAD);
        }
    }

    // Los CODOS de un brazo en un golpe a mano. striking = es el que golpea: antes del impacto se recoge (más doblado) y en el impacto
    // se estira (directos, palmas) o se queda doblado (ganchos) o se pliega del todo (codazo); luego vuelve a la guardia. El brazo
    // libre se abre un poco (menos doblado) mientras equilibra
    static void elbows(StateCollection arm, Strike strike, boolean striking, double guard) {
        int end = strike.length;
        int impact = Math.max(1, Math.min(strike.impactTick(0), end - 1));
        int wind = Math.max(1, impact - 2);
        int follow = Math.min(end - 1, impact + 2);
        double windBend;
        double impactBend;
        if (striking) {
            switch (strike) {
                case HOOK, RIGHT_HOOK -> {
                    windBend = 65;
                    impactBend = 88;
                }
                case UPPERCUT -> {
                    windBend = 110;
                    impactBend = 55;
                }
                case ELBOW -> {
                    windBend = 100;
                    impactBend = 125;
                }
                default -> {
                    windBend = 100;
                    impactBend = 6;
                }
            }
        } else {
            windBend = guard + 5.0;
            impactBend = 35.0;
        }
        if (wind < impact) {
            key(arm.bend, wind, windBend * ARM_BEND, Ease.INOUTSINE);
        }
        key(arm.bend, impact, impactBend * ARM_BEND, Ease.OUTCUBIC);
        if (follow > impact) {
            // (al volver, el codo se recoge antes que el hombro: el puño rebota en vez de quedarse clavado delante)
            key(arm.bend, follow, (impactBend + (guard - impactBend) * (striking ? 0.75 : 0.3)) * ARM_BEND, Ease.INOUTSINE);
        }
    }

    // ¿Este brazo está libre en el golpe? (solo tiene la pose de guardia del principio: el golpe no lo mueve)
    static boolean free(StateCollection arm) {
        return arm.pitch.getKeyFrames().size() <= 1 && arm.yaw.getKeyFrames().size() <= 1 && !arm.roll.isEnabled();
    }

    // El brazo libre equilibra: antes del impacto se recoge un poco en la guardia; en el impacto sale hacia atrás y se abre (como el
    // brazo que no golpea en las artes marciales); luego vuelve a la guardia. side: +1 brazo derecho, -1 izquierdo; stancePitch /
    // stanceYaw: su guardia; strength: cuánto (1 = normal)
    // LA MANO QUE NO GOLPEA, EN LOS PUÑETAZOS (2026-12-28): como un boxeador, vuelve a la barbilla mientras la otra sale (el codo pegado al
    // costado y muy doblado), y así tapa la cara y equilibra el giro. Antes se abría hacia atrás y se veía como un muñeco
    static void coverChin(StateCollection arm, int side, Strike strike, double stancePitch, double stanceYaw, double guard) {
        int end = strike.length;
        int impact = Math.max(1, Math.min(strike.impactTick(0), end - 1));
        int wind = Math.max(1, impact - 2);
        int follow = Math.min(end - 1, impact + 2);
        if (wind < impact) {
            key(arm.pitch, wind, stancePitch - 4.0, Ease.INOUTSINE);
            key(arm.yaw, wind, stanceYaw, Ease.INOUTSINE);
            key(arm.bend, wind, guard * ARM_BEND, Ease.INOUTSINE);
        }
        key(arm.pitch, impact, stancePitch + 26.0, Ease.OUTCUBIC);
        key(arm.yaw, impact, -side * 26.0, Ease.OUTCUBIC);
        key(arm.bend, impact, 112.0 * ARM_BEND, Ease.OUTCUBIC);
        if (follow > impact) {
            key(arm.pitch, follow, stancePitch + 20.0, Ease.INOUTSINE);
            key(arm.yaw, follow, -side * 24.0, Ease.INOUTSINE);
            key(arm.bend, follow, 104.0 * ARM_BEND, Ease.INOUTSINE);
        }
    }

    // LA CADERA MANDA: el torso empieza a girar un tick antes que el puño (la fuerza sube de los pies a la mano). Solo si entre la carga y el
    // impacto queda un tick libre
    static void hipsFirst(StateCollection body, Strike strike) {
        int impact = Math.min(strike.impactTick(0), strike.length - 1);
        KeyFrame before = null;
        KeyFrame at = null;
        for (KeyFrame frame : body.yaw.getKeyFrames()) {
            if (frame.tick < impact) {
                before = frame;
            } else if (at == null) {
                at = frame;
            }
        }
        if (before == null || at == null || at.tick != impact || before.tick >= impact - 1) {
            return;
        }
        List<KeyFrame> frames = body.yaw.getKeyFrames();
        float value = before.value + (at.value - before.value) * 0.6f;
        frames.add(frames.indexOf(at), new KeyFrame(impact - 1, value, Ease.INOUTSINE));
    }

    static void counter(StateCollection arm, int side, Strike strike, double stancePitch, double stanceYaw, double strength) {
        int end = strike.length;
        int impact = Math.max(1, Math.min(strike.impactTick(0), end - 1));
        int wind = Math.max(1, impact - 2);
        int follow = Math.min(end - 1, impact + 2);
        if (wind < impact) {
            key(arm.pitch, wind, stancePitch - 8.0 * strength, Ease.INOUTSINE);
            key(arm.yaw, wind, stanceYaw, Ease.INOUTSINE);
        }
        key(arm.pitch, impact, stancePitch + 55.0 * strength, Ease.OUTCUBIC);
        key(arm.yaw, impact, side * 30.0 * strength, Ease.OUTCUBIC);
        key(arm.roll, 0, 0, Ease.LINEAR);
        key(arm.roll, impact, side * 28.0 * strength, Ease.OUTCUBIC);
        if (follow > impact) {
            key(arm.pitch, follow, stancePitch + 38.0 * strength, Ease.OUTQUAD);
            key(arm.yaw, follow, side * 16.0 * strength, Ease.OUTQUAD);
            key(arm.roll, follow, side * 16.0 * strength, Ease.OUTQUAD);
        }
        key(arm.roll, end, 0, Ease.INOUTSINE);
    }
}
