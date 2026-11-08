package com.comfyghoster.comfyscombat.client;

import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.Map;

import com.comfyghoster.comfyscombat.SpinAction;

import dev.kosmx.playerAnim.core.data.AnimationFormat;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection.State;
import dev.kosmx.playerAnim.core.util.Ease;

// Las animaciones del giro, hechas con "fotogramas clave" (keyframes): en el tick X la pieza está girada Y grados, y Player
// Animator interpola entre ellos. Mismo sistema que Comfy's Movements. Solo existe en el cliente.
//
// Piezas:
// - body: el personaje ENTERO, girando alrededor de la cintura. pitch negativo = inclinarse adelante; yaw positivo = girar a
//   la izquierda. Al inclinarlo se inclinan también brazos y piernas: ángulo visto = ángulo de la pieza - body.pitch
// - rightArm/leftArm y rightLeg/leftLeg: pitch negativo = hacia delante; roll positivo en el brazo derecho = abrirlo hacia
//   fuera (en el izquierdo, negativo)
// Los grados están calculados a mano: si en el juego algo sale al revés, basta con cambiar el signo del número.
public final class SpinAnimations {
    private static final Map<SpinAction, KeyframeAnimation> ANIMATIONS = new EnumMap<>(SpinAction.class);
    // Variante de la carga mientras se anda (no viaja por la red: cada ordenador la elige viendo si el jugador se mueve)
    private static final KeyframeAnimation CHARGE_WALK;
    // Lo mismo para la patada giratoria del estilo ágil
    private static final KeyframeAnimation KICK_CHARGE_WALK;

    // Último valor puesto en cada eje mientras se construye una animación (para repetirlo al final en las que se mantienen).
    // Tiene que estar ANTES del bloque static de abajo, que ya lo usa
    private static final Map<State, Float> lastValues = new IdentityHashMap<>();

    // Pose de carga (la espada va en la mano derecha): se usa también como primer fotograma del giro para enlazar con ella.
    // Muy agachado (el cuerpo baja 0,25 bloques: la cintura queda a 0,45 del suelo). Sin rodillas, para que los pies no
    // atraviesen el suelo las piernas tienen que abrirse unos 53° (0,75 de pierna x cos 53° = 0,45). Con el cuerpo inclinado
    // 15° adelante (ángulo visto = pieza - body.pitch): pierna derecha 38 = 53° atrás, izquierda -68 = 53° delante
    private static final double CHARGE_BODY_PITCH = -15;
    private static final double CHARGE_BODY_YAW = -35;
    private static final double CHARGE_BODY_DROP = -0.25;
    private static final double CHARGE_RIGHT_ARM_PITCH = 20;
    private static final double CHARGE_RIGHT_ARM_ROLL = 75;
    private static final double CHARGE_LEFT_ARM_PITCH = -55;
    private static final double CHARGE_LEFT_ARM_ROLL = -30;
    private static final double CHARGE_RIGHT_LEG = 38;
    private static final double CHARGE_LEFT_LEG = -68;
    // Pierna derecha echada atrás al cargar la patada (grados; positivo = atrás)
    private static final double KICK_WIND_LEG = 40;

