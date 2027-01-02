package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import java.util.List;

import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation.KeyFrame;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection.State;
import dev.kosmx.playerAnim.core.util.Ease;
import net.minecraft.util.Mth;

// Un personaje más EXPRESIVO al golpear: se aplica a las animaciones de los golpes ya hechas (sin reescribirlas una a una):
// - más recorrido de los brazos: cada giro se agranda respecto a la postura de guardia (se abre más al coger impulso y llega más
//   lejos al acabar), y el torso gira más con el golpe
// - el brazo LLEGA más lejos en el impacto: el hombro se adelanta y la pieza se estira un poco (y se recoge un instante antes, como
//   tomando impulso)
// Todos los números son ajustes de ojo: si se ve exagerado, bajarlos
final class Expressive {
    // Cuánto se agranda el recorrido de los brazos y el giro del torso (1 = como estaba)
    static final double ARM_SWING = 1.3;
    static final double BODY_TWIST = 1.2;
    // Cuánto se adelanta el hombro en el impacto (píxeles del modelo: 16 = un bloque) y cuánto se estira el brazo
    // (el brazo mide 4 de fondo: con más de 3 se despega del pecho)
    static final double SHOULDER_FORWARD = 2.8;
    // (2026-11-19: de 1,4 a 1,08: el codo ya se estira de verdad)
    static final double ARM_STRETCH = 1.08;

    private Expressive() {
    }

    // Agranda el recorrido de un brazo alrededor de su postura de guardia (grados)
    static void swing(StateCollection arm, double stancePitch, double stanceYaw, double factor) {
        scale(arm.pitch, stancePitch, factor, -190.0, 70.0);
        scale(arm.yaw, stanceYaw, factor, -160.0, 160.0);
        scale(arm.roll, 0.0, factor, -120.0, 120.0);
    }

    // Agranda el giro del torso
    static void twist(StateCollection body, double factor) {
        scale(body.yaw, 0.0, factor, -170.0, 170.0);
    }

    // Si en algún impacto el brazo está estirado al frente (pitch de -75° o más), el hombro se adelanta y el brazo se estira ahí
    static void reach(StateCollection arm, Strike strike, double forward, double stretch) {
        if (!arm.pitch.isEnabled() || arm.z.isEnabled()) {
            return;
        }
        int end = strike.length;
        int last = 0;
        boolean any = false;
        for (int i = 0; i < strike.impactCount(); i++) {
            int t = strike.impactTick(i);
            if (t - 1 <= last || t + 2 >= end || !extendedAt(arm, t)) {
                continue;
            }
            if (!any) {
                key(arm.z, 0, 0, Ease.LINEAR);
                if (!arm.scaleY.isEnabled()) {
                    key(arm.scaleY, 0, 1.0, Ease.LINEAR);
                }
                any = true;
            }
            // Un instante antes se recoge (toma impulso) y en el impacto sale con el hombro por delante (z negativa = delante)
            key(arm.z, t - 1, forward * 0.3, Ease.OUTQUAD);
            key(arm.z, t, -forward, Ease.OUTCUBIC);
            key(arm.z, t + 2, -forward * 0.7, Ease.OUTQUAD);
            if (!hasScaleAround(arm, t)) {
                key(arm.scaleY, t - 1, 0.95, Ease.OUTQUAD);
                key(arm.scaleY, t, stretch, Ease.OUTCUBIC);
                key(arm.scaleY, t + 2, 1.0 + (stretch - 1.0) * 0.6, Ease.OUTQUAD);
            }
            last = t + 2;
        }
        if (any) {
            key(arm.z, end, 0, Ease.INOUTSINE);
            key(arm.scaleY, end, 1.0, Ease.INOUTSINE);
        }
    }

    // ¿El brazo apunta al frente (estirado) cerca de este tick?
    private static boolean extendedAt(StateCollection arm, int tick) {
        for (KeyFrame frame : arm.pitch.getKeyFrames()) {
            if (Math.abs(frame.tick - tick) <= 1 && Math.toDegrees(frame.value) <= -75.0) {
                return true;
            }
        }
        return false;
    }

    // ¿Ya tiene claves de estirado cerca de este tick? (los puñetazos las traen de LimbStretch)
    private static boolean hasScaleAround(StateCollection arm, int tick) {
        if (!arm.scaleY.isEnabled()) {
            return false;
        }
        for (KeyFrame frame : arm.scaleY.getKeyFrames()) {
            if (Math.abs(frame.tick - tick) <= 1 && frame.tick != 0) {
                return true;
            }
        }
        return false;
    }

    // Cada clave, más lejos de "center" (grados) por "factor", sin pasar de los límites. Los ángulos se guardan en radianes
    private static void scale(State state, double center, double factor, double min, double max) {
        if (!state.isEnabled()) {
            return;
        }
        double c = Math.toRadians(center);
        double low = Math.toRadians(min);
        double high = Math.toRadians(max);
        List<KeyFrame> frames = state.getKeyFrames();
        for (int i = 0; i < frames.size(); i++) {
            KeyFrame frame = frames.get(i);
            float value = (float) Mth.clamp(c + (frame.value - c) * factor, low, high);
            frames.set(i, new KeyFrame(frame.tick, value, frame.ease, frame.easingArg));
        }
    }
}
