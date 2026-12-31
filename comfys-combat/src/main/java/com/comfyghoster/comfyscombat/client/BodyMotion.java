package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import java.util.ArrayList;
import java.util.List;

import com.comfyghoster.comfyscombat.Combo;
import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation.AnimationBuilder;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.KeyFrame;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection;
import dev.kosmx.playerAnim.core.util.Ease;

// El movimiento de TODO el cuerpo en los golpes (para que el personaje no se vea tieso). Las animaciones de los golpes
// (WeaponAnimations, FistAnimations, LegAnimations) solo mueven brazos y torso; aquí se les añade, SIN tocar lo que ya mueven:
// - la cabeza compensa el giro del cuerpo y sigue mirando al frente (al girar el torso, el cuello gira al revés)
// - los pies se quedan más plantados que el torso (las piernas giran en sentido contrario una parte del giro)
// - un paso con cada golpe: una pierna adelante y la otra atrás, cambiando de pie de un golpe al siguiente
// - la cadera baja al golpear, el cuerpo se inclina hacia el lado del golpe, se desplaza de lado y se lanza hacia delante
// Cada golpe de cada combo tiene sus propios valores (Spec), así un mismo tajo se mueve distinto según el combo y el lugar que
// ocupa en él. Solo se añaden los ejes que el golpe no usa (isEnabled): si ya mueve las piernas o la cadera, se respeta.
// Los signos están calculados a mano, como en el resto: PLANT_SIGN y los signos de "lunge" son los primeros a mirar si algo
// sale al revés en el juego.
final class BodyMotion {
    // Si los pies giraban el doble en vez de quedarse plantados, cambiar a -1
    private static final double PLANT_SIGN = 1.0;

    // stepF / stepB: grados de la pierna que adelanta (hacia delante) y de la que se queda atrás (hacia atrás), en el impacto
    // dip: cuánto baja la cadera (bloques) · roll: inclinación lateral del cuerpo (grados) · sway: desplazamiento lateral
    // (bloques) · lunge: cuánto se lanza hacia delante (bloques) · plant: parte del giro del torso que los pies contrarrestan
    // (0 a 1) · look: parte del giro del cuerpo que la cabeza contrarresta (0 a 1) · lead: 1 = adelanta el pie del lado del arma
    // (o el derecho, a mano), -1 = el del otro lado
    record Spec(double stepF, double stepB, double dip, double roll, double sway, double lunge, double plant, double look,
            int lead) {
    }

    private static Spec s(double stepF, double stepB, double dip, double roll, double sway, double lunge, double plant,
            double look, int lead) {
        return new Spec(stepF, stepB, dip, roll, sway, lunge, plant, look, lead);
    }

    private static final Spec DEFAULT = s(18, 14, 0.07, 4, 0.04, 0.06, 0.35, 0.6, -1);

    // [combo][golpe], por el número de cada combo (ver Combo). Los que no están aquí usan los valores por defecto
    private static final Spec[][] TABLE = new Spec[Combo.idLimit()][];
    private static final int BOXER = Combo.BOXER.id, UPPERCUT_CHAIN = Combo.UPPERCUT_CHAIN.id, ELBOW_PALM = Combo.ELBOW_PALM.id, TAIJUTSU = Combo.TAIJUTSU.id, SWORD_SLASHES = Combo.SWORD_SLASHES.id, SWORD_CROSS = Combo.SWORD_CROSS.id, FENCING = Combo.FENCING.id, ASCENDING = Combo.ASCENDING.id, LOW_SWEEPER = Combo.LOW_SWEEPER.id, BACKFLIP_CHAIN = Combo.BACKFLIP_CHAIN.id, WHIRLPOOL = Combo.WHIRLPOOL.id, PUNCH_FLURRY = Combo.PUNCH_FLURRY.id, PUNISHER = Combo.PUNISHER.id, CLOSE_QUARTERS = Combo.CLOSE_QUARTERS.id, TORNADO_KICKS = Combo.TORNADO_KICKS.id, QUICK_KICKS = Combo.QUICK_KICKS.id, STAB_CROSS = Combo.STAB_CROSS.id, FEINT = Combo.FEINT.id, LUNGE_CROSS = Combo.LUNGE_CROSS.id;

