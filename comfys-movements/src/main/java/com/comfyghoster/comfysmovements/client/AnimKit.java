package com.comfyghoster.comfysmovements.client;

import java.util.IdentityHashMap;
import java.util.Map;

import dev.kosmx.playerAnim.core.data.AnimationFormat;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection.State;
import dev.kosmx.playerAnim.core.util.Ease;

// LAS HERRAMIENTAS para construir animaciones de movimientos (las usan DashDodgeAnimations, JumpAnimations, WallAnimations y
// ObstacleAnimations): build/loop/early crean una animación; key añade un fotograma; arms, legs, knees y elbows mueven las dos
// piezas a la vez; runCycle es una zancada en bucle y diveRoll la voltereta en plancha. Ver la nota de piezas y signos en
// MoveAnimations
final class AnimKit {
    // Último valor puesto en cada eje mientras se construye una animación (para repetirlo al final en las que se mantienen)
    private static final Map<State, Float> lastValues = new IdentityHashMap<>();

    private AnimKit() {
    }

    // La voltereta en plancha (esquive hacia delante y, girada, los de los lados). Ver DODGE_FORWARD
    static void diveRoll(KeyframeAnimation.AnimationBuilder a) {
        {
            key(a.body.pitch, 0, 360, Ease.LINEAR);
            key(a.body.pitch, 2, 320, Ease.OUTQUAD);
            key(a.body.pitch, 4, 280, Ease.LINEAR);
            key(a.body.pitch, 6, 225, Ease.LINEAR);
            key(a.body.pitch, 8, 170, Ease.LINEAR);
            key(a.body.pitch, 10, 90, Ease.LINEAR);
            key(a.body.pitch, 12, 20, Ease.OUTQUAD);
            key(a.body.pitch, 14, 5, Ease.LINEAR);
            key(a.body.pitch, 16, 0, Ease.INOUTSINE);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 2, 0.05, Ease.OUTQUAD);
            key(a.body.y, 4, 0.2, Ease.INOUTSINE);
            key(a.body.y, 6, 0.4, Ease.INOUTSINE);
            key(a.body.y, 8, 0.47, Ease.LINEAR);
            key(a.body.y, 10, -0.45, Ease.INOUTSINE);
            key(a.body.y, 12, -0.2, Ease.INOUTSINE);
            key(a.body.y, 14, -0.05, Ease.INOUTSINE);
            key(a.body.y, 16, 0, Ease.INOUTSINE);
            // Brazos: al frente para tirarse (2-4), apuntando al suelo al apoyar las manos (6), encogidos al rodar (8-10)
            arms(a, 0, 0, 0);
            arms(a, 2, -135, 12);
            arms(a, 4, -180, 10);
            arms(a, 6, -155, 14);
            arms(a, 8, -60, 18);
            arms(a, 10, -60, 18);
            arms(a, 12, -35, 12);
            arms(a, 14, -15, 5);
            arms(a, 16, 0, 0);
            // Piernas: la derecha empuja atrás al tirarse, las dos en línea con el cuerpo en plancha, encogidas al rodar y
            // con los pies por delante al incorporarse (se ven 45° al frente: a esa altura de cadera, apoyadas en el suelo)
            legs(a, 0, 0, 0);
            legs(a, 2, -15, -50);
            legs(a, 4, 0, 0);
            legs(a, 6, -30, -30);
            legs(a, 8, -90, -90);
            legs(a, 10, -90, -90);
            legs(a, 12, -25, -20);
            legs(a, 14, -10, -8);
            legs(a, 16, 0, 0);
        }
    }

    // side = 1 hacia la izquierda, -1 hacia la derecha: la voltereta en plancha con el cuerpo girado hacia ese lado (yaw
    // positivo = a la izquierda)
    static void sideDiveRoll(KeyframeAnimation.AnimationBuilder a, int side) {
        diveRoll(a);
        key(a.body.yaw, 0, 0, Ease.LINEAR);
        key(a.body.yaw, 2, 90 * side, Ease.OUTQUAD);
        key(a.body.yaw, 11, 90 * side, Ease.LINEAR);
        key(a.body.yaw, 16, 0, Ease.INOUTSINE);
    }

    // Una zancada completa en bucle desde "start", que dura "cycle" ticks: a mitad, piernas y brazos se intercambian.
    // legFront/legBack y armFront/armBack son los pitch de cada extremo; el brazo derecho va con la pierna izquierda
    static void runCycle(KeyframeAnimation.AnimationBuilder a, int start, int cycle, double legFront, double legBack,
            double armFront, double armBack) {
        int middle = start + cycle / 2;
        int end = start + cycle;
        key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
        key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
        key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
        key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
        for (int tick : new int[] { start, middle, end }) {
            boolean first = tick != middle;
            key(a.rightLeg.pitch, tick, first ? legFront : legBack, Ease.INOUTSINE);
            key(a.leftLeg.pitch, tick, first ? legBack : legFront, Ease.INOUTSINE);
            key(a.rightArm.pitch, tick, first ? armBack : armFront, Ease.INOUTSINE);
            key(a.leftArm.pitch, tick, first ? armFront : armBack, Ease.INOUTSINE);
        }
    }

    // Animación con una entrada de "intro" ticks y después un ciclo de "cycle" ticks que se repite hasta que MoveAnimator la
    // corte. Los fotogramas del principio y del final del ciclo tienen que ser iguales para que el bucle no dé saltos
    static KeyframeAnimation loop(String name, int intro, int cycle, Pose pose) {
        KeyframeAnimation.AnimationBuilder builder = new KeyframeAnimation.AnimationBuilder(AnimationFormat.UNKNOWN);
        builder.setName(name);
        builder.setAuthor("ComfyGhoster");
        lastValues.clear();
        pose.define(builder);
        lastValues.clear();
        builder.beginTick = 0;
        builder.endTick = intro + cycle;
        builder.stopTick = intro + cycle;
        builder.isLooped = true;
        builder.returnTick = intro;
        return builder.build();
    }

    // Los dos brazos a la vez, con el mismo pitch; "spread" los abre hacia fuera (grados) para que no se vean como uno solo
    static void arms(KeyframeAnimation.AnimationBuilder a, int tick, double pitch, double spread) {
        key(a.rightArm.pitch, tick, pitch, Ease.INOUTSINE);
        key(a.leftArm.pitch, tick, pitch, Ease.INOUTSINE);
        key(a.rightArm.roll, tick, spread, Ease.INOUTSINE);
        key(a.leftArm.roll, tick, -spread, Ease.INOUTSINE);
    }

    static void legs(KeyframeAnimation.AnimationBuilder a, int tick, double rightPitch, double leftPitch) {
        key(a.rightLeg.pitch, tick, rightPitch, Ease.INOUTSINE);
        key(a.leftLeg.pitch, tick, leftPitch, Ease.INOUTSINE);
    }

    // Las RODILLAS dobladas (grados, positivo = la espinilla hacia atrás; con bendy-lib, que trae Emotecraft: sin ella no se doblan)
    static void knees(KeyframeAnimation.AnimationBuilder a, int tick, double right, double left) {
        key(a.rightLeg.bend, tick, right, Ease.INOUTSINE);
        key(a.leftLeg.bend, tick, left, Ease.INOUTSINE);
    }

    // Los CODOS doblados (grados en positivo; en los brazos el doblez natural va con el signo contrario que en las rodillas)
    static void elbows(KeyframeAnimation.AnimationBuilder a, int tick, double right, double left) {
        key(a.rightArm.bend, tick, -right, Ease.INOUTSINE);
        key(a.leftArm.bend, tick, -left, Ease.INOUTSINE);
    }

    interface Pose {
        void define(KeyframeAnimation.AnimationBuilder builder);
    }

    // ATERRIZAJE ANTICIPADO: cuantos ticks antes de tocar el suelo empieza a prepararse (ver JumpController). La animación "temprana" es la
    // preparación (de 0 a PREP_TICKS: las piernas se adelantan y las rodillas suben para recibir el suelo, los brazos empiezan a bajar
    // desde la V) y, a partir de PREP_TICKS, el mismo aterrizaje de siempre: así el impacto es la continuación del movimiento, sin saltos
    static final int PREP_TICKS = 4;
    // Lo que se desplazan los fotogramas que se añaden (para construir el aterrizaje detrás de la preparación)
    static int shift;

    static KeyframeAnimation early(String name, int landTicks, Pose landing) {
        return build(name, landTicks + PREP_TICKS, false, a -> {
            // La pose de partida (la de caer: brazos abiertos en V, piernas algo recogidas). El fundido de entrada viene desde la pose real
            key(a.body.pitch, 0, 4, Ease.LINEAR);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.rightArm.pitch, 0, -16, Ease.INOUTSINE);
            key(a.leftArm.pitch, 0, -16, Ease.INOUTSINE);
            key(a.rightArm.roll, 0, 44, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, -44, Ease.INOUTSINE);
            legs(a, 0, -14, 4);
            knees(a, 0, 26, 22);
            elbows(a, 0, 22, 22);
            // A mitad de la preparación: las piernas van a buscar el suelo (algo adelante) y las rodillas se recogen un poco más
            key(a.body.pitch, PREP_TICKS / 2, 2, Ease.INOUTSINE);
            legs(a, PREP_TICKS / 2, -20, -6);
            knees(a, PREP_TICKS / 2, 34, 30);
            // Y el aterrizaje, desplazado: su fotograma 0 (la pose justo antes del golpe) cae en PREP_TICKS
            shift = PREP_TICKS;
            try {
                landing.define(a);
            } finally {
                shift = 0;
            }
        });
    }

    // hold = la última pose se queda fija (en bucle) hasta que MoveAnimator corte la animación al aterrizar
    static KeyframeAnimation build(String name, int lengthTicks, boolean hold, Pose pose) {
        KeyframeAnimation.AnimationBuilder builder = new KeyframeAnimation.AnimationBuilder(AnimationFormat.UNKNOWN);
        builder.setName(name);
        builder.setAuthor("ComfyGhoster");
        lastValues.clear();
        pose.define(builder);
        builder.beginTick = 0;
        if (hold) {
            // Un último fotograma igual al anterior y un bucle entre los dos: la pose se queda quieta
            for (Map.Entry<State, Float> entry : lastValues.entrySet()) {
                entry.getKey().addKeyFrame(lengthTicks + 1, entry.getValue(), Ease.LINEAR, 0, true);
            }
            builder.endTick = lengthTicks + 1;
            builder.stopTick = lengthTicks + 1;
            builder.isLooped = true;
            builder.returnTick = lengthTicks;
        } else {
            builder.endTick = lengthTicks;
            builder.stopTick = lengthTicks;
        }
        lastValues.clear();
        return builder.build();
    }

    // Añade un fotograma: "en el tick X, el ángulo vale Y grados". Activa el eje la primera vez
    // (los ejes sin fotogramas siguen con la pose normal del juego)
    static void key(State axis, int tick, double degrees, Ease ease) {
        axis.setEnabled(true);
        axis.addKeyFrame(tick + shift, (float) degrees, ease, 0, true);
        lastValues.put(axis, (float) degrees);
    }
}