    static {
        // Cargando (estilo Link): muy agachado con las piernas bien abiertas (derecha atrás, izquierda delante), el torso
        // girado a la derecha, el brazo de la espada ESTIRADO hacia fuera y algo atrás, y el izquierdo delante en guardia.
        // Se mantiene mientras se carga
        ANIMATIONS.put(SpinAction.CHARGE_START, build("charge", 5, true, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 5, CHARGE_BODY_PITCH, Ease.OUTCUBIC);
            key(a.body.yaw, 0, 0, Ease.LINEAR);
            key(a.body.yaw, 5, CHARGE_BODY_YAW, Ease.OUTCUBIC);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 5, CHARGE_BODY_DROP, Ease.OUTCUBIC);
            key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
            key(a.rightArm.pitch, 5, CHARGE_RIGHT_ARM_PITCH, Ease.OUTCUBIC);
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 5, CHARGE_RIGHT_ARM_ROLL, Ease.OUTCUBIC);
            key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
            key(a.leftArm.pitch, 5, CHARGE_LEFT_ARM_PITCH, Ease.OUTCUBIC);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 5, CHARGE_LEFT_ARM_ROLL, Ease.OUTCUBIC);
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 5, CHARGE_RIGHT_LEG, Ease.OUTCUBIC);
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 5, CHARGE_LEFT_LEG, Ease.OUTCUBIC);
        }));

        // Cargando mientras anda: el mismo tronco y los mismos brazos (espada estirada, guardia), pero las piernas libres para
        // que se vean los pasitos de andar (cortos, porque cargando se anda despacio). Se agacha menos y se inclina menos: con
        // las piernas rectas, bajar más haría que los pies atravesaran el suelo
        CHARGE_WALK = build("charge_walk", 5, true, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 5, -8, Ease.OUTCUBIC);
            key(a.body.yaw, 0, 0, Ease.LINEAR);
            key(a.body.yaw, 5, -25, Ease.OUTCUBIC);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 5, -0.06, Ease.OUTCUBIC);
            key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
            key(a.rightArm.pitch, 5, CHARGE_RIGHT_ARM_PITCH, Ease.OUTCUBIC);
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 5, CHARGE_RIGHT_ARM_ROLL, Ease.OUTCUBIC);
            key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
            key(a.leftArm.pitch, 5, CHARGE_LEFT_ARM_PITCH, Ease.OUTCUBIC);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 5, CHARGE_LEFT_ARM_ROLL, Ease.OUTCUBIC);
        });

        // ---- Patada giratoria (estilo ágil): sin espada, de pie sobre la pierna izquierda con la derecha echada atrás como un
        // muelle, el torso girado a la derecha y los dos brazos en guardia. Al soltar gira entera con la pierna derecha
        // estirada hacia fuera (casi horizontal) y los brazos abiertos. Signos a mano, SIN verificar
        ANIMATIONS.put(SpinAction.KICK_CHARGE_START, build("kick_charge", 5, true, a -> {
            kickChargeTorso(a);
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 5, KICK_WIND_LEG, Ease.OUTCUBIC);
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 5, -8, Ease.OUTCUBIC);
        }));
        // Cargando andando: el mismo tronco con las piernas libres para los pasitos
        KICK_CHARGE_WALK = build("kick_charge_walk", 5, true, SpinAnimations::kickChargeTorso);
        ANIMATIONS.put(SpinAction.KICK_SPIN, kickSpin("kick_spin", 1, 10));
        ANIMATIONS.put(SpinAction.KICK_GREAT_SPIN, kickSpin("kick_great_spin", 2, 16));

        // Giro: una vuelta completa hacia la izquierda con el brazo de la espada estirado hacia fuera, casi horizontal
        ANIMATIONS.put(SpinAction.SPIN, spin("spin", 1, 10));
        // Gran giro: dos vueltas, algo más largo
        ANIMATIONS.put(SpinAction.GREAT_SPIN, spin("great_spin", 2, 16));
    }

    private SpinAnimations() {
    }

    public static KeyframeAnimation get(SpinAction action) {
        return ANIMATIONS.get(action);
    }

    public static KeyframeAnimation chargeWalk() {
        return CHARGE_WALK;
    }

    public static KeyframeAnimation kickChargeWalk() {
        return KICK_CHARGE_WALK;
    }

    // Torso y brazos de la carga de la patada (los usan la pose quieta y la de andar)
    private static void kickChargeTorso(KeyframeAnimation.AnimationBuilder a) {
        key(a.body.pitch, 0, 0, Ease.LINEAR);
        key(a.body.pitch, 5, 4, Ease.OUTCUBIC);
        key(a.body.yaw, 0, 0, Ease.LINEAR);
        key(a.body.yaw, 5, CHARGE_BODY_YAW, Ease.OUTCUBIC);
        key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
        key(a.rightArm.pitch, 5, -50, Ease.OUTCUBIC);
        key(a.rightArm.roll, 0, 0, Ease.LINEAR);
        key(a.rightArm.roll, 5, 25, Ease.OUTCUBIC);
        key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
        key(a.leftArm.pitch, 5, -50, Ease.OUTCUBIC);
        key(a.leftArm.roll, 0, 0, Ease.LINEAR);
        key(a.leftArm.roll, 5, -25, Ease.OUTCUBIC);
    }

    // Patada giratoria: "turns" vueltas hacia la izquierda desde la pose de carga, con la pierna derecha estirada hacia fuera
    private static KeyframeAnimation kickSpin(String name, int turns, int length) {
        int spinEnd = length - 2;
        return build(name, length, false, a -> {
            key(a.body.yaw, 0, -360 * turns + CHARGE_BODY_YAW, Ease.LINEAR);
            key(a.body.yaw, spinEnd, 0, Ease.OUTQUAD);
            key(a.body.pitch, 0, 4, Ease.LINEAR);
            key(a.body.pitch, 2, 10, Ease.OUTQUAD);
            key(a.body.pitch, length, 0, Ease.INOUTSINE);
            // La pierna derecha sale casi horizontal y se queda estirada; la otra aguanta el cuerpo
            key(a.rightLeg.pitch, 0, KICK_WIND_LEG, Ease.LINEAR);
            key(a.rightLeg.pitch, 2, -85, Ease.OUTQUAD);
            key(a.rightLeg.pitch, spinEnd, -85, Ease.LINEAR);
            key(a.rightLeg.pitch, length, 0, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 0, -8, Ease.LINEAR);
            key(a.leftLeg.pitch, 2, 0, Ease.OUTQUAD);
            key(a.leftLeg.pitch, length, 0, Ease.INOUTSINE);
            // Brazos abiertos para el equilibrio
            key(a.rightArm.pitch, 0, -50, Ease.LINEAR);
            key(a.rightArm.pitch, 2, -5, Ease.OUTQUAD);
            key(a.rightArm.pitch, length, 0, Ease.INOUTSINE);
            key(a.rightArm.roll, 0, 25, Ease.LINEAR);
            key(a.rightArm.roll, 2, 85, Ease.OUTQUAD);
            key(a.rightArm.roll, spinEnd, 85, Ease.LINEAR);
            key(a.rightArm.roll, length, 0, Ease.INOUTSINE);
            key(a.leftArm.pitch, 0, -50, Ease.LINEAR);
            key(a.leftArm.pitch, 2, -5, Ease.OUTQUAD);
            key(a.leftArm.pitch, length, 0, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, -25, Ease.LINEAR);
            key(a.leftArm.roll, 2, -85, Ease.OUTQUAD);
            key(a.leftArm.roll, spinEnd, -85, Ease.LINEAR);
            key(a.leftArm.roll, length, 0, Ease.INOUTSINE);
        });
    }

    public static int lengthTicks(SpinAction action) {
        KeyframeAnimation animation = ANIMATIONS.get(action);
        return animation == null ? 0 : animation.endTick;
    }

    // turns = vueltas. El giro va de -360 (o -720) a 0 para terminar en 0: así, al fundirse con la pose normal, no "desgira".
    // Empieza en la pose de carga para enlazar con ella
    private static KeyframeAnimation spin(String name, int turns, int length) {
        int spinEnd = length - 2;
        return build(name, length, false, a -> {
            key(a.body.yaw, 0, -360 * turns + CHARGE_BODY_YAW, Ease.LINEAR);
            key(a.body.yaw, spinEnd, 0, Ease.OUTQUAD);
            key(a.body.pitch, 0, CHARGE_BODY_PITCH, Ease.LINEAR);
            key(a.body.pitch, 2, -5, Ease.OUTQUAD);
            key(a.body.pitch, length, 0, Ease.INOUTSINE);
            // Gira aún agachado y se levanta al terminar
            key(a.body.y, 0, CHARGE_BODY_DROP, Ease.LINEAR);
            key(a.body.y, spinEnd, -0.15, Ease.LINEAR);
            key(a.body.y, length, 0, Ease.INOUTSINE);
            // El brazo de la espada sale hacia fuera y se queda estirado mientras gira
            key(a.rightArm.pitch, 0, CHARGE_RIGHT_ARM_PITCH, Ease.LINEAR);
            key(a.rightArm.pitch, 2, -10, Ease.OUTQUAD);
            key(a.rightArm.pitch, spinEnd, -10, Ease.LINEAR);
            key(a.rightArm.pitch, length, 0, Ease.INOUTSINE);
            key(a.rightArm.roll, 0, CHARGE_RIGHT_ARM_ROLL, Ease.LINEAR);
            key(a.rightArm.roll, 2, 85, Ease.OUTQUAD);
            key(a.rightArm.roll, spinEnd, 85, Ease.LINEAR);
            key(a.rightArm.roll, length, 0, Ease.INOUTSINE);
            // El otro brazo, recogido
            key(a.leftArm.pitch, 0, CHARGE_LEFT_ARM_PITCH, Ease.LINEAR);
            key(a.leftArm.pitch, 2, -20, Ease.OUTQUAD);
            key(a.leftArm.pitch, length, 0, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, CHARGE_LEFT_ARM_ROLL, Ease.LINEAR);
            key(a.leftArm.roll, 2, -35, Ease.OUTQUAD);
            key(a.leftArm.roll, length, 0, Ease.INOUTSINE);
            // Las piernas se cierran un poco a medida que se levanta (con el cuerpo a -0,15 la cintura queda a 0,55: hacen
            // falta ~43° abiertas; el cuerpo ya casi no está inclinado, así que el ángulo de la pieza es casi el visto)
            key(a.rightLeg.pitch, 0, CHARGE_RIGHT_LEG, Ease.LINEAR);
            key(a.rightLeg.pitch, spinEnd, 42, Ease.LINEAR);
            key(a.rightLeg.pitch, length, 0, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 0, CHARGE_LEFT_LEG, Ease.LINEAR);
            key(a.leftLeg.pitch, spinEnd, -44, Ease.LINEAR);
            key(a.leftLeg.pitch, length, 0, Ease.INOUTSINE);
        });
    }

    // (También lo usan las animaciones del combate a mano, FistAnimations)
    interface Pose {
        void define(KeyframeAnimation.AnimationBuilder builder);
    }

    // hold = la última pose se queda fija (en bucle) hasta que SpinAnimator corte la animación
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

    // Una animación que se repite sin parar (la postura de combate). Los fotogramas del tick 0 y del tick "lengthTicks" deben
    // ser iguales para que el bucle no dé saltos
    static KeyframeAnimation buildLoop(String name, int lengthTicks, Pose pose) {
        KeyframeAnimation.AnimationBuilder builder = new KeyframeAnimation.AnimationBuilder(AnimationFormat.UNKNOWN);
        builder.setName(name);
        builder.setAuthor("ComfyGhoster");
        lastValues.clear();
        pose.define(builder);
        builder.beginTick = 0;
        builder.endTick = lengthTicks;
        builder.stopTick = lengthTicks;
        builder.isLooped = true;
        builder.returnTick = 0;
        lastValues.clear();
        return builder.build();
    }

    // Añade un fotograma: "en el tick X, el ángulo vale Y grados". Activa el eje la primera vez
    static void key(State axis, int tick, double degrees, Ease ease) {
        axis.setEnabled(true);
        axis.addKeyFrame(tick, (float) degrees, ease, 0, true);
        lastValues.put(axis, (float) degrees);
    }
}