    static {
        // ---- Puños
        // Boxeo: jab, directo y gancho
        TABLE[BOXER] = new Spec[] { s(14, 10, 0.05, -4, 0.03, 0.05, 0.25, 0.5, -1), s(18, 14, 0.07, 6, 0.04, 0.08, 0.40, 0.6, 1),
                s(22, 20, 0.10, -9, -0.05, 0.06, 0.50, 0.7, -1) };
        // Uppercut: jab, crochet y uppercut (se agacha mucho y se levanta)
        TABLE[UPPERCUT_CHAIN] = new Spec[] { s(12, 12, 0.04, -5, 0.03, 0.04, 0.20, 0.5, -1), s(20, 16, 0.09, 8, 0.05, 0.05, 0.50, 0.7, 1),
                s(24, 18, 0.20, -5, 0.00, 0.10, 0.30, 0.4, -1) };
        // Codazo: directo, codazo giratorio y palmada doble que empuja con todo el cuerpo
        TABLE[ELBOW_PALM] = new Spec[] { s(20, 12, 0.06, 6, 0.04, 0.08, 0.40, 0.6, 1), s(16, 22, 0.08, -10, -0.06, 0.04, 0.60, 0.8, -1),
                s(30, 16, 0.14, 0, 0.00, 0.16, 0.20, 0.4, 1) };
        // Taijutsu: jab, directo, palma y patada alta
        TABLE[TAIJUTSU] = new Spec[] { s(14, 10, 0.05, -4, 0.03, 0.05, 0.25, 0.5, -1), s(18, 14, 0.07, 6, 0.04, 0.08, 0.40, 0.6, 1),
                s(24, 12, 0.08, -6, -0.04, 0.12, 0.30, 0.5, -1), s(0, 0, 0.00, 8, 0.05, 0.00, 0.30, 0.4, 1) };

        // ---- Espada (para un diestro; los zurdos se espejan)
        // Tajo: derecha, revés, tajo desde arriba (paso grande y el cuerpo entero detrás del golpe)
        TABLE[SWORD_SLASHES] = new Spec[] { s(30, 18, 0.10, 6, 0.06, 0.10, 0.35, 0.6, -1), s(24, 20, 0.08, -8, -0.07, 0.06, 0.40, 0.6, 1),
                s(40, 24, 0.20, 0, 0.00, 0.18, 0.20, 0.4, -1) };
        // Cruz: revés, tajo y dos tajos en cruz (giro con los pies muy plantados)
        TABLE[SWORD_CROSS] = new Spec[] { s(20, 26, 0.06, -7, -0.05, 0.04, 0.50, 0.7, 1), s(34, 14, 0.12, 8, 0.07, 0.12, 0.30, 0.6, -1),
                s(28, 28, 0.16, 0, 0.00, 0.00, 0.55, 0.8, -1) };
        // Esgrima: estocada, estocada con zancada y ráfaga (pie del arma adelante, cuerpo lanzado)
        TABLE[FENCING] = new Spec[] { s(38, 22, 0.08, 4, 0.03, 0.14, 0.15, 0.3, 1), s(30, 20, 0.10, 6, 0.04, 0.22, 0.10, 0.3, 1),
                s(26, 24, 0.10, 0, 0.00, 0.10, 0.20, 0.5, 1) };
        // Ascendente: tajo bajo y ancho, revés, tajo que sube y remate desde arriba
        TABLE[ASCENDING] = new Spec[] { s(26, 30, 0.16, 9, 0.08, 0.06, 0.45, 0.6, -1), s(30, 16, 0.10, -7, -0.06, 0.10, 0.30, 0.6, 1),
                s(0, 0, 0.00, -5, 0.00, 0.08, 0.30, 0.5, 1), s(44, 20, 0.24, 0, 0.00, 0.20, 0.15, 0.4, 1) };

        // ---- Estilo ágil (casi todo lo mueven ya las piernas: aquí van el cuerpo y la cabeza)
        TABLE[LOW_SWEEPER] = new Spec[] { s(0, 0, 0.00, -6, -0.04, 0.10, 0.30, 0.5, 1), s(0, 0, 0.00, 0, 0.00, 0.00, 0.15, 0.5, 1),
                s(0, 0, 0.00, 0, 0.00, 0.00, 0.00, 0.0, 1) };
        TABLE[BACKFLIP_CHAIN] = new Spec[] { s(0, 0, 0.00, -8, 0.00, 0.06, 0.45, 0.7, 1), s(0, 0, 0.00, 6, 0.04, 0.12, 0.30, 0.5, 1),
                s(0, 0, 0.00, 0, 0.00, 0.00, 0.00, 0.0, 1) };
        TABLE[WHIRLPOOL] = new Spec[] { s(0, 0, 0.00, 0, 0.00, 0.00, 0.15, 0.5, 1), s(0, 0, 0.00, 8, 0.00, 0.04, 0.45, 0.7, 1),
                s(0, 0, 0.00, 0, 0.00, 0.00, 0.00, 0.0, 1) };
        // (la patada en el aire del estilo ágil, AGILE_AIR_KICK, usa los valores por defecto)

        // ---- Los demás combos del sorteo: cada golpe reutiliza el movimiento de cuerpo del golpe parecido de otro combo, y los que se
        // repiten cambian de pie para no verse iguales
        // Ráfaga: jab, directo, otro jab (con el otro pie delante) y gancho
        TABLE[PUNCH_FLURRY] = new Spec[] { TABLE[BOXER][0], TABLE[BOXER][1], s(14, 10, 0.05, 4, -0.03, 0.05, 0.25, 0.5, 1), TABLE[BOXER][2] };
        // Castigo: directo, crochet, codazo y palmada doble
        TABLE[PUNISHER] = new Spec[] { TABLE[ELBOW_PALM][0], TABLE[UPPERCUT_CHAIN][1], TABLE[ELBOW_PALM][1], TABLE[ELBOW_PALM][2] };
        // Cuerpo a cuerpo: palma, codazo y gancho
        TABLE[CLOSE_QUARTERS] = new Spec[] { TABLE[TAIJUTSU][2], TABLE[ELBOW_PALM][1], TABLE[BOXER][2] };
        // Torbellino (ágil): frontal, circular, barrido bajo y barrido giratorio
        TABLE[TORNADO_KICKS] = new Spec[] { TABLE[LOW_SWEEPER][0], TABLE[BACKFLIP_CHAIN][0], TABLE[WHIRLPOOL][0], TABLE[WHIRLPOOL][2] };
        // Patadas rápidas (ágil): frontal, frontal con el otro pie, circular y barrido giratorio
        TABLE[QUICK_KICKS] = new Spec[] { TABLE[LOW_SWEEPER][0], s(0, 0, 0.00, 6, 0.04, 0.10, 0.30, 0.5, -1), TABLE[WHIRLPOOL][1], TABLE[WHIRLPOOL][2] };
        // Espada: estocada, revés y tajos en cruz
        TABLE[STAB_CROSS] = new Spec[] { TABLE[FENCING][0], TABLE[SWORD_SLASHES][1], TABLE[SWORD_CROSS][2] };
        // Espada: revés, estocada, tajo y remate desde arriba
        TABLE[FEINT] = new Spec[] { TABLE[SWORD_CROSS][0], TABLE[FENCING][0], TABLE[SWORD_SLASHES][0], TABLE[SWORD_SLASHES][2] };
        // Espada: zancada, revés y tajos en cruz
        TABLE[LUNGE_CROSS] = new Spec[] { TABLE[FENCING][1], TABLE[SWORD_SLASHES][1], TABLE[SWORD_CROSS][2] };
    }

