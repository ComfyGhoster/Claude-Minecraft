package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.SpinAnimations.build;
import static com.comfyghoster.comfyscombat.client.SpinAnimations.key;

import java.util.EnumMap;
import java.util.Map;

import com.comfyghoster.comfyscombat.Strike;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.AnimationBuilder;
import dev.kosmx.playerAnim.core.util.Ease;

// Las animaciones del combate a mano (mismo sistema y mismas piezas que SpinAnimations: mira allí qué significa cada
// ángulo). Además, en los brazos: yaw = llevar el puño hacia el centro del pecho (en el brazo derecho con yaw negativo, en
// el izquierdo positivo) o hacia fuera (al revés).
// Cada golpe empieza y acaba en la postura de pelea (puños delante del pecho), así los golpes de un combo enlazan. Las
// piernas solo se mueven en los golpes que las usan; en los demás siguen andando como siempre.
// Los grados están calculados a mano: si algo sale al revés en el juego, basta con cambiar el signo del número
public final class FistAnimations {
    // Postura de pelea entre golpes: brazos delante y algo bajos, puños hacia el centro, un poco encorvado
    private static final double STANCE_ARM_PITCH = -70;
    private static final double STANCE_ARM_YAW = 20;
    private static final double STANCE_LEAN = -5;
    // Guardia de boxeo: puños delante de la cara, codos abajo, encorvado
    private static final double GUARD_ARM_PITCH = -120;
    private static final double GUARD_ARM_YAW = 22;
    private static final double GUARD_LEAN = -12;
    private static final double GUARD_DROP = -0.05;

    private static final Map<Strike, KeyframeAnimation> STRIKES = new EnumMap<>(Strike.class);
    // Lo que mueve cada golpe (para reconstruirlo con el movimiento de cuerpo propio de cada combo) y las variantes ya hechas
    private static final Map<Strike, SpinAnimations.Pose> MOVES = new EnumMap<>(Strike.class);
    private static final Map<Long, KeyframeAnimation> VARIANTS = new java.util.HashMap<>();
    private static final KeyframeAnimation GUARD;

    static {
        // Jab: el puño izquierdo sale recto, el hombro izquierdo adelante (el torso gira a la derecha)
        STRIKES.put(Strike.JAB, strike("jab", Strike.JAB, a -> {
            key(a.leftArm.pitch, 2, -95, Ease.OUTCUBIC);
            key(a.leftArm.pitch, 3, -95, Ease.LINEAR);
            key(a.leftArm.yaw, 2, 6, Ease.OUTCUBIC);
            key(a.leftArm.yaw, 3, 6, Ease.LINEAR);
            key(a.body.yaw, 2, -15, Ease.OUTCUBIC);
            key(a.body.yaw, 3, -15, Ease.LINEAR);
            key(a.body.pitch, 2, -10, Ease.OUTCUBIC);
        }));

        // Directo: el derecho, con un pequeño impulso hacia atrás y todo el torso girando a la izquierda
        STRIKES.put(Strike.CROSS, strike("cross", Strike.CROSS, a -> {
            key(a.rightArm.pitch, 1, -60, Ease.OUTQUAD);
            key(a.rightArm.pitch, 3, -95, Ease.OUTCUBIC);
            key(a.rightArm.pitch, 4, -95, Ease.LINEAR);
            key(a.rightArm.yaw, 3, -5, Ease.OUTCUBIC);
            key(a.rightArm.yaw, 4, -5, Ease.LINEAR);
            key(a.body.yaw, 1, -8, Ease.OUTQUAD);
            key(a.body.yaw, 3, 25, Ease.OUTCUBIC);
            key(a.body.yaw, 4, 25, Ease.LINEAR);
            key(a.body.pitch, 3, -12, Ease.OUTCUBIC);
        }));

        // Gancho izquierdo (final): el brazo sale abierto por la izquierda y barre hacia el centro con el codo alto
        STRIKES.put(Strike.HOOK, strike("hook", Strike.HOOK, a -> {
            key(a.leftArm.pitch, 2, -85, Ease.OUTQUAD);
            key(a.leftArm.pitch, 4, -90, Ease.OUTCUBIC);
            key(a.leftArm.pitch, 5, -90, Ease.LINEAR);
            key(a.leftArm.yaw, 2, -35, Ease.OUTQUAD);
            key(a.leftArm.yaw, 4, 40, Ease.OUTCUBIC);
            key(a.leftArm.yaw, 5, 40, Ease.LINEAR);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 2, -30, Ease.OUTQUAD);
            key(a.leftArm.roll, 4, -10, Ease.OUTCUBIC);
            key(a.leftArm.roll, Strike.HOOK.length, 0, Ease.INOUTSINE);
            key(a.body.yaw, 2, 20, Ease.OUTQUAD);
            key(a.body.yaw, 4, -35, Ease.OUTCUBIC);
            key(a.body.yaw, 5, -35, Ease.LINEAR);
            key(a.body.pitch, 4, -10, Ease.OUTCUBIC);
        }));

