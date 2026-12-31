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
    // Y mientras se corre: inclinado hacia delante, la espada arrastrada atrás
    private static final KeyframeAnimation CHARGE_RUN;
    // Lo mismo para la patada giratoria del estilo ágil
    private static final KeyframeAnimation KICK_CHARGE_WALK;

    // Último valor puesto en cada eje mientras se construye una animación (para repetirlo al final en las que se mantienen).
    // Tiene que estar ANTES del bloque static de abajo, que ya lo usa
    private static final Map<State, Float> lastValues = new IdentityHashMap<>();

    // Pose de carga (la espada va en la mano derecha): se usa también como primer fotograma del giro para enlazar con ella.
    // Muy agachado (el cuerpo baja 0,25 bloques: la cintura queda a 0,45 del suelo). Sin rodillas, para que los pies no
    // atraviesen el suelo las piernas tienen que abrirse unos 53° (0,75 de pierna x cos 53° = 0,45). Con el cuerpo inclinado
    // 15° adelante (ángulo visto = pieza - body.pitch): pierna derecha 38 = 53° atrás, izquierda -68 = 53° delante
    static final double CHARGE_BODY_PITCH = -15;
    static final double CHARGE_BODY_YAW = -35;
    static final double CHARGE_BODY_DROP = -0.25;
    static final double CHARGE_RIGHT_ARM_PITCH = 20;
    static final double CHARGE_RIGHT_ARM_ROLL = 75;
    static final double CHARGE_LEFT_ARM_PITCH = -55;
    static final double CHARGE_LEFT_ARM_ROLL = -30;
    static final double CHARGE_RIGHT_LEG = 38;
    static final double CHARGE_LEFT_LEG = -68;
    // Pose de carga corriendo (y primer fotograma del tajazo a la carrera)
    private static final double RUN_BODY_PITCH = -16;
    private static final double RUN_BODY_YAW = -24;
    private static final double RUN_BODY_DROP = -0.06;
    private static final double RUN_RIGHT_ARM_PITCH = 48;
    private static final double RUN_RIGHT_ARM_ROLL = 42;
    private static final double RUN_LEFT_ARM_PITCH = -48;
    // Pierna derecha echada atrás al cargar la patada (grados; positivo = atrás)
    private static final double KICK_WIND_LEG = 40;
    // Cargando el hachazo: cuerpo echado algo atrás (pitch positivo), torso girado a la derecha, algo agachado; los dos brazos casi
    // rectos hacia arriba (pitch -180 = vertical) y juntos (el derecho cerrado hacia dentro, el izquierdo también) agarrando el hacha
    private static final double AXE_CHARGE_BODY_PITCH = 10;
    private static final double AXE_CHARGE_BODY_YAW = -18;
    private static final double AXE_CHARGE_BODY_DROP = -0.12;
    private static final double AXE_CHARGE_RIGHT_ARM_PITCH = -165;
    private static final double AXE_CHARGE_RIGHT_ARM_ROLL = 18;
    private static final double AXE_CHARGE_LEFT_ARM_PITCH = -62;
    private static final double AXE_CHARGE_LEFT_ARM_ROLL = -26;
    private static final double AXE_CHARGE_RIGHT_LEG = 32;
    private static final double AXE_CHARGE_LEFT_LEG = -28;
    // Variante de la carga del hachazo mientras se anda
    private static final KeyframeAnimation AXE_CHARGE_WALK;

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

        // Cargando mientras CORRE: el cuerpo echado hacia delante, la espada estirada atrás y abajo, a la cola del cuerpo, y el otro brazo
        // doblado delante. Las piernas, libres: se ve la carrera
        CHARGE_RUN = build("charge_run", 5, true, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 5, RUN_BODY_PITCH, Ease.OUTCUBIC);
            key(a.body.yaw, 0, 0, Ease.LINEAR);
            key(a.body.yaw, 5, RUN_BODY_YAW, Ease.OUTCUBIC);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 5, RUN_BODY_DROP, Ease.OUTCUBIC);
            key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
            key(a.rightArm.pitch, 5, RUN_RIGHT_ARM_PITCH, Ease.OUTCUBIC);
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 5, RUN_RIGHT_ARM_ROLL, Ease.OUTCUBIC);
            key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
            key(a.leftArm.pitch, 5, RUN_LEFT_ARM_PITCH, Ease.OUTCUBIC);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 5, -18, Ease.OUTCUBIC);
            key(a.leftArm.bend, 0, 0, Ease.LINEAR);
            key(a.leftArm.bend, 5, 55 * Taijutsu.ARM_BEND, Ease.OUTCUBIC);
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
        // Apuntando hacia arriba: carga agachada (pies como al agacharse) con los brazos abiertos hacia fuera y abajo en diagonal; y
        // al soltar, sale disparada hacia arriba como un trompo (las dos piernas pegadas y estiradas, brazos abiertos en V)
        ANIMATIONS.put(SpinAction.KICK_CHARGE_UP, build("kick_charge_up", 5, true, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 5, 6, Ease.OUTCUBIC);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 5, -0.25, Ease.OUTCUBIC);
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 5, -30, Ease.OUTCUBIC);
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 5, -30, Ease.OUTCUBIC);
            key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
            key(a.rightArm.pitch, 5, 15, Ease.OUTCUBIC);
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 5, 55, Ease.OUTCUBIC);
            key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
            key(a.leftArm.pitch, 5, 15, Ease.OUTCUBIC);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 5, -55, Ease.OUTCUBIC);
        }));
        ANIMATIONS.put(SpinAction.KICK_SPIN_UP, topSpin("kick_spin_up", 1, 14));
        ANIMATIONS.put(SpinAction.KICK_GREAT_SPIN_UP, topSpin("kick_great_spin_up", 2, 20));

        // ---- HACHAZO cargado (con hacha): el hacha a DOS MANOS (los brazos se cierran hacia el centro, las manos juntas en el mango) por encima de la cabeza y algo atrás, el cuerpo echado un poco hacia
        // atrás como tensando un arco, piernas abiertas (derecha atrás, izquierda delante). Al soltar: un último tirón atrás y abajo con
        // TODO el cuerpo, inclinándose mucho, agachándose y con un paso largo de la pierna izquierda; el hacha acaba casi en el suelo
        ANIMATIONS.put(SpinAction.AXE_CHARGE_START, build("axe_charge", 6, true, a -> {
            axeChargeTorso(a, AXE_CHARGE_BODY_PITCH, AXE_CHARGE_BODY_YAW, AXE_CHARGE_BODY_DROP);
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 6, AXE_CHARGE_RIGHT_LEG, Ease.OUTCUBIC);
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 6, AXE_CHARGE_LEFT_LEG, Ease.OUTCUBIC);
        }));
        // Andando: el mismo tronco y el hacha arriba, menos agachado y con las piernas libres para los pasitos
        AXE_CHARGE_WALK = build("axe_charge_walk", 6, true, a -> axeChargeTorso(a, 4, -12, -0.04));
        ANIMATIONS.put(SpinAction.AXE_CLEAVE, cleave("axe_cleave", false));
        ANIMATIONS.put(SpinAction.AXE_GREAT_CLEAVE, cleave("axe_great_cleave", true));

        // El giro y el gran giro (dos vueltas) de la espada, en el suelo y en el aire: ver SwordSpinAnimations
        for (SpinAction action : new SpinAction[] { SpinAction.SPIN, SpinAction.GREAT_SPIN, SpinAction.AIR_SPIN, SpinAction.AIR_GREAT_SPIN }) {
            ANIMATIONS.put(action, swordSpin(action.name().toLowerCase(java.util.Locale.ROOT), action, 1.0));
        }
        // La ráfaga ascendente (soltar el giro mirando arriba con espada): tres tajos hacia arriba, el último con un saltito
        ANIMATIONS.put(SpinAction.UP_FLURRY, upFlurry("up_flurry", false));
        ANIMATIONS.put(SpinAction.UP_GREAT_FLURRY, upFlurry("up_great_flurry", true));
        // El tajazo a la carrera (soltar el giro corriendo con espada)
        ANIMATIONS.put(SpinAction.RUN_SLASH, runSlash("run_slash", false));
        ANIMATIONS.put(SpinAction.RUN_GREAT_SLASH, runSlash("run_great_slash", true));
    }

    // Los codos: los valores se escriben en positivo (ver Taijutsu.ARM_BEND)
    private static final double AB = Taijutsu.ARM_BEND;

    // EL TAJAZO A LA CARRERA: sale de la pose de carga corriendo (sin fundido). La espada sube de atrás hasta muy arriba a la derecha mientras el
    // torso se enrolla (anticipación) y cae cruzando todo el frente hasta abajo a la izquierda, con el brazo estirado, el torso girando entero
    // y una zancada larga: la pierna izquierda delante muy doblada y la derecha estirada atrás. Se queda un momento abajo y se levanta.
    // El golpe del servidor llega en "hit" (RunSlash.impactTick). El grande: más enrollado, más hondo y más rato abajo
    private static KeyframeAnimation runSlash(String name, boolean great) {
        int hit = com.comfyghoster.comfyscombat.RunSlash.impactTick(great);
        int length = com.comfyghoster.comfyscombat.RunSlash.lengthTicks(great);
        int wind = hit - 2;
        int follow = hit + 2;
        int hold = hit + (great ? 7 : 5);
        double g = great ? 1.15 : 1.0;
        return build(name, length, false, a -> {
            key(a.body.pitch, 0, RUN_BODY_PITCH, Ease.LINEAR);
            key(a.body.pitch, wind, 4, Ease.OUTQUAD);
            key(a.body.pitch, hit, -28 * g, Ease.INQUAD);
            key(a.body.pitch, follow, -34 * g, Ease.OUTQUAD);
            key(a.body.pitch, hold, -30 * g, Ease.INOUTSINE);
            key(a.body.pitch, length, 0, Ease.INOUTSINE);
            key(a.body.yaw, 0, RUN_BODY_YAW, Ease.LINEAR);
            key(a.body.yaw, wind, -48 * g, Ease.OUTQUAD);
            key(a.body.yaw, hit, 22 * g, Ease.INQUAD);
            key(a.body.yaw, follow, 46 * g, Ease.OUTQUAD);
            key(a.body.yaw, hold, 42 * g, Ease.INOUTSINE);
            key(a.body.yaw, length, 0, Ease.INOUTSINE);
            key(a.body.y, 0, RUN_BODY_DROP, Ease.LINEAR);
            key(a.body.y, wind, 0.04, Ease.OUTQUAD);
            key(a.body.y, hit, -0.28 * g, Ease.INQUAD);
            key(a.body.y, hold, -0.28 * g, Ease.LINEAR);
            key(a.body.y, length, 0, Ease.INOUTSINE);

            // Brazo de la espada: {tick, pitch, yaw, roll, codo} (yaw positivo = hacia fuera, negativo = cruzado a la izquierda)
            armKeys(a.rightArm, length, new double[][] { { 0, RUN_RIGHT_ARM_PITCH, 0, RUN_RIGHT_ARM_ROLL, 0 }, { wind, -158, 24, 40, 60 },
                    { hit, -90, -10, 4, 6 }, { follow, -62, -62, -8, 10 }, { hold, -56, -66, -8, 18 } }, wind, hit);
            // La hoja: echada atrás arriba y, en el golpe, alineada con el brazo (hacia fuera: así llega lejos)
            key(a.rightItem.pitch, 0, 0, Ease.LINEAR);
            key(a.rightItem.pitch, wind, 20, Ease.OUTQUAD);
            key(a.rightItem.pitch, hit, -62, Ease.INQUAD);
            key(a.rightItem.pitch, follow, -72, Ease.OUTQUAD);
            key(a.rightItem.pitch, hold, -60, Ease.INOUTSINE);
            key(a.rightItem.pitch, length, 0, Ease.INOUTSINE);
            // El otro brazo: apunta delante al enrollarse y se abre atrás para compensar
            armKeys(a.leftArm, length, new double[][] { { 0, RUN_LEFT_ARM_PITCH, 0, -18, 55 }, { wind, -80, 0, -12, 25 },
                    { hit, 14, 0, -42, 20 }, { follow, 38, 0, -52, 28 }, { hold, 32, 0, -44, 32 } }, wind, hit);

            // Piernas (ángulo de la pieza = el que se ve + la inclinación del cuerpo)
            key(a.leftLeg.pitch, 0, -20, Ease.LINEAR);
            key(a.leftLeg.pitch, wind, -52, Ease.OUTQUAD);
            key(a.leftLeg.pitch, hit, -88 * g, Ease.INQUAD);
            key(a.leftLeg.pitch, hold, -84 * g, Ease.LINEAR);
            key(a.leftLeg.pitch, length, 0, Ease.INOUTSINE);
            key(a.leftLeg.bend, 0, 20, Ease.LINEAR);
            key(a.leftLeg.bend, wind, 60, Ease.OUTQUAD);
            key(a.leftLeg.bend, hit, 74, Ease.INQUAD);
            key(a.leftLeg.bend, hold, 70, Ease.LINEAR);
            key(a.leftLeg.bend, length, 0, Ease.INOUTSINE);
            key(a.rightLeg.pitch, 0, 10, Ease.LINEAR);
            key(a.rightLeg.pitch, wind, 24, Ease.OUTQUAD);
            key(a.rightLeg.pitch, hit, 22, Ease.INQUAD);
            key(a.rightLeg.pitch, hold, 20, Ease.LINEAR);
            key(a.rightLeg.pitch, length, 0, Ease.INOUTSINE);
            key(a.rightLeg.bend, 0, 20, Ease.LINEAR);
            key(a.rightLeg.bend, wind, 34, Ease.OUTQUAD);
            key(a.rightLeg.bend, hit, 14, Ease.INQUAD);
            key(a.rightLeg.bend, hold, 16, Ease.LINEAR);
            key(a.rightLeg.bend, length, 0, Ease.INOUTSINE);
        });
    }

    // Un brazo por fotogramas {tick, pitch, yaw, roll, codo}: sube suave hasta "wind", acelera hasta "hit" y al final vuelve a 0
    private static void armKeys(KeyframeAnimation.StateCollection arm, int length, double[][] frames, int wind, int hit) {
        for (double[] f : frames) {
            int t = (int) f[0];
            Ease ease = t == 0 ? Ease.LINEAR : t == wind ? Ease.OUTQUAD : t == hit ? Ease.INQUAD : t == hit + 2 ? Ease.OUTQUAD : Ease.INOUTSINE;
            key(arm.pitch, t, f[1], ease);
            key(arm.yaw, t, f[2], ease);
            key(arm.roll, t, f[3], ease);
            key(arm.bend, t, f[4] * AB, ease);
        }
        key(arm.pitch, length, 0, Ease.INOUTSINE);
        key(arm.yaw, length, 0, Ease.INOUTSINE);
        key(arm.roll, length, 0, Ease.INOUTSINE);
        key(arm.bend, length, 0, Ease.INOUTSINE);
    }

    // LA RÁFAGA ASCENDENTE, al estilo del ataque aéreo hacia arriba de Link en Smash: sale de la pose de carga (sin fundido) y
    //  1) tajo de DERECHA A IZQUIERDA por encima de la cabeza: el brazo sube por la derecha (codo doblado, cargando) y cruza estirado hacia
    //     la izquierda mientras el torso gira a la izquierda y se echa atrás para mirar arriba; el otro brazo se abre atrás para compensar
    //  2) de IZQUIERDA A DERECHA: el codo se vuelve a doblar un instante y el brazo cruza de vuelta, con el torso girando al otro lado
    //  3) el VERTICAL muy arriba: se agacha (rodillas muy dobladas, la espada baja delante del pecho, anticipación) y se ESTIRA entero
    //     hacia arriba con un saltito (el salto en sí lo da SpinController): el brazo recto hacia el cielo, el cuerpo echado atrás, las
    //     piernas estiradas con las puntas abajo y el otro brazo abajo y atrás. Aterriza con las rodillas dobladas y vuelve a la postura
    // Los ticks de cada tajo son los del servidor (UpFlurry.slashTicks). El potente: más amplio, más estirado y algo más largo
    private static KeyframeAnimation upFlurry(String name, boolean great) {
        int[] s = com.comfyghoster.comfyscombat.UpFlurry.slashTicks(great);
        int length = com.comfyghoster.comfyscombat.UpFlurry.lengthTicks(great);
        int s1 = s[0];
        int s2 = s[1];
        int s3 = s[2];
        int wind1 = s1 - 2;
        int follow1 = s1 + 1;
        int wind2 = s2 - 1;
        int follow2 = s2 + 1;
        int crouch = s3 - 2;
        int hold = s3 + 2;
        int land = length - 4;
        double g = great ? 1.15 : 1.0;
        return build(name, length, false, a -> {
            // ---- Torso: gira con cada tajo (derecha -> izquierda -> derecha -> de frente), echado atrás para mirar arriba
            key(a.body.yaw, 0, CHARGE_BODY_YAW, Ease.LINEAR);
            key(a.body.yaw, wind1, -48 * g, Ease.OUTQUAD);
            key(a.body.yaw, s1, 32 * g, Ease.INOUTSINE);
            key(a.body.yaw, follow1, 40 * g, Ease.OUTQUAD);
            key(a.body.yaw, wind2, 36 * g, Ease.INQUAD);
            key(a.body.yaw, s2, -34 * g, Ease.INOUTSINE);
            key(a.body.yaw, follow2, -40 * g, Ease.OUTQUAD);
            key(a.body.yaw, crouch, -12, Ease.INOUTSINE);
            key(a.body.yaw, s3, 0, Ease.OUTQUAD);
            key(a.body.yaw, length, 0, Ease.INOUTSINE);
            key(a.body.pitch, 0, CHARGE_BODY_PITCH, Ease.LINEAR);
            key(a.body.pitch, wind1, 6, Ease.OUTQUAD);
            key(a.body.pitch, s1, 14 * g, Ease.INOUTSINE);
            key(a.body.pitch, s2, 15 * g, Ease.INOUTSINE);
            key(a.body.pitch, crouch, -6, Ease.INOUTSINE);
            key(a.body.pitch, s3, 20 * g, Ease.OUTCUBIC);
            key(a.body.pitch, hold, 16 * g, Ease.OUTQUAD);
            key(a.body.pitch, land, -4, Ease.INOUTSINE);
            key(a.body.pitch, length, 0, Ease.INOUTSINE);
            // (agachado con las rodillas dobladas; muy abajo antes del vertical y estirado en él)
            key(a.body.y, 0, CHARGE_BODY_DROP, Ease.LINEAR);
            key(a.body.y, wind1, -0.2, Ease.OUTQUAD);
            key(a.body.y, s1, -0.12, Ease.INOUTSINE);
            key(a.body.y, s2, -0.12, Ease.INOUTSINE);
            key(a.body.y, crouch, -0.32, Ease.INOUTSINE);
            key(a.body.y, s3, great ? 0.16 : 0.1, Ease.OUTCUBIC);
            key(a.body.y, hold, 0.05, Ease.OUTQUAD);
            key(a.body.y, land, -0.18, Ease.INOUTSINE);
            key(a.body.y, length, 0, Ease.INOUTSINE);

            // ---- Brazo de la espada: sube por la derecha, cruza a la izquierda, vuelve a la derecha y se estira hacia el cielo
            key(a.rightArm.pitch, 0, CHARGE_RIGHT_ARM_PITCH, Ease.LINEAR);
            key(a.rightArm.pitch, wind1, -115, Ease.OUTQUAD);
            key(a.rightArm.pitch, s1, -168, Ease.INOUTSINE);
            key(a.rightArm.pitch, follow1, -150, Ease.OUTQUAD);
            key(a.rightArm.pitch, wind2, -140, Ease.INQUAD);
            key(a.rightArm.pitch, s2, -170, Ease.INOUTSINE);
            key(a.rightArm.pitch, follow2, -150, Ease.OUTQUAD);
            key(a.rightArm.pitch, crouch, -55, Ease.INOUTSINE);
            key(a.rightArm.pitch, s3, -178, Ease.OUTCUBIC);
            key(a.rightArm.pitch, hold, -172, Ease.OUTQUAD);
            key(a.rightArm.pitch, land, -50, Ease.INOUTSINE);
            key(a.rightArm.pitch, length, 0, Ease.INOUTSINE);
            key(a.rightArm.roll, 0, CHARGE_RIGHT_ARM_ROLL, Ease.LINEAR);
            key(a.rightArm.roll, wind1, 82, Ease.OUTQUAD);
            key(a.rightArm.roll, s1, -32 * g, Ease.INOUTSINE);
            key(a.rightArm.roll, follow1, -58 * g, Ease.OUTQUAD);
            key(a.rightArm.roll, wind2, -64 * g, Ease.INQUAD);
            key(a.rightArm.roll, s2, 46 * g, Ease.INOUTSINE);
            key(a.rightArm.roll, follow2, 70 * g, Ease.OUTQUAD);
            key(a.rightArm.roll, crouch, 14, Ease.INOUTSINE);
            key(a.rightArm.roll, s3, 6, Ease.OUTCUBIC);
            key(a.rightArm.roll, land, 18, Ease.INOUTSINE);
            key(a.rightArm.roll, length, 0, Ease.INOUTSINE);
            // (el codo: doblado al cargar cada tajo, estirado en el impacto)
            key(a.rightArm.bend, 0, 10 * AB, Ease.LINEAR);
            key(a.rightArm.bend, wind1, 55 * AB, Ease.OUTQUAD);
            key(a.rightArm.bend, s1, 4 * AB, Ease.OUTCUBIC);
            key(a.rightArm.bend, follow1, 22 * AB, Ease.OUTQUAD);
            key(a.rightArm.bend, wind2, 45 * AB, Ease.INQUAD);
            key(a.rightArm.bend, s2, 4 * AB, Ease.OUTCUBIC);
            key(a.rightArm.bend, follow2, 25 * AB, Ease.OUTQUAD);
            key(a.rightArm.bend, crouch, 85 * AB, Ease.INOUTSINE);
            key(a.rightArm.bend, s3, 0, Ease.OUTCUBIC);
            key(a.rightArm.bend, hold, 6 * AB, Ease.OUTQUAD);
            key(a.rightArm.bend, land, 40 * AB, Ease.INOUTSINE);
            key(a.rightArm.bend, length, 0, Ease.INOUTSINE);

            // ---- La hoja en la mano: sin girarla queda perpendicular al brazo, así que con el brazo hacia el cielo apuntaba hacia ATRÁS.
            // Se echa atrás al cargar cada tajo y en el impacto se alinea con el brazo (unos -80 = recta con él: ver WeaponAnimations.BLADE_ALIGNED): la punta va hacia arriba,
            // donde está la estela. Al agacharse vuelve a la mano, y en el vertical acaba recta hacia el cielo
            key(a.rightItem.pitch, 0, 0, Ease.LINEAR);
            key(a.rightItem.pitch, wind1, 15, Ease.OUTQUAD);
            key(a.rightItem.pitch, s1, -70, Ease.OUTCUBIC);
            key(a.rightItem.pitch, follow1, -85, Ease.OUTQUAD);
            key(a.rightItem.pitch, wind2, -50, Ease.INQUAD);
            key(a.rightItem.pitch, s2, -72, Ease.OUTCUBIC);
            key(a.rightItem.pitch, follow2, -85, Ease.OUTQUAD);
            key(a.rightItem.pitch, crouch, 0, Ease.INOUTSINE);
            key(a.rightItem.pitch, s3, -80, Ease.OUTCUBIC);
            key(a.rightItem.pitch, hold, -85, Ease.OUTQUAD);
            key(a.rightItem.pitch, land, -25, Ease.INOUTSINE);
            key(a.rightItem.pitch, length, 0, Ease.INOUTSINE);

            // ---- El otro brazo: contrapeso (atrás y abierto cuando la espada cruza a la izquierda, en guardia delante al volver; abajo y
            // atrás en el salto)
            key(a.leftArm.pitch, 0, CHARGE_LEFT_ARM_PITCH, Ease.LINEAR);
            key(a.leftArm.pitch, wind1, -35, Ease.OUTQUAD);
            key(a.leftArm.pitch, s1, 18, Ease.INOUTSINE);
            key(a.leftArm.pitch, s2, -48, Ease.INOUTSINE);
            key(a.leftArm.pitch, crouch, -40, Ease.INOUTSINE);
            key(a.leftArm.pitch, s3, 38 * g, Ease.OUTCUBIC);
            key(a.leftArm.pitch, land, -20, Ease.INOUTSINE);
            key(a.leftArm.pitch, length, 0, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, CHARGE_LEFT_ARM_ROLL, Ease.LINEAR);
            key(a.leftArm.roll, wind1, -22, Ease.OUTQUAD);
            key(a.leftArm.roll, s1, -48, Ease.INOUTSINE);
            key(a.leftArm.roll, s2, -14, Ease.INOUTSINE);
            key(a.leftArm.roll, crouch, -20, Ease.INOUTSINE);
            key(a.leftArm.roll, s3, -38, Ease.OUTCUBIC);
            key(a.leftArm.roll, land, -15, Ease.INOUTSINE);
            key(a.leftArm.roll, length, 0, Ease.INOUTSINE);
            key(a.leftArm.bend, 0, 30 * AB, Ease.LINEAR);
            key(a.leftArm.bend, s1, 28 * AB, Ease.INOUTSINE);
            key(a.leftArm.bend, s2, 62 * AB, Ease.INOUTSINE);
            key(a.leftArm.bend, crouch, 45 * AB, Ease.INOUTSINE);
            key(a.leftArm.bend, s3, 18 * AB, Ease.OUTCUBIC);
            key(a.leftArm.bend, land, 35 * AB, Ease.INOUTSINE);
            key(a.leftArm.bend, length, 0, Ease.INOUTSINE);

            // ---- Piernas: abiertas y con las rodillas dobladas en los dos primeros; muy dobladas antes del vertical; estiradas (puntas abajo)
            // en el salto y dobladas al aterrizar
            key(a.rightLeg.pitch, 0, CHARGE_RIGHT_LEG, Ease.LINEAR);
            key(a.rightLeg.pitch, wind1, 30, Ease.OUTQUAD);
            key(a.rightLeg.pitch, s1, 22, Ease.INOUTSINE);
            key(a.rightLeg.pitch, s2, 22, Ease.INOUTSINE);
            key(a.rightLeg.pitch, crouch, 26, Ease.INOUTSINE);
            key(a.rightLeg.pitch, s3, 18, Ease.OUTCUBIC);
            key(a.rightLeg.pitch, land, 16, Ease.INOUTSINE);
            key(a.rightLeg.pitch, length, 0, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 0, CHARGE_LEFT_LEG, Ease.LINEAR);
            key(a.leftLeg.pitch, wind1, -46, Ease.OUTQUAD);
            key(a.leftLeg.pitch, s1, -32, Ease.INOUTSINE);
            key(a.leftLeg.pitch, s2, -32, Ease.INOUTSINE);
            key(a.leftLeg.pitch, crouch, -42, Ease.INOUTSINE);
            key(a.leftLeg.pitch, s3, 4, Ease.OUTCUBIC);
            key(a.leftLeg.pitch, land, -24, Ease.INOUTSINE);
            key(a.leftLeg.pitch, length, 0, Ease.INOUTSINE);
            key(a.rightLeg.bend, 0, 0, Ease.LINEAR);
            key(a.rightLeg.bend, wind1, 30, Ease.OUTQUAD);
            key(a.rightLeg.bend, s1, 34, Ease.INOUTSINE);
            key(a.rightLeg.bend, s2, 34, Ease.INOUTSINE);
            key(a.rightLeg.bend, crouch, 70, Ease.INOUTSINE);
            key(a.rightLeg.bend, s3, 14, Ease.OUTCUBIC);
            key(a.rightLeg.bend, land, 55, Ease.INOUTSINE);
            key(a.rightLeg.bend, length, 0, Ease.INOUTSINE);
            key(a.leftLeg.bend, 0, 0, Ease.LINEAR);
            key(a.leftLeg.bend, wind1, 40, Ease.OUTQUAD);
            key(a.leftLeg.bend, s1, 46, Ease.INOUTSINE);
            key(a.leftLeg.bend, s2, 46, Ease.INOUTSINE);
            key(a.leftLeg.bend, crouch, 78, Ease.INOUTSINE);
            key(a.leftLeg.bend, s3, 30, Ease.OUTCUBIC);
            key(a.leftLeg.bend, land, 60, Ease.INOUTSINE);
            key(a.leftLeg.bend, length, 0, Ease.INOUTSINE);
        });
    }

    private SpinAnimations() {
    }

    public static KeyframeAnimation get(SpinAction action) {
        return ANIMATIONS.get(action);
    }

    public static KeyframeAnimation chargeWalk() {
        return CHARGE_WALK;
    }

    public static KeyframeAnimation chargeRun() {
        return CHARGE_RUN;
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

    // El trompo: sale disparado hacia donde apunta con las PIERNAS por delante (pegadas y estiradas, apuntando hacia donde va) y la
    // cabeza abajo y atrás; los brazos, abiertos en V hacia el mismo lado que las piernas (hacia arriba), sin tocar el cuerpo. Gira
    // "turns" vueltas sobre sí mismo hasta el final. Ángulo del cuerpo: 90 = piernas horizontales al frente, 180 = del revés del todo;
    // con 135 las piernas apuntan 45 grados hacia arriba y delante
    static KeyframeAnimation topSpin(String name, int turns, int length) {
        int spinEnd = length - 2;
        return build(name, length, false, a -> {
            key(a.body.yaw, 0, -360 * turns, Ease.LINEAR);
            key(a.body.yaw, spinEnd, 0, Ease.LINEAR);
            key(a.body.pitch, 0, 6, Ease.LINEAR);
            key(a.body.pitch, 3, 135, Ease.OUTCUBIC);
            key(a.body.pitch, spinEnd, 135, Ease.LINEAR);
            key(a.body.pitch, length, 0, Ease.INOUTSINE);
            key(a.body.y, 0, -0.25, Ease.LINEAR);
            key(a.body.y, 3, 0, Ease.OUTQUAD);
            key(a.rightLeg.pitch, 0, -30, Ease.LINEAR);
            key(a.rightLeg.pitch, 3, 0, Ease.OUTQUAD);
            key(a.rightLeg.pitch, spinEnd, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, length, 0, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 0, -30, Ease.LINEAR);
            key(a.leftLeg.pitch, 3, 0, Ease.OUTQUAD);
            key(a.leftLeg.pitch, spinEnd, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, length, 0, Ease.INOUTSINE);
            // Con el cuerpo del revés, un brazo colgando (0) apunta hacia las piernas, o sea, hacia arriba: abiertos en V
            key(a.rightArm.pitch, 0, 15, Ease.LINEAR);
            key(a.rightArm.pitch, 3, 10, Ease.OUTQUAD);
            key(a.rightArm.pitch, spinEnd, 10, Ease.LINEAR);
            key(a.rightArm.pitch, length, 0, Ease.INOUTSINE);
            key(a.rightArm.roll, 0, 55, Ease.LINEAR);
            key(a.rightArm.roll, 3, 45, Ease.OUTQUAD);
            key(a.rightArm.roll, spinEnd, 45, Ease.LINEAR);
            key(a.rightArm.roll, length, 0, Ease.INOUTSINE);
            key(a.leftArm.pitch, 0, 15, Ease.LINEAR);
            key(a.leftArm.pitch, 3, 10, Ease.OUTQUAD);
            key(a.leftArm.pitch, spinEnd, 10, Ease.LINEAR);
            key(a.leftArm.pitch, length, 0, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, -55, Ease.LINEAR);
            key(a.leftArm.roll, 3, -45, Ease.OUTQUAD);
            key(a.leftArm.roll, spinEnd, -45, Ease.LINEAR);
            key(a.leftArm.roll, length, 0, Ease.INOUTSINE);
        });
    }
    // La pisada en diagonal (tras el doble salto sin mirar arriba): se lanza hacia delante y hacia abajo con los PIES JUNTOS y estirados por
    // delante (el cuerpo echado hacia atrás unos 45 grados, con lo que las piernas apuntan en diagonal hacia abajo) y los brazos abiertos
    // hacia fuera en V. Sin giro
    static KeyframeAnimation diveStomp(String name, int length) {
        int hold = length - 3;
        return build(name, length, false, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 3, 42, Ease.OUTCUBIC);
            key(a.body.pitch, hold, 42, Ease.LINEAR);
            key(a.body.pitch, length, 0, Ease.INOUTSINE);
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, hold, 0, Ease.LINEAR);
            key(a.rightLeg.roll, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, hold, 0, Ease.LINEAR);
            key(a.leftLeg.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
            key(a.rightArm.pitch, 3, -20, Ease.OUTQUAD);
            key(a.rightArm.pitch, hold, -20, Ease.LINEAR);
            key(a.rightArm.pitch, length, 0, Ease.INOUTSINE);
            key(a.rightArm.roll, 0, 20, Ease.LINEAR);
            key(a.rightArm.roll, 3, 80, Ease.OUTQUAD);
            key(a.rightArm.roll, hold, 80, Ease.LINEAR);
            key(a.rightArm.roll, length, 0, Ease.INOUTSINE);
            key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
            key(a.leftArm.pitch, 3, -20, Ease.OUTQUAD);
            key(a.leftArm.pitch, hold, -20, Ease.LINEAR);
            key(a.leftArm.pitch, length, 0, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, -20, Ease.LINEAR);
            key(a.leftArm.roll, 3, -80, Ease.OUTQUAD);
            key(a.leftArm.roll, hold, -80, Ease.LINEAR);
            key(a.leftArm.roll, length, 0, Ease.INOUTSINE);
        });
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

    // Los giros con armas pesadas: la misma animación, pero más larga (slowness = cuántas veces más tarda, Swords.spinSlowness).
    // Se crean la primera vez que hacen falta y se guardan por su duración
    private static final Map<String, KeyframeAnimation> SLOWED = new java.util.HashMap<>();

    public static KeyframeAnimation get(SpinAction action, double slowness) {
        int length = lengthTicks(action, slowness);
        if (!action.isSpin() || length == lengthTicks(action)) {
            return get(action);
        }
        String name = action.name().toLowerCase(java.util.Locale.ROOT) + "_" + length;
        KeyframeAnimation cached = SLOWED.get(name);
        if (cached == null) {
            cached = action.isKick() ? kickSpin(name, action.turns(), length) : swordSpin(name, action, slowness);
            SLOWED.put(name, cached);
        }
        return cached;
    }

    // Duración (ticks) del giro con ese peso; lo que no es un giro no cambia
    public static int lengthTicks(SpinAction action, double slowness) {
        if (!action.isSpin()) {
            return lengthTicks(action);
        }
        // (con espada, tras las vueltas viene la pose final)
        return action.isKick() ? action.spinLengthTicks(slowness)
                : SwordSpinAnimations.lengthTicks(action.spinTicks(slowness), action.isGreat(), action.isAirSpin());
    }

    private static KeyframeAnimation swordSpin(String name, SpinAction action, double slowness) {
        return SwordSpinAnimations.build(name, action.spinTicks(slowness), action.isGreat(), action.isAirSpin());
    }

    // Cuántas veces más tarda el giro de este jugador que el normal (la patada, como siempre)
    public static double slownessOf(net.minecraft.world.entity.LivingEntity player, SpinAction action) {
        return action.isKick() ? 1.0 : com.comfyghoster.comfyscombat.Swords.spinSlowness(player.getMainHandItem());
    }

    static KeyframeAnimation axeChargeWalk() {
        return AXE_CHARGE_WALK;
    }

    // El tronco y los brazos de la carga del hachazo (de pie o andando)
    private static void axeChargeTorso(KeyframeAnimation.AnimationBuilder a, double bodyPitch, double bodyYaw, double drop) {
        key(a.body.pitch, 0, 0, Ease.LINEAR);
        key(a.body.pitch, 6, bodyPitch, Ease.OUTCUBIC);
        key(a.body.yaw, 0, 0, Ease.LINEAR);
        key(a.body.yaw, 6, bodyYaw, Ease.OUTCUBIC);
        key(a.body.y, 0, 0, Ease.LINEAR);
        key(a.body.y, 6, drop, Ease.OUTCUBIC);
        key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
        key(a.rightArm.pitch, 6, AXE_CHARGE_RIGHT_ARM_PITCH, Ease.OUTBACK);
        key(a.rightArm.roll, 0, 0, Ease.LINEAR);
        key(a.rightArm.roll, 6, AXE_CHARGE_RIGHT_ARM_ROLL, Ease.OUTCUBIC);
        key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
        key(a.leftArm.pitch, 6, AXE_CHARGE_LEFT_ARM_PITCH, Ease.OUTBACK);
        key(a.leftArm.roll, 0, 0, Ease.LINEAR);
        key(a.leftArm.roll, 6, AXE_CHARGE_LEFT_ARM_ROLL, Ease.OUTCUBIC);
    }

    // El hachazo al soltar. Empieza en la pose de carga (sin fundido), da un último tirón atrás, baja de golpe y se queda clavado
    // un momento con el hacha en el suelo antes de volver. El grande: más tirón, un saltito al subir, más profundo y más rato clavado.
    // El golpe del servidor llega en "slam" (ServerSpin: CLEAVE_IMPACT_TICKS = 4, GREAT = 5)
    private static KeyframeAnimation cleave(String name, boolean great) {
        int wind = great ? 3 : 2;
        int slam = great ? 5 : 4;
        int hold = great ? 11 : 8;
        int length = great ? 18 : 14;
        double windBack = great ? 18 : 14;
        return build(name, length, false, a -> {
            // Cuerpo: atrás (tirón) y luego muy inclinado hacia delante, girando hacia el frente
            key(a.body.pitch, 0, AXE_CHARGE_BODY_PITCH, Ease.LINEAR);
            key(a.body.pitch, wind, windBack, Ease.OUTQUAD);
            key(a.body.pitch, slam, great ? -46 : -38, Ease.INQUAD);
            key(a.body.pitch, hold, great ? -42 : -34, Ease.LINEAR);
            key(a.body.pitch, length, 0, Ease.INOUTSINE);
            key(a.body.yaw, 0, AXE_CHARGE_BODY_YAW, Ease.LINEAR);
            key(a.body.yaw, wind, AXE_CHARGE_BODY_YAW - 6, Ease.OUTQUAD);
            key(a.body.yaw, slam, 6, Ease.INQUAD);
            key(a.body.yaw, hold, 4, Ease.LINEAR);
            key(a.body.yaw, length, 0, Ease.INOUTSINE);
            key(a.body.y, 0, AXE_CHARGE_BODY_DROP, Ease.LINEAR);
            key(a.body.y, wind, great ? 0.06 : -0.06, Ease.OUTQUAD);
            key(a.body.y, slam, great ? -0.38 : -0.3, Ease.INQUAD);
            key(a.body.y, hold, great ? -0.34 : -0.26, Ease.LINEAR);
            key(a.body.y, length, 0, Ease.INOUTSINE);
            // Brazos: aún más atrás por encima de la cabeza, y abajo delante (hacha casi en el suelo, ya con el cuerpo inclinado)
            key(a.rightArm.pitch, 0, AXE_CHARGE_RIGHT_ARM_PITCH, Ease.LINEAR);
            key(a.rightArm.pitch, wind, great ? -200 : -190, Ease.OUTQUAD);
            key(a.rightArm.pitch, slam, -30, Ease.INQUAD);
            key(a.rightArm.pitch, hold, -26, Ease.LINEAR);
            key(a.rightArm.pitch, length, 0, Ease.INOUTSINE);
            key(a.rightArm.roll, 0, AXE_CHARGE_RIGHT_ARM_ROLL, Ease.LINEAR);
            key(a.rightArm.roll, slam, 14, Ease.INQUAD);
            key(a.rightArm.roll, length, 0, Ease.INOUTSINE);
            key(a.leftArm.pitch, 0, AXE_CHARGE_LEFT_ARM_PITCH, Ease.LINEAR);
            // (a una mano: el brazo libre señala al objetivo y, al caer el hacha, sale atrás para equilibrar)
            key(a.leftArm.pitch, wind, great ? -84 : -76, Ease.OUTQUAD);
            key(a.leftArm.pitch, slam, 46, Ease.INQUAD);
            key(a.leftArm.pitch, hold, 40, Ease.LINEAR);
            key(a.leftArm.pitch, length, 0, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, AXE_CHARGE_LEFT_ARM_ROLL, Ease.LINEAR);
            key(a.leftArm.roll, slam, -50, Ease.INQUAD);
            key(a.leftArm.roll, hold, -46, Ease.LINEAR);
            key(a.leftArm.roll, length, 0, Ease.INOUTSINE);
            // Piernas: paso largo, la izquierda muy adelantada y la derecha estirada atrás (bajando la cintura sin hundir los pies)
            key(a.rightLeg.pitch, 0, AXE_CHARGE_RIGHT_LEG, Ease.LINEAR);
            key(a.rightLeg.pitch, slam, great ? 58 : 50, Ease.INQUAD);
            key(a.rightLeg.pitch, hold, great ? 55 : 47, Ease.LINEAR);
            key(a.rightLeg.pitch, length, 0, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 0, AXE_CHARGE_LEFT_LEG, Ease.LINEAR);
            key(a.leftLeg.pitch, slam, great ? -62 : -55, Ease.INQUAD);
            key(a.leftLeg.pitch, hold, great ? -58 : -52, Ease.LINEAR);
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