    private BodyMotion() {
    }

    // Los valores del golpe número "step" del combo "combo" (combo -1 = golpe suelto o desconocido)
    static Spec specOf(int combo, int step) {
        if (combo < 0 || combo >= TABLE.length || TABLE[combo] == null || step < 0 || step >= TABLE[combo].length) {
            return DEFAULT;
        }
        return TABLE[combo][step];
    }

    // Añade el movimiento de cuerpo a un golpe ya definido, antes de que se le ponga la postura final. "m" = -1 para zurdos
    static void apply(AnimationBuilder a, Strike strike, Spec spec, double m) {
        int end = strike.length;
        int impact = Math.min(strike.impactTick(0), end - 1);
        // Los golpes que avanzan (Footwork): el paso empieza cuando el personaje empieza a desplazarse, y las piernas se abren
        // a la medida del paso (más cuanto más largo)
        double advance = Footwork.advanceOf(strike);
        int wind = advance > 0.0 ? Math.max(1, impact - Footwork.stepTicks(strike)) : Math.max(1, impact - 2);
        // (estilo Taijutsu: pasos más largos y más cuerpo detrás de cada golpe)
        double stepF = (advance > 0.0 ? Math.max(spec.stepF(), Footwork.frontLegFor(advance)) : spec.stepF()) * Taijutsu.STEP;
        double stepB = (advance > 0.0 ? Math.max(spec.stepB(), Footwork.backLegFor(advance)) : spec.stepB()) * Taijutsu.STEP;
        spec = new Spec(spec.stepF(), spec.stepB(), spec.dip() * Taijutsu.DIP, spec.roll() * Taijutsu.ROLL, spec.sway(),
                spec.lunge() * Taijutsu.LUNGE, spec.plant(), spec.look(), spec.lead());

        // 1) La cabeza y los pies reaccionan al giro y la inclinación del cuerpo
        if (a.body.yaw.isEnabled()) {
            follow(a, a.body.yaw.getKeyFrames(), end, spec, true);
        }
        if (a.body.pitch.isEnabled() && spec.look() > 0.0) {
            List<KeyFrame> frames = new ArrayList<>(a.body.pitch.getKeyFrames());
            boolean zero = frames.stream().anyMatch(f -> f.tick == 0);
            if (!zero) {
                key(a.head.pitch, 0, 0, Ease.LINEAR);
            }
            for (KeyFrame f : frames) {
                if (f.tick < end) {
                    // Se inclina el cuerpo adelante: la cabeza sube un poco para seguir mirando al frente
                    // (las claves guardan radianes y key() espera grados: antes se pasaban tal cual y salía casi nada)
                    key(a.head.pitch, f.tick, -Math.toDegrees(f.value) * spec.look() * 0.5, f.ease);
                }
            }
            key(a.head.pitch, end, 0, Ease.INOUTSINE);
        }

        // 2) Un paso con el golpe: la pierna que adelanta y la que se queda atrás. Empieza y acaba en la postura de combate (Taijutsu:
        // un pie delante y otro detrás, el de atrás del lado de la mano que ataca), así los golpes de un combo se enlazan sin ponerse de pie
        if (!a.rightLeg.pitch.isEnabled() && !a.leftLeg.pitch.isEnabled() && (stepF > 0.0 || stepB > 0.0)) {
            boolean rightLeads = spec.lead() * m > 0.0;
            var front = rightLeads ? a.rightLeg : a.leftLeg;
            var back = rightLeads ? a.leftLeg : a.rightLeg;
            // En la postura, la pierna derecha va detrás para un diestro (y la izquierda para un zurdo)
            double rightBase = m > 0.0 ? Taijutsu.BACK_LEG : Taijutsu.FRONT_LEG;
            double leftBase = m > 0.0 ? Taijutsu.FRONT_LEG : Taijutsu.BACK_LEG;
            double frontBase = rightLeads ? rightBase : leftBase;
            double backBase = rightLeads ? leftBase : rightBase;
            key(front.pitch, 0, frontBase, Ease.LINEAR);
            key(back.pitch, 0, backBase, Ease.LINEAR);
            if (advance > 0.0) {
                stride(a, front, back, impact, wind, end, stepF, stepB, frontBase, backBase);
            } else {
                key(front.pitch, wind, frontBase * 0.5 - stepF * 0.4, Ease.INOUTSINE);
                key(back.pitch, wind, backBase * 0.5 + stepB * 0.4, Ease.INOUTSINE);
                key(front.pitch, impact, -stepF, Ease.OUTCUBIC);
                key(back.pitch, impact, stepB, Ease.OUTCUBIC);
                int hold = Math.min(end - 1, impact + 2);
                if (hold > impact) {
                    key(front.pitch, hold, -stepF * 0.92, Ease.OUTQUAD);
                    key(back.pitch, hold, stepB * 0.92, Ease.OUTQUAD);
                }
                key(front.pitch, end, frontBase, Ease.INOUTSINE);
                key(back.pitch, end, backBase, Ease.INOUTSINE);
            }
            // Las rodillas (Taijutsu, con bendy-lib): dobladas en la postura; antes del golpe se recogen las dos, en el impacto la de
            // delante se dobla más (se lanza) y la de atrás se estira (empuja); luego vuelven a la postura
            if (!front.bend.isEnabled() && !back.bend.isEnabled()) {
                // (en la postura, la rodilla de la pierna de delante va más doblada que la de atrás)
                double rightKnee = m > 0.0 ? Taijutsu.BACK_KNEE : Taijutsu.KNEE;
                double leftKnee = m > 0.0 ? Taijutsu.KNEE : Taijutsu.BACK_KNEE;
                double frontKnee = rightLeads ? rightKnee : leftKnee;
                double backKnee = rightLeads ? leftKnee : rightKnee;
                key(front.bend, 0, frontKnee, Ease.LINEAR);
                key(back.bend, 0, backKnee, Ease.LINEAR);
                key(front.bend, wind, frontKnee - 8.0, Ease.INOUTSINE);
                key(back.bend, wind, backKnee + 10.0, Ease.INOUTSINE);
                key(front.bend, impact, Taijutsu.FRONT_KNEE_IMPACT, Ease.OUTCUBIC);
                key(back.bend, impact, Taijutsu.BACK_KNEE_IMPACT, Ease.OUTCUBIC);
                int hold = Math.min(end - 1, impact + 2);
                if (hold > impact) {
                    key(front.bend, hold, Taijutsu.FRONT_KNEE_IMPACT - 5.0, Ease.OUTQUAD);
                    key(back.bend, hold, Taijutsu.BACK_KNEE_IMPACT + 6.0, Ease.OUTQUAD);
                }
                key(front.bend, end, frontKnee, Ease.INOUTSINE);
                key(back.bend, end, backKnee, Ease.INOUTSINE);
            }
        }

        // 3) La cadera baja al golpear (desde la altura de la postura de combate, que ya es baja). En los golpes que avanzan, antes sube un
        // poco al despegar. (Con las rodillas dobladas las piernas "acortan": la cadera baja lo justo para que los pies sigan en el suelo)
        if (!a.body.y.isEnabled() && spec.dip() > 0.0) {
            key(a.body.y, 0, Taijutsu.HIP, Ease.LINEAR);
            int lift = Math.max(wind + 1, impact - 1);
            if (advance > 0.0 && lift < impact) {
                key(a.body.y, wind, Taijutsu.HIP - spec.dip() * 0.2, Ease.INOUTSINE);
                key(a.body.y, lift, Taijutsu.HIP + 0.04, Ease.OUTQUAD);
            } else {
                key(a.body.y, wind, Taijutsu.HIP - spec.dip() * 0.4, Ease.INOUTSINE);
            }
            key(a.body.y, impact, Taijutsu.HIP - spec.dip(), Ease.OUTCUBIC);
            key(a.body.y, end, Taijutsu.HIP, Ease.INOUTSINE);
        }

        // 4) El cuerpo se inclina hacia el golpe, se desplaza de lado y se lanza hacia delante
        if (!a.body.roll.isEnabled() && spec.roll() != 0.0) {
            key(a.body.roll, 0, 0, Ease.LINEAR);
            key(a.body.roll, wind, -spec.roll() * m * 0.5, Ease.OUTQUAD);
            key(a.body.roll, impact, spec.roll() * m, Ease.OUTCUBIC);
            key(a.body.roll, end, 0, Ease.INOUTSINE);
        }
        if (!a.body.x.isEnabled() && spec.sway() != 0.0) {
            key(a.body.x, 0, 0, Ease.LINEAR);
            key(a.body.x, wind, -spec.sway() * m * 0.4, Ease.OUTQUAD);
            key(a.body.x, impact, spec.sway() * m, Ease.OUTCUBIC);
            key(a.body.x, end, 0, Ease.INOUTSINE);
        }
        if (!a.body.z.isEnabled() && spec.lunge() > 0.0) {
            // (hacia delante es z negativa)
            key(a.body.z, 0, 0, Ease.LINEAR);
            key(a.body.z, wind, spec.lunge() * 0.3, Ease.OUTQUAD);
            key(a.body.z, impact, -spec.lunge(), Ease.OUTCUBIC);
            key(a.body.z, end, 0, Ease.INOUTSINE);
        }
    }

