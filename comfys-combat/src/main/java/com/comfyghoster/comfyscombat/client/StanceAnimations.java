package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.buildLoop;
import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection.State;
import dev.kosmx.playerAnim.core.util.Ease;

// La postura de combate (modo combate), como los luchadores de Street Fighter. SOLO mueve la cadera y las piernas: los brazos
// quedan libres (andan como siempre; los golpes los mueven cuando toca). Son bucles que se repiten mientras dura el modo
// combate; los golpes (FistAnimations, WeaponAnimations) se ponen por encima de ellos y, al acabar, el personaje vuelve a esta
// postura sin saltos.
//
// - QUIETO (24 ticks): el cuerpo sube y baja doblando las rodillas (dos veces por vuelta), la cadera se balancea de un lado a
//   otro (una vez por vuelta) y los pies se arrastran adelante y atrás, uno compensando al otro
// - ANDANDO (12 ticks): dos saltitos por vuelta, uno por pie, con las piernas alternándose en el aire. Solo es animación: el
//   personaje no salta de verdad
// Mismos signos que el resto de animaciones del mod (mira SpinAnimations): pitch negativo del brazo = adelante; en las piernas,
// pitch negativo = adelante y positivo = atrás; "body.y" en bloques.
public final class StanceAnimations {
    // Qué se lleva en las manos: puños (o cualquier objeto que no es arma) o espada en la mano derecha o en la izquierda
    public enum Hands { FISTS, SWORD_RIGHT, SWORD_LEFT }

    public enum Mode { IDLE, WALK }

    private static final double LEAN = -6;

    private static final KeyframeAnimation[][] ANIMATIONS = new KeyframeAnimation[Hands.values().length][Mode.values().length];

    static {
        for (Hands hands : Hands.values()) {
            for (Mode mode : Mode.values()) {
                ANIMATIONS[hands.ordinal()][mode.ordinal()] = create(hands, mode);
            }
        }
    }

    private StanceAnimations() {
    }

    public static KeyframeAnimation of(Hands hands, Mode mode) {
        return ANIMATIONS[hands.ordinal()][mode.ordinal()];
    }

    private static KeyframeAnimation create(Hands hands, Mode mode) {
        boolean left = hands == Hands.SWORD_LEFT;
        double m = left ? -1.0 : 1.0;
        boolean idle = mode == Mode.IDLE;
        int length = idle ? 24 : 12;
        return buildLoop("stance_" + hands.name().toLowerCase() + "_" + mode.name().toLowerCase(), length, a -> {
            // La pierna de atrás es la del lado de la mano que ataca (en esgrima y en boxeo, el pie de ese lado va detrás)
            var backLeg = left ? a.leftLeg : a.rightLeg;
            var frontLeg = left ? a.rightLeg : a.leftLeg;

            // Cuerpo agachado un poco y echado hacia delante
            track(a.body.pitch, Ease.INOUTSINE, 0, LEAN, length, LEAN);
            if (idle) {
                // Rodillas: dos subidas y bajadas por vuelta; cadera: un vaivén de lado a lado; el peso va con ella
                track(a.body.y, Ease.INOUTSINE, 0, -0.07, 6, -0.16, 12, -0.07, 18, -0.16, 24, -0.07);
                track(a.body.x, Ease.INOUTSINE, 0, -0.04, 12, 0.04, 24, -0.04);
                track(a.body.roll, Ease.INOUTSINE, 0, -3, 12, 3, 24, -3);
                track(a.body.yaw, Ease.INOUTSINE, 0, 4 * m, 12, -4 * m, 24, 4 * m);
                // Los pies se arrastran: uno adelanta mientras el otro se queda, y al revés
                track(backLeg.pitch, Ease.INOUTSINE, 0, 12, 6, 3, 12, 12, 18, 24, 24, 12);
                track(frontLeg.pitch, Ease.INOUTSINE, 0, -12, 6, -24, 12, -12, 18, -3, 24, -12);
            } else {
                // Saltitos: un pie por salto; en lo alto (ticks 3 y 9) las piernas están en el aire y se cruzan
                track(a.body.y, Ease.INOUTSINE, 0, -0.15, 3, -0.03, 6, -0.15, 9, -0.03, 12, -0.15);
                track(a.body.x, Ease.INOUTSINE, 0, 0, 12, 0);
                track(a.body.roll, Ease.INOUTSINE, 0, 0, 3, -3, 6, 0, 9, 3, 12, 0);
                track(a.body.yaw, Ease.INOUTSINE, 0, 0, 12, 0);
                track(frontLeg.pitch, Ease.INOUTSINE, 0, -10, 3, -28, 6, 6, 9, 20, 12, -10);
                track(backLeg.pitch, Ease.INOUTSINE, 0, 6, 3, 20, 6, -10, 9, -28, 12, 6);
            }
            // (Los brazos no se tocan: andan como siempre, y los golpes los mueven cuando toca)
        });
    }

    // Fotogramas de un eje: pares "tick, grados (o bloques)"
    private static void track(State axis, Ease ease, double... tickAndValue) {
        for (int i = 0; i + 1 < tickAndValue.length; i += 2) {
            key(axis, (int) tickAndValue[i], tickAndValue[i + 1], ease);
        }
    }
}
