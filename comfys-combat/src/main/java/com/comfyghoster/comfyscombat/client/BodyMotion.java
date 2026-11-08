package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import java.util.ArrayList;
import java.util.List;

import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation.AnimationBuilder;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.KeyFrame;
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

    // [combo][golpe]; los números de combo son los de Strike (0-3 puños, 4-7 espada, 8-10 estilo ágil)
    private static final Spec[][] TABLE = new Spec[20][];

    static {
        // ---- Puños
        // Boxeo: jab, directo y gancho
        TABLE[0] = new Spec[] { s(14, 10, 0.05, -4, 0.03, 0.05, 0.25, 0.5, -1), s(18, 14, 0.07, 6, 0.04, 0.08, 0.40, 0.6, 1),
                s(22, 20, 0.10, -9, -0.05, 0.06, 0.50, 0.7, -1) };
        // Uppercut: jab, crochet y uppercut (se agacha mucho y se levanta)
        TABLE[1] = new Spec[] { s(12, 12, 0.04, -5, 0.03, 0.04, 0.20, 0.5, -1), s(20, 16, 0.09, 8, 0.05, 0.05, 0.50, 0.7, 1),
                s(24, 18, 0.20, -5, 0.00, 0.10, 0.30, 0.4, -1) };
        // Codazo: directo, codazo giratorio y palmada doble que empuja con todo el cuerpo
        TABLE[2] = new Spec[] { s(20, 12, 0.06, 6, 0.04, 0.08, 0.40, 0.6, 1), s(16, 22, 0.08, -10, -0.06, 0.04, 0.60, 0.8, -1),
                s(30, 16, 0.14, 0, 0.00, 0.16, 0.20, 0.4, 1) };
        // Taijutsu: jab, directo, palma y patada alta
        TABLE[3] = new Spec[] { s(14, 10, 0.05, -4, 0.03, 0.05, 0.25, 0.5, -1), s(18, 14, 0.07, 6, 0.04, 0.08, 0.40, 0.6, 1),
                s(24, 12, 0.08, -6, -0.04, 0.12, 0.30, 0.5, -1), s(0, 0, 0.00, 8, 0.05, 0.00, 0.30, 0.4, 1) };

        // ---- Espada (para un diestro; los zurdos se espejan)
        // Tajo: derecha, revés, tajo desde arriba (paso grande y el cuerpo entero detrás del golpe)
        TABLE[4] = new Spec[] { s(30, 18, 0.10, 6, 0.06, 0.10, 0.35, 0.6, -1), s(24, 20, 0.08, -8, -0.07, 0.06, 0.40, 0.6, 1),
                s(40, 24, 0.20, 0, 0.00, 0.18, 0.20, 0.4, -1) };
        // Cruz: revés, tajo y dos tajos en cruz (giro con los pies muy plantados)
        TABLE[5] = new Spec[] { s(20, 26, 0.06, -7, -0.05, 0.04, 0.50, 0.7, 1), s(34, 14, 0.12, 8, 0.07, 0.12, 0.30, 0.6, -1),
                s(28, 28, 0.16, 0, 0.00, 0.00, 0.55, 0.8, -1) };
        // Esgrima: estocada, estocada con zancada y ráfaga (pie del arma adelante, cuerpo lanzado)
        TABLE[6] = new Spec[] { s(38, 22, 0.08, 4, 0.03, 0.14, 0.15, 0.3, 1), s(30, 20, 0.10, 6, 0.04, 0.22, 0.10, 0.3, 1),
                s(26, 24, 0.10, 0, 0.00, 0.10, 0.20, 0.5, 1) };
        // Ascendente: tajo bajo y ancho, revés, tajo que sube y remate desde arriba
        TABLE[7] = new Spec[] { s(26, 30, 0.16, 9, 0.08, 0.06, 0.45, 0.6, -1), s(30, 16, 0.10, -7, -0.06, 0.10, 0.30, 0.6, 1),
                s(0, 0, 0.00, -5, 0.00, 0.08, 0.30, 0.5, 1), s(44, 20, 0.24, 0, 0.00, 0.20, 0.15, 0.4, 1) };

        // ---- Estilo ágil (casi todo lo mueven ya las piernas: aquí van el cuerpo y la cabeza)
        TABLE[8] = new Spec[] { s(0, 0, 0.00, -6, -0.04, 0.10, 0.30, 0.5, 1), s(0, 0, 0.00, 0, 0.00, 0.00, 0.15, 0.5, 1),
                s(0, 0, 0.00, 0, 0.00, 0.00, 0.00, 0.0, 1) };
        TABLE[9] = new Spec[] { s(0, 0, 0.00, -8, 0.00, 0.06, 0.45, 0.7, 1), s(0, 0, 0.00, 6, 0.04, 0.12, 0.30, 0.5, 1),
                s(0, 0, 0.00, 0, 0.00, 0.00, 0.00, 0.0, 1) };
        TABLE[10] = new Spec[] { s(0, 0, 0.00, 0, 0.00, 0.00, 0.15, 0.5, 1), s(0, 0, 0.00, 8, 0.00, 0.04, 0.45, 0.7, 1),
                s(0, 0, 0.00, 0, 0.00, 0.00, 0.00, 0.0, 1) };
        // (el combo 11 es el golpe en el aire del estilo ágil: usa los valores por defecto)

        // ---- Combos nuevos (12-19): cada golpe reutiliza el movimiento de cuerpo del golpe parecido de otro combo, y los que se
        // repiten cambian de pie para no verse iguales
        // Ráfaga: jab, directo, otro jab (con el otro pie delante) y gancho
        TABLE[12] = new Spec[] { TABLE[0][0], TABLE[0][1], s(14, 10, 0.05, 4, -0.03, 0.05, 0.25, 0.5, 1), TABLE[0][2] };
        // Castigo: directo, crochet, codazo y palmada doble
        TABLE[13] = new Spec[] { TABLE[2][0], TABLE[1][1], TABLE[2][1], TABLE[2][2] };
        // Cuerpo a cuerpo: palma, codazo y gancho
        TABLE[14] = new Spec[] { TABLE[3][2], TABLE[2][1], TABLE[0][2] };
        // Torbellino (ágil): frontal, circular, barrido bajo y barrido giratorio
        TABLE[15] = new Spec[] { TABLE[8][0], TABLE[9][0], TABLE[10][0], TABLE[10][2] };
        // Patadas rápidas (ágil): frontal, frontal con el otro pie, circular y barrido giratorio
        TABLE[16] = new Spec[] { TABLE[8][0], s(0, 0, 0.00, 6, 0.04, 0.10, 0.30, 0.5, -1), TABLE[10][1], TABLE[10][2] };
        // Espada: estocada, revés y tajos en cruz
        TABLE[17] = new Spec[] { TABLE[6][0], TABLE[4][1], TABLE[5][2] };
        // Espada: revés, estocada, tajo y remate desde arriba
        TABLE[18] = new Spec[] { TABLE[5][0], TABLE[6][0], TABLE[4][0], TABLE[4][2] };
        // Espada: zancada, revés y tajos en cruz
        TABLE[19] = new Spec[] { TABLE[6][1], TABLE[4][1], TABLE[5][2] };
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
        int wind = Math.max(1, impact - 2);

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
                    key(a.head.pitch, f.tick, -f.value * spec.look() * 0.5, f.ease);
                }
            }
            key(a.head.pitch, end, 0, Ease.INOUTSINE);
        }

        // 2) Un paso con el golpe: la pierna que adelanta y la que se queda atrás
        if (!a.rightLeg.pitch.isEnabled() && !a.leftLeg.pitch.isEnabled() && (spec.stepF() > 0.0 || spec.stepB() > 0.0)) {
            boolean rightLeads = spec.lead() * m > 0.0;
            var front = rightLeads ? a.rightLeg : a.leftLeg;
            var back = rightLeads ? a.leftLeg : a.rightLeg;
            key(front.pitch, 0, 0, Ease.LINEAR);
            key(back.pitch, 0, 0, Ease.LINEAR);
            key(front.pitch, wind, -spec.stepF() * 0.45, Ease.OUTQUAD);
            key(back.pitch, wind, spec.stepB() * 0.45, Ease.OUTQUAD);
            key(front.pitch, impact, -spec.stepF(), Ease.OUTCUBIC);
            key(back.pitch, impact, spec.stepB(), Ease.OUTCUBIC);
            key(front.pitch, end, 0, Ease.INOUTSINE);
            key(back.pitch, end, 0, Ease.INOUTSINE);
        }

        // 3) La cadera baja al golpear
        if (!a.body.y.isEnabled() && spec.dip() > 0.0) {
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, wind, -spec.dip() * 0.4, Ease.OUTQUAD);
            key(a.body.y, impact, -spec.dip(), Ease.OUTCUBIC);
            key(a.body.y, end, 0, Ease.INOUTSINE);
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
            key(a.head.yaw, f.tick, -f.value * spec.look(), f.ease);
            key(a.rightLeg.yaw, f.tick, -f.value * spec.plant() * PLANT_SIGN, f.ease);
            key(a.leftLeg.yaw, f.tick, -f.value * spec.plant() * PLANT_SIGN, f.ease);
        }
        key(a.head.yaw, end, 0, Ease.INOUTSINE);
        key(a.rightLeg.yaw, end, 0, Ease.INOUTSINE);
        key(a.leftLeg.yaw, end, 0, Ease.INOUTSINE);
    }
}