    // Un PASO de verdad en los golpes que avanzan (el personaje se desplaza a la vez, ver Footwork y FistController):
    // - despegue: el pie de atrás empuja un poco y el de delante sale hacia delante y algo ALTO (sobrepasa su sitio: se ve que se
    //   levanta), mientras el cuerpo sube un poco
    // - apoyo (impacto): el pie de delante se planta y el de atrás queda clavado detrás, estirado (el cuerpo ya avanzó)
    // - recuperación: el pie de atrás da su propio paso hacia delante (pasa por delante del cuerpo y vuelve a su sitio), en vez de
    //   deslizarse
    private static void stride(AnimationBuilder a, StateCollection front, StateCollection back, int impact, int wind, int end,
            double stepF, double stepB, double frontBase, double backBase) {
        int lift = Math.max(wind + 1, impact - 1);
        key(front.pitch, wind, frontBase * 0.5 + 6, Ease.OUTQUAD);
        key(back.pitch, wind, backBase * 0.5 - 6, Ease.OUTQUAD);
        if (lift < impact) {
            key(front.pitch, lift, -stepF * 1.25, Ease.OUTQUAD);
            key(back.pitch, lift, stepB * 0.6, Ease.OUTQUAD);
        }
        key(front.pitch, impact, -stepF, Ease.OUTCUBIC);
        key(back.pitch, impact, stepB, Ease.OUTCUBIC);
        int hold = Math.min(end - 2, impact + 2);
        if (hold > impact) {
            key(front.pitch, hold, -stepF * 0.9, Ease.OUTQUAD);
            key(back.pitch, hold, stepB * 0.95, Ease.OUTQUAD);
        }
        // El paso de recuperación del pie de atrás (si queda tiempo)
        int recover = (hold + end) / 2;
        if (recover > hold && recover < end) {
            key(back.pitch, recover, -14, Ease.INOUTSINE);
            key(front.pitch, recover, -stepF * 0.35, Ease.INOUTSINE);
        }
        key(front.pitch, end, frontBase, Ease.INOUTSINE);
        key(back.pitch, end, backBase, Ease.INOUTSINE);
        // (El cuerpo sube un poco al despegar: lo pone el paso 3, junto con la bajada de la cadera)
    }

