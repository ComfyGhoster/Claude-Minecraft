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
    // Los codos doblados en la postura de pelea (grados; 0 = brazo recto). Taijutsu: el codo se recoge antes del golpe y se estira o se
    // dobla según el golpe (ver Taijutsu.elbows)
    static final double GUARD_ELBOW = 70;
    // Guardia de boxeo: puños delante de la cara, codos abajo, encorvado
    private static final double GUARD_LEAN = -12;
    // Lo que baja el cuerpo en la postura de pelea, en BLOQUES (negativo = abajo). Con las piernas de challengeStance (delante: muslo -40,
    // rodilla 60; detrás: muslo 25, rodilla 12) cada pierna mide 6·cos(40)+6·cos(20) = 10,24 px de alto en vez de 12: hay que bajar
    // 1,76 px = 0,11 bloques para que las DOS suelas toquen el suelo (las dos piernas miden lo mismo a propósito)
    static final double GUARD_DROP = -0.115;
    // La POSTURA RETADORA al cubrirse (guardia de puños, de espada y escudo): las piernas en "U" invertida, separadas hacia fuera, con las
    // dos rodillas dobladas (ver challengeStance). El muslo, 25 grados adelante; al ángulo de la pierna se le resta la inclinación del
    // cuerpo, que la inclina con él
    static final double STANCE_THIGH = -25;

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

        // Barrida de patada deslizándose: el cuerpo muy echado atrás y bajo, la pierna IZQUIERDA barre el suelo de izquierda a derecha delante
        // (casi horizontal), la derecha doblada, y los brazos abiertos para el equilibrio
        STRIKES.put(Strike.SLIDE_KICK, build("slide_kick", Strike.SLIDE_KICK.length, false, a -> {
            int end = Strike.SLIDE_KICK.length;
            key(a.body.pitch, 0, 55, Ease.LINEAR);
            key(a.body.pitch, 3, 65, Ease.OUTCUBIC);
            key(a.body.pitch, 8, 60, Ease.LINEAR);
            key(a.body.pitch, end, 0, Ease.INOUTSINE);
            key(a.body.y, 0, -0.6, Ease.LINEAR);
            key(a.body.y, 4, -0.7, Ease.OUTCUBIC);
            key(a.body.y, 8, -0.6, Ease.LINEAR);
            key(a.body.y, end, 0, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 0, -50, Ease.LINEAR);
            key(a.leftLeg.pitch, 2, -75, Ease.OUTQUAD);
            key(a.leftLeg.pitch, 8, -75, Ease.LINEAR);
            key(a.leftLeg.pitch, end, 0, Ease.INOUTSINE);
            key(a.leftLeg.yaw, 0, 40, Ease.LINEAR);
            key(a.leftLeg.yaw, 2, 55, Ease.OUTQUAD);
            key(a.leftLeg.yaw, 4, -60, Ease.OUTCUBIC);
            key(a.leftLeg.yaw, 8, -60, Ease.LINEAR);
            key(a.leftLeg.yaw, end, 0, Ease.INOUTSINE);
            // (la otra, recogida atrás: la que barre le pasa por delante sin atravesarla)
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 4, -30, Ease.OUTCUBIC);
            key(a.rightLeg.pitch, end, 0, Ease.INOUTSINE);
            key(a.rightArm.pitch, 0, -115, Ease.LINEAR);
            key(a.rightArm.pitch, 4, -100, Ease.OUTCUBIC);
            key(a.rightArm.pitch, end, 0, Ease.INOUTSINE);
            key(a.rightArm.roll, 0, 65, Ease.LINEAR);
            key(a.rightArm.roll, 4, 70, Ease.OUTCUBIC);
            key(a.rightArm.roll, end, 0, Ease.INOUTSINE);
            key(a.leftArm.pitch, 0, 85, Ease.LINEAR);
            key(a.leftArm.pitch, 4, 70, Ease.OUTCUBIC);
            key(a.leftArm.pitch, end, 0, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, -75, Ease.LINEAR);
            key(a.leftArm.roll, 4, -80, Ease.OUTCUBIC);
            key(a.leftArm.roll, end, 0, Ease.INOUTSINE);
            LimbStretch.apply(a.leftLeg, Strike.SLIDE_KICK, LimbStretch.LEG_LENGTH, LimbStretch.OUT);
        }));

        // Patada tras el doble salto mirando hacia ARRIBA: sale disparado hacia donde apunta como un trompo, girando 360 grados hasta
        // el final de la animación, con las dos piernas pegadas y estiradas y los brazos abiertos en V hacia arriba (la misma pose que
        // la patada giratoria lanzada hacia arriba)
        STRIKES.put(Strike.DIVE_KICK, SpinAnimations.topSpin("dive_kick", 1, Strike.DIVE_KICK.length));
        // Uppercut al cielo (mirando arriba): se agacha mucho y salta con el puño derecho estirado hacia arriba, el cuerpo echado
        // atrás, la rodilla derecha subiendo y el brazo izquierdo atrás para impulsarse. (Los brazos se agrandan después un 30 %
        // alrededor de la guardia, Expressive: -158 acaba en unos -185, recto hacia el cielo)
        STRIKES.put(Strike.SKY_UPPERCUT, strike("sky_uppercut", Strike.SKY_UPPERCUT, a -> {
            int end = Strike.SKY_UPPERCUT.length;
            key(a.rightArm.pitch, 2, -15, Ease.OUTQUAD);
            key(a.rightArm.pitch, 5, -158, Ease.OUTCUBIC);
            key(a.rightArm.pitch, 8, -152, Ease.LINEAR);
            key(a.rightArm.yaw, 2, -10, Ease.OUTQUAD);
            key(a.rightArm.yaw, 5, -4, Ease.OUTCUBIC);
            key(a.rightArm.yaw, 8, -4, Ease.LINEAR);
            key(a.leftArm.pitch, 2, -60, Ease.OUTQUAD);
            key(a.leftArm.pitch, 5, 25, Ease.OUTCUBIC);
            key(a.leftArm.pitch, 8, 20, Ease.LINEAR);
            key(a.body.pitch, 2, -18, Ease.OUTQUAD);
            key(a.body.pitch, 5, 12, Ease.OUTCUBIC);
            key(a.body.pitch, 8, 10, Ease.LINEAR);
            key(a.body.yaw, 2, -15, Ease.OUTQUAD);
            key(a.body.yaw, 5, 15, Ease.OUTCUBIC);
            key(a.body.yaw, 8, 15, Ease.LINEAR);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 2, -0.18, Ease.OUTQUAD);
            key(a.body.y, 5, 0.15, Ease.OUTCUBIC);
            key(a.body.y, 8, 0.1, Ease.LINEAR);
            key(a.body.y, end, 0, Ease.INOUTSINE);
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 2, 25, Ease.OUTQUAD);
            key(a.rightLeg.pitch, 5, -45, Ease.OUTCUBIC);
            key(a.rightLeg.pitch, 8, -40, Ease.LINEAR);
            key(a.rightLeg.pitch, end, 0, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 2, -25, Ease.OUTQUAD);
            key(a.leftLeg.pitch, 5, 8, Ease.OUTCUBIC);
            key(a.leftLeg.pitch, end, 0, Ease.INOUTSINE);
        }));

        // Martillo al suelo (mirando abajo): los dos puños juntos suben por encima de la cabeza echándose atrás y bajan de golpe
        // contra el suelo de delante, agachándose en zancada y doblándose sobre el golpe (ángulo que se ve = pieza - inclinación
        // del cuerpo: con el cuerpo a -40, los brazos a -60 apuntan casi rectos al suelo)
        STRIKES.put(Strike.HAMMER_FIST, strike("hammer_fist", Strike.HAMMER_FIST, a -> {
            int end = Strike.HAMMER_FIST.length;
            key(a.rightArm.pitch, 2, -165, Ease.OUTQUAD);
            key(a.rightArm.pitch, 5, -62, Ease.INCUBIC);
            key(a.rightArm.pitch, 8, -62, Ease.LINEAR);
            key(a.leftArm.pitch, 2, -165, Ease.OUTQUAD);
            key(a.leftArm.pitch, 5, -62, Ease.INCUBIC);
            key(a.leftArm.pitch, 8, -62, Ease.LINEAR);
            key(a.rightArm.yaw, 2, -10, Ease.OUTQUAD);
            key(a.rightArm.yaw, 5, -25, Ease.INCUBIC);
            key(a.rightArm.yaw, 8, -25, Ease.LINEAR);
            key(a.leftArm.yaw, 2, 10, Ease.OUTQUAD);
            key(a.leftArm.yaw, 5, 25, Ease.INCUBIC);
            key(a.leftArm.yaw, 8, 25, Ease.LINEAR);
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 2, -15, Ease.OUTQUAD);
            key(a.rightArm.roll, 5, 0, Ease.INCUBIC);
            key(a.rightArm.roll, end, 0, Ease.LINEAR);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 2, 15, Ease.OUTQUAD);
            key(a.leftArm.roll, 5, 0, Ease.INCUBIC);
            key(a.leftArm.roll, end, 0, Ease.LINEAR);
            key(a.body.pitch, 2, 12, Ease.OUTQUAD);
            key(a.body.pitch, 5, -40, Ease.INCUBIC);
            key(a.body.pitch, 8, -40, Ease.LINEAR);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 2, 0.02, Ease.OUTQUAD);
            key(a.body.y, 5, -0.3, Ease.INCUBIC);
            key(a.body.y, 8, -0.3, Ease.LINEAR);
            key(a.body.y, end, 0, Ease.INOUTSINE);
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 5, 30, Ease.INCUBIC);
            key(a.rightLeg.pitch, 8, 30, Ease.LINEAR);
            key(a.rightLeg.pitch, end, 0, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 5, -45, Ease.INCUBIC);
            key(a.leftLeg.pitch, 8, -45, Ease.LINEAR);
            key(a.leftLeg.pitch, end, 0, Ease.INOUTSINE);
        }));

        // Guardia de pelea (tipo Goku): se mantiene mientras se tenga el clic derecho. El torso girado con el hombro izquierdo delante, el puño
        // izquierdo adelantado a la altura de la barbilla y el derecho recogido junto al pecho, los dos codos bien doblados; piernas en la
        // postura de pelea (izquierda delante)
        GUARD = build("guard", 3, true, a -> {
            // Brazo de delante (izquierdo): el brazo adelante y algo cerrado, el antebrazo arriba
            key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
            key(a.leftArm.pitch, 3, -88, Ease.OUTCUBIC);
            key(a.leftArm.yaw, 0, 0, Ease.LINEAR);
            key(a.leftArm.yaw, 3, 18, Ease.OUTCUBIC);
            key(a.leftArm.bend, 0, 0, Ease.LINEAR);
            key(a.leftArm.bend, 3, 85 * Taijutsu.ARM_BEND, Ease.OUTCUBIC);
            // Brazo de atrás (derecho): pegado al costado, el puño junto al pecho
            key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
            key(a.rightArm.pitch, 3, -48, Ease.OUTCUBIC);
            key(a.rightArm.yaw, 0, 0, Ease.LINEAR);
            key(a.rightArm.yaw, 3, -30, Ease.OUTCUBIC);
            key(a.rightArm.bend, 0, 0, Ease.LINEAR);
            key(a.rightArm.bend, 3, 115 * Taijutsu.ARM_BEND, Ease.OUTCUBIC);
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 3, GUARD_LEAN * 0.6, Ease.OUTCUBIC);
            // (hombro izquierdo delante: el torso gira a la derecha)
            key(a.body.yaw, 0, 0, Ease.LINEAR);
            key(a.body.yaw, 3, -22, Ease.OUTCUBIC);
            key(a.head.yaw, 0, 0, Ease.LINEAR);
            key(a.head.yaw, 3, 18, Ease.OUTCUBIC);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 3, GUARD_DROP, Ease.OUTCUBIC);
            challengeStance(a, 3, GUARD_LEAN * 0.6);
        });
    }

    // Las piernas en la postura retadora (ver STANCE_THIGH), llegando a ella en el tick "at" desde las piernas rectas; lean: lo que se
    // inclina el cuerpo (grados), que se compensa en las piernas para que los pies sigan bajo la cadera
    static void challengeStance(AnimationBuilder a, int at, double lean) {
        // POSTURA DE PELEA (tipo artes marciales): la pierna IZQUIERDA adelantada y la DERECHA atrás, abiertas lo justo, las dos rodillas
        // dobladas y los pies mirando hacia delante (el de atrás algo abierto, como al apoyarse). Antes las dos piernas giraban 50 grados
        // hacia fuera y los pies quedaban de lado. A los ángulos se les resta la inclinación del cuerpo, que inclina las piernas con él
        // Delante: muslo adelante, rodilla doblada (el pie cae casi bajo la rodilla)
        key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
        key(a.leftLeg.pitch, at, -40 - lean, Ease.OUTCUBIC);
        key(a.leftLeg.bend, 0, 0, Ease.LINEAR);
        key(a.leftLeg.bend, at, 60, Ease.OUTCUBIC);
        key(a.leftLeg.roll, 0, 0, Ease.LINEAR);
        key(a.leftLeg.roll, at, -5, Ease.OUTCUBIC);
        key(a.leftLeg.yaw, 0, 0, Ease.LINEAR);
        key(a.leftLeg.yaw, at, 6, Ease.OUTCUBIC);
        // Detrás: muslo atrás, casi estirada pero con la rodilla algo doblada, el pie un poco abierto hacia fuera
        key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
        key(a.rightLeg.pitch, at, 25 - lean, Ease.OUTCUBIC);
        key(a.rightLeg.bend, 0, 0, Ease.LINEAR);
        key(a.rightLeg.bend, at, 12, Ease.OUTCUBIC);
        key(a.rightLeg.roll, 0, 0, Ease.LINEAR);
        key(a.rightLeg.roll, at, 5, Ease.OUTCUBIC);
        key(a.rightLeg.yaw, 0, 0, Ease.LINEAR);
        key(a.rightLeg.yaw, at, -18, Ease.OUTCUBIC);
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
        // La pisada en diagonal tras el doble salto: la patada "en picado" con la variante 1 (pies juntos, brazos en V, sin giro)
        if (strike == Strike.DIVE_KICK && combo == Strike.DIAGONAL_STOMP_VARIANT) {
            if (diveStomp == null) {
                diveStomp = SpinAnimations.diveStomp("dive_stomp", Strike.DIVE_KICK.length);
            }
            return diveStomp;
        }
        KeyframeAnimation own = strike.isFlow() ? FlowAnimations.of(strike) : BoxingAnimations.of(strike, combo);
        if (own != null) {
            return own;
        }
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

    private static KeyframeAnimation diveStomp;

    public static KeyframeAnimation guard() {
        return GUARD;
    }

    private static KeyframeAnimation swordGuard;

    // El parry con espada (clic derecho): la pose de andar cargando el giro de espada pero al revés de brazos: el brazo IZQUIERDO abierto
    // hacia fuera para el equilibrio y el DERECHO (el de la espada) levantado por delante, con la espada cruzada hacia arriba y delante.
    // Las piernas quedan libres (semirrectas, se mueven al andar) y el cuerpo apenas se inclina y se gira. Se mantiene mientras se cubre
    public static KeyframeAnimation swordGuard() {
        if (swordGuard == null) {
            swordGuard = build("sword_guard", 3, true, a -> {
                key(a.body.pitch, 0, 0, Ease.LINEAR);
                key(a.body.pitch, 3, -8, Ease.OUTCUBIC);
                key(a.body.yaw, 0, 0, Ease.LINEAR);
                key(a.body.yaw, 3, 14, Ease.OUTCUBIC);
                key(a.body.y, 0, 0, Ease.LINEAR);
                key(a.body.y, 3, GUARD_DROP, Ease.OUTCUBIC);
                // El brazo de la espada sale hacia la derecha, separado del cuerpo, y el codo se dobla trayendo la espada hasta el pecho: la hoja
                // queda de pie por delante del torso, cubriéndolo
                key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
                key(a.rightArm.pitch, 3, -35, Ease.OUTCUBIC);
                key(a.rightArm.roll, 0, 0, Ease.LINEAR);
                key(a.rightArm.roll, 3, 30, Ease.OUTCUBIC);
                key(a.rightArm.yaw, 0, 0, Ease.LINEAR);
                key(a.rightArm.yaw, 3, -35, Ease.OUTCUBIC);
                key(a.rightArm.bend, 0, 0, Ease.LINEAR);
                // (brazo -35 + codo 58: el antebrazo queda casi horizontal y la hoja, de pie delante del pecho)
                key(a.rightArm.bend, 3, 58 * Taijutsu.ARM_BEND, Ease.OUTCUBIC);
                // El izquierdo, algo abierto y doblado para el equilibrio
                key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
                key(a.leftArm.pitch, 3, -30, Ease.OUTCUBIC);
                key(a.leftArm.roll, 0, 0, Ease.LINEAR);
                key(a.leftArm.roll, 3, -28, Ease.OUTCUBIC);
                key(a.leftArm.bend, 0, 0, Ease.LINEAR);
                key(a.leftArm.bend, 3, 45 * Taijutsu.ARM_BEND, Ease.OUTCUBIC);
                // Y las piernas en la postura retadora (antes quedaban rectas y juntas)
                challengeStance(a, 3, -8);
            });
        }
        return swordGuard;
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
            // Taijutsu: el brazo libre equilibra el golpe (en las patadas, los dos brazos se abren)
            boolean rightFree = Taijutsu.free(a.rightArm);
            boolean leftFree = Taijutsu.free(a.leftArm);
            if (rightFree && !leftFree) {
                Taijutsu.coverChin(a.rightArm, 1, strike, STANCE_ARM_PITCH, -STANCE_ARM_YAW, GUARD_ELBOW);
            } else if (leftFree && !rightFree) {
                Taijutsu.coverChin(a.leftArm, -1, strike, STANCE_ARM_PITCH, STANCE_ARM_YAW, GUARD_ELBOW);
            } else if (rightFree && leftFree && WaterCombat.isKick(strike)) {
                Taijutsu.counter(a.rightArm, 1, strike, STANCE_ARM_PITCH, -STANCE_ARM_YAW, 0.8);
                Taijutsu.counter(a.leftArm, -1, strike, STANCE_ARM_PITCH, STANCE_ARM_YAW, 0.8);
            }
            // Y los codos: el que golpea se recoge y se estira (o se dobla en ganchos y codazos); el libre se abre algo
            // (el que cubre la barbilla ya lleva el suyo: coverChin)
            if (!rightFree || leftFree) {
                Taijutsu.elbows(a.rightArm, strike, !rightFree, GUARD_ELBOW);
            }
            if (!leftFree || rightFree) {
                Taijutsu.elbows(a.leftArm, strike, !leftFree, GUARD_ELBOW);
            }
            Taijutsu.hipsFirst(a.body, strike);
            if (strike == Strike.RISING_KICK) {
                Taijutsu.kickKnees(a.rightLeg, a.leftLeg, strike);
            }
            // Más expresivo: más recorrido de brazos y torso (ver Expressive)
            Expressive.swing(a.rightArm, STANCE_ARM_PITCH, -STANCE_ARM_YAW, Expressive.ARM_SWING);
            Expressive.swing(a.leftArm, STANCE_ARM_PITCH, STANCE_ARM_YAW, Expressive.ARM_SWING);
            Expressive.twist(a.body, Expressive.BODY_TWIST);
            // Y el cuerpo entero acompaña al golpe (cabeza, pies, cadera, inclinación y paso)
            BodyMotion.apply(a, strike, BodyMotion.specOf(combo, step), 1.0);
            // El brazo que golpea se estira y engorda en el impacto (squash & stretch, ver LimbStretch) y llega más lejos con el
            // hombro por delante
            punchStretch(a, strike);
            Expressive.reach(a.rightArm, strike, Expressive.SHOULDER_FORWARD, LimbStretch.ARM_LENGTH);
            Expressive.reach(a.leftArm, strike, Expressive.SHOULDER_FORWARD, LimbStretch.ARM_LENGTH);
            stance(a, strike.length, Ease.INOUTSINE);
        });
    }

    // Estira y engorda cada brazo que llega a extenderse hacia el golpe: el que tiene el pitch muy adelantado (o arriba, en el
    // uppercut) justo en un impacto
    private static void punchStretch(AnimationBuilder a, Strike strike) {
        if (reachesAtImpact(a.rightArm, strike)) {
            LimbStretch.apply(a.rightArm, strike, LimbStretch.ARM_LENGTH, -LimbStretch.OUT);
        }
        if (reachesAtImpact(a.leftArm, strike)) {
            LimbStretch.apply(a.leftArm, strike, LimbStretch.ARM_LENGTH, LimbStretch.OUT);
        }
    }

    private static boolean reachesAtImpact(dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection arm, Strike strike) {
        if (!arm.pitch.isEnabled()) {
            return false;
        }
        for (dev.kosmx.playerAnim.core.data.KeyframeAnimation.KeyFrame frame : arm.pitch.getKeyFrames()) {
            // (Player Animator guarda los ángulos en radianes: antes se comparaba con -80 directamente y nunca se cumplía, así
            // que el estirón no salía nunca)
            if (Math.toDegrees(frame.value) <= -80.0) {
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
        key(a.rightArm.bend, tick, GUARD_ELBOW * Taijutsu.ARM_BEND, ease);
        key(a.leftArm.bend, tick, GUARD_ELBOW * Taijutsu.ARM_BEND, ease);
        key(a.body.pitch, tick, STANCE_LEAN, ease);
        key(a.body.yaw, tick, 0, ease);
    }

    // ---- El martillazo con el pie en picado (PlungeController, a mano): el pie derecho se estira y cae como un martillo
    public static final int FOOT_PLUNGE_LAND_LENGTH = 10;
    // LA VOLTERETA DEL ARCO EN EL AIRE: al disparar en el aire, el retroceso le da la vuelta hacia atrás. Echa los brazos arriba, se hace
    // una bola (rodillas al pecho y codos doblados, con el arco recogido), da la vuelta entera y se abre con las piernas por delante para
    // caer de pie (enlaza con el aterrizaje de Comfy's Movements). Como el mortal de pared, el cuerpo va de -360 a 0 (hacia atrás)
    public static final int AIR_BOW_FLIP_LENGTH = 13;
    private static KeyframeAnimation airBowFlip;

    public static KeyframeAnimation airBowFlip() {
        if (airBowFlip == null) {
            int end = AIR_BOW_FLIP_LENGTH;
            airBowFlip = build("air_bow_flip", end, false, a -> {
                key(a.body.pitch, 0, -360, Ease.LINEAR);
                key(a.body.pitch, 2, -338, Ease.OUTQUAD);
                key(a.body.pitch, 7, -180, Ease.LINEAR);
                key(a.body.pitch, 11, -28, Ease.OUTQUAD);
                key(a.body.pitch, end, 0, Ease.INOUTSINE);
                // (a mitad, boca abajo, se sube un poco: si no, la cabeza bajaría hasta el suelo)
                key(a.body.y, 0, 0, Ease.LINEAR);
                key(a.body.y, 7, 0.25, Ease.INOUTSINE);
                key(a.body.y, end, 0, Ease.INOUTSINE);
                for (var arm : new KeyframeAnimation.StateCollection[] { a.rightArm, a.leftArm }) {
                    boolean right = arm == a.rightArm;
                    // Del disparo (brazos al frente) a arriba, luego recogidos con el codo doblado y al final abiertos para equilibrarse
                    key(arm.pitch, 0, -90, Ease.LINEAR);
                    key(arm.pitch, 2, -160, Ease.OUTQUAD);
                    key(arm.pitch, 4, -55, Ease.INOUTSINE);
                    key(arm.pitch, 9, -55, Ease.LINEAR);
                    key(arm.pitch, end, -10, Ease.INOUTSINE);
                    key(arm.roll, 0, 0, Ease.LINEAR);
                    key(arm.roll, 4, right ? 12 : -12, Ease.INOUTSINE);
                    key(arm.roll, 9, right ? 12 : -12, Ease.LINEAR);
                    key(arm.roll, end, right ? 35 : -35, Ease.OUTQUAD);
                    key(arm.bend, 0, 0, Ease.LINEAR);
                    key(arm.bend, 4, 75, Ease.INOUTSINE);
                    key(arm.bend, 9, 75, Ease.LINEAR);
                    key(arm.bend, end, 15, Ease.INOUTSINE);
                }
                for (var leg : new KeyframeAnimation.StateCollection[] { a.rightLeg, a.leftLeg }) {
                    // Rodillas al pecho (bola) y, al salir de la vuelta, las piernas por delante, algo dobladas, listas para caer
                    key(leg.pitch, 0, 0, Ease.LINEAR);
                    key(leg.pitch, 2, -25, Ease.OUTQUAD);
                    key(leg.pitch, 4, -95, Ease.INOUTSINE);
                    key(leg.pitch, 9, -95, Ease.LINEAR);
                    key(leg.pitch, end, -15, Ease.INOUTSINE);
                    key(leg.bend, 0, 0, Ease.LINEAR);
                    key(leg.bend, 2, 25, Ease.OUTQUAD);
                    key(leg.bend, 4, 115, Ease.INOUTSINE);
                    key(leg.bend, 9, 115, Ease.LINEAR);
                    key(leg.bend, end, 25, Ease.INOUTSINE);
                }
            });
        }
        return airBowFlip;
    }

    private static KeyframeAnimation footPlungeAir;
    private static KeyframeAnimation footPlungeLand;

    // En el aire: se echa algo atrás, sube la pierna derecha estirada hacia delante y la deja caer apuntando al suelo, con los
    // brazos abiertos para el equilibrio. Se mantiene hasta llegar abajo
    public static KeyframeAnimation footPlungeAir() {
        if (footPlungeAir == null) {
            footPlungeAir = build("foot_plunge_air", 4, true, a -> {
                key(a.body.pitch, 0, 0, Ease.LINEAR);
                key(a.body.pitch, 1, 14, Ease.OUTQUAD);
                key(a.body.pitch, 4, -10, Ease.INCUBIC);
                // la pierna: arriba y estirada (-95) y de golpe hacia abajo (pierna casi vertical, algo adelantada)
                key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
                key(a.rightLeg.pitch, 1, -100, Ease.OUTQUAD);
                key(a.rightLeg.pitch, 4, -22, Ease.INCUBIC);
                key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
                key(a.leftLeg.pitch, 4, 18, Ease.OUTQUAD);
                key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
                key(a.rightArm.pitch, 4, -30, Ease.OUTQUAD);
                key(a.rightArm.roll, 0, 0, Ease.LINEAR);
                key(a.rightArm.roll, 4, 55, Ease.OUTQUAD);
                key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
                key(a.leftArm.pitch, 4, -30, Ease.OUTQUAD);
                key(a.leftArm.roll, 0, 0, Ease.LINEAR);
                key(a.leftArm.roll, 4, -55, Ease.OUTQUAD);
            });
        }
        return footPlungeAir;
    }

    // Al llegar abajo: el pie se clava en el suelo, la rodilla de apoyo se dobla y se levanta
    public static KeyframeAnimation footPlungeLand() {
        if (footPlungeLand == null) {
            int end = FOOT_PLUNGE_LAND_LENGTH;
            footPlungeLand = build("foot_plunge_land", end, false, a -> {
                key(a.body.pitch, 0, -10, Ease.LINEAR);
                key(a.body.pitch, 1, -22, Ease.OUTCUBIC);
                key(a.body.pitch, 5, -22, Ease.LINEAR);
                key(a.body.pitch, end, 0, Ease.INOUTSINE);
                key(a.body.y, 0, 0, Ease.LINEAR);
                key(a.body.y, 1, -0.3, Ease.OUTCUBIC);
                key(a.body.y, 5, -0.3, Ease.LINEAR);
                key(a.body.y, end, 0, Ease.INOUTSINE);
                key(a.rightLeg.pitch, 0, -22, Ease.LINEAR);
                key(a.rightLeg.pitch, 1, 10, Ease.OUTCUBIC);
                key(a.rightLeg.pitch, 5, 10, Ease.LINEAR);
                key(a.rightLeg.pitch, end, 0, Ease.INOUTSINE);
                key(a.leftLeg.pitch, 0, 18, Ease.LINEAR);
                key(a.leftLeg.pitch, 1, -60, Ease.OUTCUBIC);
                key(a.leftLeg.pitch, 5, -60, Ease.LINEAR);
                key(a.leftLeg.pitch, end, 0, Ease.INOUTSINE);
                key(a.rightArm.pitch, 0, -30, Ease.LINEAR);
                key(a.rightArm.pitch, end, 0, Ease.INOUTSINE);
                key(a.rightArm.roll, 0, 55, Ease.LINEAR);
                key(a.rightArm.roll, end, 0, Ease.INOUTSINE);
                key(a.leftArm.pitch, 0, -30, Ease.LINEAR);
                key(a.leftArm.pitch, end, 0, Ease.INOUTSINE);
                key(a.leftArm.roll, 0, -55, Ease.LINEAR);
                key(a.leftArm.roll, end, 0, Ease.INOUTSINE);
            });
        }
        return footPlungeLand;
    }
}