        // Crochet derecho: como el gancho, con el otro brazo
        STRIKES.put(Strike.RIGHT_HOOK, strike("right_hook", Strike.RIGHT_HOOK, a -> {
            key(a.rightArm.pitch, 1, -80, Ease.OUTQUAD);
            key(a.rightArm.pitch, 3, -90, Ease.OUTCUBIC);
            key(a.rightArm.pitch, 4, -90, Ease.LINEAR);
            key(a.rightArm.yaw, 1, 35, Ease.OUTQUAD);
            key(a.rightArm.yaw, 3, -40, Ease.OUTCUBIC);
            key(a.rightArm.yaw, 4, -40, Ease.LINEAR);
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 1, 30, Ease.OUTQUAD);
            key(a.rightArm.roll, 3, 10, Ease.OUTCUBIC);
            key(a.rightArm.roll, Strike.RIGHT_HOOK.length, 0, Ease.INOUTSINE);
            key(a.body.yaw, 1, -20, Ease.OUTQUAD);
            key(a.body.yaw, 3, 35, Ease.OUTCUBIC);
            key(a.body.yaw, 4, 35, Ease.LINEAR);
        }));

        // Uppercut (final): se agacha, baja el puño derecho y lo sube de golpe hasta arriba, levantándose
        STRIKES.put(Strike.UPPERCUT, strike("uppercut", Strike.UPPERCUT, a -> {
            int end = Strike.UPPERCUT.length;
            key(a.rightArm.pitch, 2, -20, Ease.OUTQUAD);
            key(a.rightArm.pitch, 5, -165, Ease.OUTCUBIC);
            key(a.rightArm.pitch, 7, -160, Ease.LINEAR);
            key(a.rightArm.yaw, 2, -10, Ease.OUTQUAD);
            key(a.rightArm.yaw, 7, -10, Ease.LINEAR);
            key(a.body.yaw, 2, -15, Ease.OUTQUAD);
            key(a.body.yaw, 5, 20, Ease.OUTCUBIC);
            key(a.body.yaw, 7, 20, Ease.LINEAR);
            key(a.body.pitch, 2, -15, Ease.OUTQUAD);
            key(a.body.pitch, 5, 10, Ease.OUTCUBIC);
            key(a.body.pitch, 7, 10, Ease.LINEAR);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 2, -0.15, Ease.OUTQUAD);
            key(a.body.y, 5, 0.05, Ease.OUTCUBIC);
            key(a.body.y, 7, 0.05, Ease.LINEAR);
            key(a.body.y, end, 0, Ease.INOUTSINE);
            // Agachado, las piernas se abren para que los pies no se hundan en el suelo
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 2, 25, Ease.OUTQUAD);
            key(a.rightLeg.pitch, 5, 0, Ease.OUTCUBIC);
            key(a.rightLeg.pitch, end, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 2, -25, Ease.OUTQUAD);
            key(a.leftLeg.pitch, 5, 0, Ease.OUTCUBIC);
            key(a.leftLeg.pitch, end, 0, Ease.LINEAR);
        }));

        // Codazo giratorio: gira el torso a la izquierda con el brazo derecho cruzado delante del pecho
        STRIKES.put(Strike.ELBOW, strike("elbow", Strike.ELBOW, a -> {
            key(a.rightArm.pitch, 1, -80, Ease.OUTQUAD);
            key(a.rightArm.pitch, 4, -90, Ease.OUTCUBIC);
            key(a.rightArm.pitch, 5, -90, Ease.LINEAR);
            key(a.rightArm.yaw, 1, -20, Ease.OUTQUAD);
            key(a.rightArm.yaw, 4, -70, Ease.OUTCUBIC);
            key(a.rightArm.yaw, 5, -70, Ease.LINEAR);
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 4, 20, Ease.OUTCUBIC);
            key(a.rightArm.roll, Strike.ELBOW.length, 0, Ease.INOUTSINE);
            key(a.body.yaw, 1, -25, Ease.OUTQUAD);
            key(a.body.yaw, 4, 50, Ease.OUTCUBIC);
            key(a.body.yaw, 5, 50, Ease.LINEAR);
        }));

        // Palmada doble (final): echa las dos manos atrás y las lanza juntas hacia delante dando un paso
        STRIKES.put(Strike.DOUBLE_PALM, strike("double_palm", Strike.DOUBLE_PALM, a -> {
            int end = Strike.DOUBLE_PALM.length;
            key(a.rightArm.pitch, 2, -60, Ease.OUTQUAD);
            key(a.rightArm.pitch, 5, -92, Ease.OUTCUBIC);
            key(a.rightArm.pitch, 7, -92, Ease.LINEAR);
            key(a.rightArm.yaw, 2, 15, Ease.OUTQUAD);
            key(a.rightArm.yaw, 5, -8, Ease.OUTCUBIC);
            key(a.rightArm.yaw, 7, -8, Ease.LINEAR);
            key(a.leftArm.pitch, 2, -60, Ease.OUTQUAD);
            key(a.leftArm.pitch, 5, -92, Ease.OUTCUBIC);
            key(a.leftArm.pitch, 7, -92, Ease.LINEAR);
            key(a.leftArm.yaw, 2, -15, Ease.OUTQUAD);
            key(a.leftArm.yaw, 5, 8, Ease.OUTCUBIC);
            key(a.leftArm.yaw, 7, 8, Ease.LINEAR);
            key(a.body.pitch, 2, 0, Ease.OUTQUAD);
            key(a.body.pitch, 5, -18, Ease.OUTCUBIC);
            key(a.body.pitch, 7, -18, Ease.LINEAR);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 5, -0.08, Ease.OUTCUBIC);
            key(a.body.y, 7, -0.08, Ease.LINEAR);
            key(a.body.y, end, 0, Ease.INOUTSINE);
            // El paso: pierna izquierda adelante, derecha atrás
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 5, 20, Ease.OUTCUBIC);
            key(a.rightLeg.pitch, 7, 20, Ease.LINEAR);
            key(a.rightLeg.pitch, end, 0, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 5, -25, Ease.OUTCUBIC);
            key(a.leftLeg.pitch, 7, -25, Ease.LINEAR);
            key(a.leftLeg.pitch, end, 0, Ease.INOUTSINE);
        }));

        // Palma: la mano izquierda abierta sale con fuerza, más girada que el jab
        STRIKES.put(Strike.PALM, strike("palm", Strike.PALM, a -> {
            key(a.leftArm.pitch, 1, -60, Ease.OUTQUAD);
            key(a.leftArm.pitch, 3, -100, Ease.OUTCUBIC);
            key(a.leftArm.pitch, 4, -100, Ease.LINEAR);
            key(a.leftArm.yaw, 3, 0, Ease.OUTCUBIC);
            key(a.leftArm.yaw, 4, 0, Ease.LINEAR);
            key(a.body.yaw, 3, -25, Ease.OUTCUBIC);
            key(a.body.yaw, 4, -25, Ease.LINEAR);
            key(a.body.pitch, 3, -12, Ease.OUTCUBIC);
        }));

        // Patada al aire (final del taijutsu): se agacha cogiendo impulso con la pierna derecha atrás y la lanza estirada
        // hasta arriba, echándose hacia atrás con los brazos abiertos para equilibrarse. La pierna izquierda, la de apoyo,
        // compensa la inclinación del cuerpo para quedarse recta (ángulo visto = pieza - body.pitch)
        STRIKES.put(Strike.RISING_KICK, strike("rising_kick", Strike.RISING_KICK, a -> {
            int end = Strike.RISING_KICK.length;
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 3, -0.18, Ease.OUTQUAD);
            key(a.body.y, 6, 0.05, Ease.OUTCUBIC);
            key(a.body.y, 9, 0.05, Ease.LINEAR);
            key(a.body.y, end, 0, Ease.INOUTSINE);
            key(a.body.pitch, 3, -12, Ease.OUTQUAD);
            key(a.body.pitch, 6, 28, Ease.OUTCUBIC);
            key(a.body.pitch, 9, 28, Ease.LINEAR);
            key(a.body.yaw, 3, 15, Ease.OUTQUAD);
            key(a.body.yaw, 6, 0, Ease.OUTCUBIC);
            key(a.body.yaw, 9, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 3, 35, Ease.OUTQUAD);
            key(a.rightLeg.pitch, 6, -140, Ease.OUTCUBIC);
            key(a.rightLeg.pitch, 9, -140, Ease.LINEAR);
            key(a.rightLeg.pitch, 13, -20, Ease.INOUTSINE);
            key(a.rightLeg.pitch, end, 0, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 3, -20, Ease.OUTQUAD);
            key(a.leftLeg.pitch, 6, 28, Ease.OUTCUBIC);
            key(a.leftLeg.pitch, 9, 28, Ease.LINEAR);
            key(a.leftLeg.pitch, end, 0, Ease.INOUTSINE);
            key(a.rightArm.pitch, 3, -40, Ease.OUTQUAD);
            key(a.rightArm.pitch, 6, 20, Ease.OUTCUBIC);
            key(a.rightArm.pitch, 9, 20, Ease.LINEAR);
            key(a.rightArm.yaw, 6, 0, Ease.OUTCUBIC);
            key(a.rightArm.yaw, 9, 0, Ease.LINEAR);
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 6, 70, Ease.OUTCUBIC);
            key(a.rightArm.roll, 9, 70, Ease.LINEAR);
            key(a.rightArm.roll, end, 0, Ease.INOUTSINE);
            key(a.leftArm.pitch, 3, -40, Ease.OUTQUAD);
            key(a.leftArm.pitch, 6, 20, Ease.OUTCUBIC);
            key(a.leftArm.pitch, 9, 20, Ease.LINEAR);
            key(a.leftArm.yaw, 6, 0, Ease.OUTCUBIC);
            key(a.leftArm.yaw, 9, 0, Ease.LINEAR);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 6, -70, Ease.OUTCUBIC);
            key(a.leftArm.roll, 9, -70, Ease.LINEAR);
            key(a.leftArm.roll, end, 0, Ease.INOUTSINE);
        }));

        // Martillazo en el aire: los dos brazos suben juntos por encima de la cabeza (con los puños unidos) y bajan de golpe
        // delante, como un martillo; el torso se echa atrás para coger impulso y se dobla con el golpe. Además, FistAnimator
        // inclina el torso según hacia dónde mira. Empieza y acaba en la postura normal
        STRIKES.put(Strike.AIR_SMASH, build("air_smash", Strike.AIR_SMASH.length, false, a -> {
            int end = Strike.AIR_SMASH.length;
            key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
            key(a.rightArm.pitch, 2, -175, Ease.OUTQUAD);
            key(a.rightArm.pitch, 4, -60, Ease.INCUBIC);
            key(a.rightArm.pitch, 5, -60, Ease.LINEAR);
            key(a.rightArm.pitch, end, 0, Ease.INOUTSINE);
            key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
            key(a.leftArm.pitch, 2, -175, Ease.OUTQUAD);
            key(a.leftArm.pitch, 4, -60, Ease.INCUBIC);
            key(a.leftArm.pitch, 5, -60, Ease.LINEAR);
            key(a.leftArm.pitch, end, 0, Ease.INOUTSINE);
            // Puños juntos en el centro: arriba, girando los brazos hacia dentro; abajo, cerrándolos delante del pecho
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 2, -15, Ease.OUTQUAD);
            key(a.rightArm.roll, 4, 0, Ease.INCUBIC);
            key(a.rightArm.roll, end, 0, Ease.LINEAR);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 2, 15, Ease.OUTQUAD);
            key(a.leftArm.roll, 4, 0, Ease.INCUBIC);
            key(a.leftArm.roll, end, 0, Ease.LINEAR);
            key(a.rightArm.yaw, 0, 0, Ease.LINEAR);
            key(a.rightArm.yaw, 4, -25, Ease.INCUBIC);
            key(a.rightArm.yaw, 5, -25, Ease.LINEAR);
            key(a.rightArm.yaw, end, 0, Ease.INOUTSINE);
            key(a.leftArm.yaw, 0, 0, Ease.LINEAR);
            key(a.leftArm.yaw, 4, 25, Ease.INCUBIC);
            key(a.leftArm.yaw, 5, 25, Ease.LINEAR);
            key(a.leftArm.yaw, end, 0, Ease.INOUTSINE);
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 2, 12, Ease.OUTQUAD);
            key(a.body.pitch, 4, -25, Ease.INCUBIC);
            key(a.body.pitch, 5, -25, Ease.LINEAR);
            key(a.body.pitch, end, 0, Ease.INOUTSINE);
            // Las piernas se recogen un poco hacia atrás con el golpe
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 4, 20, Ease.OUTQUAD);
            key(a.rightLeg.pitch, end, 0, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 4, 12, Ease.OUTQUAD);
            key(a.leftLeg.pitch, end, 0, Ease.INOUTSINE);
        }));

        // Patada voladora (al golpear corriendo): se echa hacia atrás y lanza los dos pies por delante, rectos (ángulo
        // visto = pieza - body.pitch: con el cuerpo a 45 atrás, las piernas a -45 quedan horizontales), con los brazos
        // hacia atrás. Empieza y acaba en la postura normal
        STRIKES.put(Strike.DROPKICK, build("dropkick", Strike.DROPKICK.length, false, a -> {
            int end = Strike.DROPKICK.length;
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 3, 45, Ease.OUTCUBIC);
            key(a.body.pitch, 7, 45, Ease.LINEAR);
            key(a.body.pitch, end, 0, Ease.INOUTSINE);
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 3, -40, Ease.OUTCUBIC);
            key(a.rightLeg.pitch, 7, -40, Ease.LINEAR);
            key(a.rightLeg.pitch, end, 0, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 3, -50, Ease.OUTCUBIC);
            key(a.leftLeg.pitch, 7, -50, Ease.LINEAR);
            key(a.leftLeg.pitch, end, 0, Ease.INOUTSINE);
            key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
            key(a.rightArm.pitch, 3, 60, Ease.OUTCUBIC);
            key(a.rightArm.pitch, 7, 60, Ease.LINEAR);
            key(a.rightArm.pitch, end, 0, Ease.INOUTSINE);
            key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
            key(a.leftArm.pitch, 3, 60, Ease.OUTCUBIC);
            key(a.leftArm.pitch, 7, 60, Ease.LINEAR);
            key(a.leftArm.pitch, end, 0, Ease.INOUTSINE);
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 3, 20, Ease.OUTCUBIC);
            key(a.rightArm.roll, 7, 20, Ease.LINEAR);
            key(a.rightArm.roll, end, 0, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 3, -20, Ease.OUTCUBIC);
            key(a.leftArm.roll, 7, -20, Ease.LINEAR);
            key(a.leftArm.roll, end, 0, Ease.INOUTSINE);
        }));

        // Guardia de boxeo: se mantiene mientras se tenga el clic derecho
        GUARD = build("guard", 3, true, a -> {
            key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
            key(a.rightArm.pitch, 3, GUARD_ARM_PITCH, Ease.OUTCUBIC);
            key(a.rightArm.yaw, 0, 0, Ease.LINEAR);
            key(a.rightArm.yaw, 3, -GUARD_ARM_YAW, Ease.OUTCUBIC);
            key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
            key(a.leftArm.pitch, 3, GUARD_ARM_PITCH, Ease.OUTCUBIC);
            key(a.leftArm.yaw, 0, 0, Ease.LINEAR);
            key(a.leftArm.yaw, 3, GUARD_ARM_YAW, Ease.OUTCUBIC);
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 3, GUARD_LEAN, Ease.OUTCUBIC);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 3, GUARD_DROP, Ease.OUTCUBIC);
        });
    }

    // Empujón con el escudo: dura 12 ticks; el barrido llega a su punto más fuerte en el tick 5
    public static final int BASH_LENGTH = 12;
    private static final KeyframeAnimation BASH_RIGHT = shieldBash(false);
    private static final KeyframeAnimation BASH_LEFT = shieldBash(true);

    private FistAnimations() {
    }

    public static KeyframeAnimation bash(boolean leftArm) {
        return leftArm ? BASH_LEFT : BASH_RIGHT;
    }

    // Barrido del escudo: parte del centro del pecho (brazo cruzado y adelante), echa el escudo un poco más al centro para
    // coger impulso y lo barre hacia el lado de su brazo, subiéndolo algo, mientras el torso gira con él. Es la misma
    // animación para los dos brazos con los signos cambiados. "out" = +1 en el brazo derecho (yaw positivo = hacia fuera) y
    // -1 en el izquierdo. El torso gira hacia el lado del brazo: yaw positivo del cuerpo = a la izquierda, o sea -out.
    // Los grados están calculados a mano: si el barrido sale al revés, basta con cambiar el signo de los números
    private static KeyframeAnimation shieldBash(boolean leftArm) {
        double out = leftArm ? -1.0 : 1.0;
        return build(leftArm ? "shield_bash_left" : "shield_bash_right", BASH_LENGTH, false, a -> {
            var arm = leftArm ? a.leftArm : a.rightArm;
            int end = BASH_LENGTH;
            // Brazo: del centro (yaw hacia dentro) hacia fuera, de pitch -80 (adelante) a -120 (adelante y arriba)
            key(arm.pitch, 0, -80, Ease.LINEAR);
            key(arm.pitch, 2, -85, Ease.OUTQUAD);
            key(arm.pitch, 5, -120, Ease.OUTCUBIC);
            key(arm.pitch, 8, -120, Ease.LINEAR);
            key(arm.pitch, end, 0, Ease.INOUTSINE);
            key(arm.yaw, 0, -25 * out, Ease.LINEAR);
            key(arm.yaw, 2, -45 * out, Ease.OUTQUAD);
            key(arm.yaw, 5, 80 * out, Ease.OUTCUBIC);
            key(arm.yaw, 8, 80 * out, Ease.LINEAR);
            key(arm.yaw, end, 0, Ease.INOUTSINE);
            key(arm.roll, 0, 0, Ease.LINEAR);
            key(arm.roll, 5, 15 * out, Ease.OUTCUBIC);
            key(arm.roll, 8, 15 * out, Ease.LINEAR);
            key(arm.roll, end, 0, Ease.INOUTSINE);
            // Torso: primero un poco al lado contrario (impulso), luego gira con el barrido y se inclina con la fuerza
            key(a.body.yaw, 0, 0, Ease.LINEAR);
            key(a.body.yaw, 2, 12 * out, Ease.OUTQUAD);
            key(a.body.yaw, 5, -28 * out, Ease.OUTCUBIC);
            key(a.body.yaw, 8, -28 * out, Ease.LINEAR);
            key(a.body.yaw, end, 0, Ease.INOUTSINE);
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 5, -8, Ease.OUTCUBIC);
            key(a.body.pitch, 8, -8, Ease.LINEAR);
            key(a.body.pitch, end, 0, Ease.INOUTSINE);
        });
    }

    public static KeyframeAnimation strike(Strike strike) {
        return strike(strike, -1, 0);
    }

    // El golpe "step" del combo "combo": cada combo mueve el cuerpo a su manera (BodyMotion). Combo -1: golpe suelto
    public static KeyframeAnimation strike(Strike strike, int combo, int step) {
        // Los golpes del estilo ágil (piernas) están en LegAnimations
        KeyframeAnimation legs = LegAnimations.of(strike, combo, step);
        if (legs != null) {
            return legs;
        }
        SpinAnimations.Pose moves = MOVES.get(strike);
        if (moves == null || combo < 0) {
            return STRIKES.get(strike);
        }
        long key = ((long) strike.ordinal() << 24) | ((long) (combo + 1) << 12) | step;
        return VARIANTS.computeIfAbsent(key, k -> buildStrike(strike.name().toLowerCase() + "_" + combo + "_" + step, strike, moves,
                combo, step));
    }

    public static KeyframeAnimation guard() {
        return GUARD;
    }

    // Un golpe: postura de pelea al principio y al final, y en medio lo que ponga "moves" (en orden de ticks)
    private static KeyframeAnimation strike(String name, Strike strike, SpinAnimations.Pose moves) {
        MOVES.put(strike, moves);
        return buildStrike(name, strike, moves, -1, 0);
    }

    private static KeyframeAnimation buildStrike(String name, Strike strike, SpinAnimations.Pose moves, int combo, int step) {
        return build(name, strike.length, false, a -> {
            stance(a, 0, Ease.LINEAR);
            moves.define(a);
            // Y el cuerpo entero acompaña al golpe (cabeza, pies, cadera, inclinación y paso)
            BodyMotion.apply(a, strike, BodyMotion.specOf(combo, step), 1.0);
            // El brazo que golpea se estira y engorda en el impacto (squash & stretch, ver LimbStretch)
            punchStretch(a, strike);
            stance(a, strike.length, Ease.INOUTSINE);
        });
    }

    // Estira y engorda cada brazo que llega a extenderse hacia el golpe: el que tiene el pitch muy adelantado (o arriba, en el
    // uppercut) justo en un impacto
    private static void punchStretch(AnimationBuilder a, Strike strike) {
        if (reachesAtImpact(a.rightArm, strike)) {
            LimbStretch.apply(a.rightArm, strike, LimbStretch.ARM_LENGTH);
        }
        if (reachesAtImpact(a.leftArm, strike)) {
            LimbStretch.apply(a.leftArm, strike, LimbStretch.ARM_LENGTH);
        }
    }

    private static boolean reachesAtImpact(dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection arm, Strike strike) {
        if (!arm.pitch.isEnabled()) {
            return false;
        }
        for (dev.kosmx.playerAnim.core.data.KeyframeAnimation.KeyFrame frame : arm.pitch.getKeyFrames()) {
            if (frame.value <= -80.0f) {
                for (int i = 0; i < strike.impactCount(); i++) {
                    if (Math.abs(frame.tick - strike.impactTick(i)) <= 1) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static void stance(AnimationBuilder a, int tick, Ease ease) {
        key(a.rightArm.pitch, tick, STANCE_ARM_PITCH, ease);
        key(a.rightArm.yaw, tick, -STANCE_ARM_YAW, ease);
        key(a.leftArm.pitch, tick, STANCE_ARM_PITCH, ease);
        key(a.leftArm.yaw, tick, STANCE_ARM_YAW, ease);
        key(a.body.pitch, tick, STANCE_LEAN, ease);
        key(a.body.yaw, tick, 0, ease);
    }
}