    // La cabeza y las piernas siguen el giro del cuerpo en sentido contrario (una parte)
    private static void follow(AnimationBuilder a, List<KeyFrame> source, int end, Spec spec, boolean unused) {
        List<KeyFrame> frames = new ArrayList<>(source);
        boolean zero = frames.stream().anyMatch(f -> f.tick == 0);
        if (!zero) {
            key(a.head.yaw, 0, 0, Ease.LINEAR);
            key(a.rightLeg.yaw, 0, 0, Ease.LINEAR);
            key(a.leftLeg.yaw, 0, 0, Ease.LINEAR);
        }
        for (KeyFrame f : frames) {
            if (f.tick >= end) {
                continue;
            }
            // (las claves guardan radianes y key() espera grados)
            double degrees = Math.toDegrees(f.value);
            key(a.head.yaw, f.tick, -degrees * spec.look(), f.ease);
            key(a.rightLeg.yaw, f.tick, -degrees * spec.plant() * PLANT_SIGN, f.ease);
            key(a.leftLeg.yaw, f.tick, -degrees * spec.plant() * PLANT_SIGN, f.ease);
        }
        key(a.head.yaw, end, 0, Ease.INOUTSINE);
        key(a.rightLeg.yaw, end, 0, Ease.INOUTSINE);
        key(a.leftLeg.yaw, end, 0, Ease.INOUTSINE);
    }
}
