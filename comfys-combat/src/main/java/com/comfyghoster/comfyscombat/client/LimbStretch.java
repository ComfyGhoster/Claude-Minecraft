package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import java.util.ArrayList;
import java.util.List;

import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection;
import dev.kosmx.playerAnim.core.util.Ease;

// "Squash and stretch" de los dibujos animados en la extremidad que golpea (la pieza entera: pierna o brazo). Alrededor de cada
// impacto, siguiendo el mismo patrón:
// - anticipación (1 tick antes): la extremidad se encoge un poco y se afina, como tomando impulso
// - impacto: se ESTIRA a lo largo (llega más lejos, que es lo que marca la estela) y ENGORDA
// - se mantiene un momento y vuelve a su tamaño
// Player Animator escala cada pieza en sus propios ejes, así que scaleY es siempre "a lo largo de la extremidad", sea cual sea
// su giro. Escalar solo la punta (el pie o el puño) no se puede con Player Animator: haría falta una capa de render propia.
// Todos los números son ajustes de ojo: si se ve exagerado, bajar los valores.
final class LimbStretch {
    // Cuánto se alarga la pierna en el impacto (la pisada con las dos piernas, menos) y el brazo en un puñetazo
    static final double LEG_LENGTH = 1.6;
    static final double STOMP_LENGTH = 1.3;
    static final double ARM_LENGTH = 1.25;
    // Cuánto engorda en el impacto (grosor) y cuánto se afina y acorta en la anticipación
    static final double FAT = 1.25;
    static final double THIN = 0.9;
    static final double SHRINK = 0.95;

    private LimbStretch() {
    }

    // Pone las claves de escala de "limb" para todos los impactos de "strike". "length" = alargamiento máximo (1 = no alarga)
    static void apply(StateCollection limb, Strike strike, double length) {
        int end = strike.length;
        // (tick, largo, grueso), en orden creciente de tick
        List<double[]> frames = new ArrayList<>();
        frames.add(new double[] { 0, 1.0, 1.0 });
        int last = 0;
        for (int i = 0; i < strike.impactCount(); i++) {
            int t = strike.impactTick(i);
            double[][] wanted = {
                    { t - 2, 1.0, 1.0 },
                    { t - 1, SHRINK, THIN },
                    { t, length, FAT },
                    { t + 2, length, FAT },
                    { t + 4, 1.0, 1.0 },
            };
            for (double[] frame : wanted) {
                int tick = (int) Math.min(frame[0], end - 1);
                if (tick > last) {
                    frames.add(new double[] { tick, frame[1], frame[2] });
                    last = tick;
                }
            }
        }
        frames.add(new double[] { end, 1.0, 1.0 });
        for (double[] frame : frames) {
            int tick = (int) frame[0];
            key(limb.scaleY, tick, frame[1], Ease.INOUTSINE);
            key(limb.scaleX, tick, frame[2], Ease.INOUTSINE);
            key(limb.scaleZ, tick, frame[2], Ease.INOUTSINE);
        }
    }
}
