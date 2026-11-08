package com.comfyghoster.comfysmovements.client;

import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.Map;

import com.comfyghoster.comfysmovements.Move;

import dev.kosmx.playerAnim.core.data.AnimationFormat;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation.StateCollection.State;
import dev.kosmx.playerAnim.core.util.Ease;

// Las animaciones de cada movimiento, hechas aquí mismo con "fotogramas clave" (keyframes): en el tick X la pieza está
// girada Y grados, y Player Animator interpola entre ellos. Solo existe en el cliente.
//
// Piezas que se usan:
// - body: el personaje ENTERO, girando alrededor de la cintura (a 0,7 bloques del suelo). Sirve para el giro de 360°,
//   la voltereta y para tumbarse en la zambullida.
//   pitch negativo = inclinarse hacia delante; yaw positivo = girar hacia la izquierda; roll positivo = ladearse a la izquierda
//   body.y = subir el personaje entero (en bloques, no en grados)
// - rightArm/leftArm y rightLeg/leftLeg: pitch negativo = hacia delante (y hacia arriba, con -180 el brazo apunta al cielo)
//
// Los grados están calculados a mano. Si en el juego algo sale al revés (gira hacia el otro lado, se tumba de espaldas...),
// basta con cambiar el signo del número que corresponda.
public final class MoveAnimations {
    private static final Map<Move, KeyframeAnimation> ANIMATIONS = new EnumMap<>(Move.class);

    // Último valor puesto en cada eje mientras se construye una animación (para repetirlo al final en las que se mantienen).
    // Tiene que estar ANTES del bloque static de abajo, que ya lo usa
    private static final Map<State, Float> lastValues = new IdentityHashMap<>();

    static {
        // Dash de lado: un giro completo hacia el lado del dash, ladeándose un poco y con los brazos algo abiertos.
        // El giro va de -360 a 0 (y no de 0 a 360) para terminar en 0: así, al fundirse con la pose normal, no "desgira"
        ANIMATIONS.put(Move.DASH_LEFT, sideSpin("dash_left", 1));
        ANIMATIONS.put(Move.DASH_RIGHT, sideSpin("dash_right", -1));

        // Dash hacia delante: coge impulso con todo el cuerpo (se inclina adelante, brazos y piernas atrás) y se lanza en
        // pose de sentado: torso algo echado atrás, brazos estirados al frente y piernas al frente algo abiertas (como al ir
        // montado en vanilla; sin bendy-lib las piernas no tienen rodilla y no se pueden doblar)
        ANIMATIONS.put(Move.DASH_FORWARD, build("dash_forward", 12, false, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 2, -15, Ease.OUTQUAD);
            key(a.body.pitch, 5, 12, Ease.OUTCUBIC);
            key(a.body.pitch, 8, 10, Ease.LINEAR);
            key(a.body.pitch, 12, 0, Ease.INOUTSINE);
            arms(a, 0, 0, 0);
            arms(a, 2, 30, 10);
            arms(a, 5, -80, 8);
            arms(a, 8, -75, 8);
            arms(a, 12, 0, 0);
            legs(a, 0, 0, 0);
            legs(a, 2, 20, 20);
            legs(a, 5, -80, -80);
            legs(a, 8, -75, -75);
            legs(a, 12, 0, 0);
            key(a.rightLeg.yaw, 0, 0, Ease.LINEAR);
            key(a.rightLeg.yaw, 5, 18, Ease.OUTCUBIC);
            key(a.rightLeg.yaw, 8, 18, Ease.LINEAR);
            key(a.rightLeg.yaw, 12, 0, Ease.INOUTSINE);
            key(a.leftLeg.yaw, 0, 0, Ease.LINEAR);
            key(a.leftLeg.yaw, 5, -18, Ease.OUTCUBIC);
            key(a.leftLeg.yaw, 8, -18, Ease.LINEAR);
            key(a.leftLeg.yaw, 12, 0, Ease.INOUTSINE);
        }));

        // Dash hacia atrás: se echa un poco hacia atrás con los brazos delante para equilibrarse
        ANIMATIONS.put(Move.DASH_BACK, build("dash_back", 9, false, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 2, 14, Ease.OUTCUBIC);
            key(a.body.pitch, 6, 10, Ease.LINEAR);
            key(a.body.pitch, 9, 0, Ease.INOUTSINE);
            arms(a, 0, 0, 0);
            arms(a, 2, -45, 15);
            arms(a, 6, -40, 15);
            arms(a, 9, 0, 0);
            legs(a, 0, 0, 0);
            legs(a, 3, -20, 15);
            legs(a, 9, 0, 0);
        }));

        // Salto largo (Mario 64): se lanza inclinado hacia delante con los brazos estirados al frente y, en el vuelo,
        // adelanta también los pies. La última pose se mantiene hasta aterrizar
        ANIMATIONS.put(Move.LONG_JUMP, build("long_jump", 10, true, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 3, -35, Ease.OUTCUBIC);
            key(a.body.pitch, 10, -15, Ease.INOUTSINE);
            arms(a, 0, 0, 0);
            arms(a, 3, -130, 8);
            arms(a, 10, -110, 8);
            legs(a, 0, 0, 0);
            legs(a, 3, 20, 20);
            legs(a, 10, -70, -65);
        }));

        // Zambullida (dash en el aire): casi horizontal, boca abajo, con los brazos estirados por delante de la cabeza
        // y las piernas juntas y rectas. Se mantiene hasta aterrizar
        ANIMATIONS.put(Move.AIR_DIVE, build("air_dive", 6, true, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 6, -75, Ease.OUTCUBIC);
            arms(a, 0, 0, 0);
            arms(a, 6, -170, 6);
            legs(a, 0, 0, 0);
            legs(a, 6, 8, 8);
        }));

        // Clavado sobre un precipicio: empieza como la zambullida y va girando hasta caer de cabeza, con los brazos
        // juntos por encima de la cabeza. Se mantiene hasta aterrizar o caer al agua
        ANIMATIONS.put(Move.CLIFF_DIVE, build("cliff_dive", 16, true, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 5, -70, Ease.OUTCUBIC);
            key(a.body.pitch, 16, -150, Ease.INOUTSINE);
            arms(a, 0, 0, 0);
            arms(a, 5, -170, 4);
            arms(a, 16, -178, 2);
            legs(a, 0, 0, 0);
            legs(a, 5, 6, 6);
            legs(a, 16, 0, 0);
        }));

        // Doble salto: voltereta hacia delante, encogiendo las piernas a mitad de giro. Va de 360 a 0 (hacia delante)
        // para terminar en 0, igual que el giro del dash de lado
        ANIMATIONS.put(Move.DOUBLE_JUMP, build("double_jump", 11, false, a -> {
            key(a.body.pitch, 0, 360, Ease.LINEAR);
            key(a.body.pitch, 10, 0, Ease.OUTQUAD);
            arms(a, 0, 0, 0);
            arms(a, 3, -40, 20);
            arms(a, 7, -40, 20);
            arms(a, 11, 0, 0);
            legs(a, 0, 0, 0);
            legs(a, 3, -75, -75);
            legs(a, 7, -60, -60);
            legs(a, 11, 0, 0);
        }));

        // Voltereta hacia atrás con las manos (estilo Naruto Ninja Storm): se echa hacia atrás subiendo los brazos, queda boca
        // abajo con las manos en el suelo (tick 5, a la vez que el empujón de MovementController.HANDS_DOWN_TICK), pasa las
        // piernas por encima en tijera y cae de pie. Va de -360 a 0 (hacia atrás) para terminar en 0, como el doble salto.
        // body.y sube el cuerpo entero (en bloques): boca abajo, sin subirlo, la cabeza y los brazos atravesarían el suelo
        ANIMATIONS.put(Move.BACK_HANDSPRING, build("back_handspring", 13, false, a -> {
            key(a.body.pitch, 0, -360, Ease.LINEAR);
            key(a.body.pitch, 2, -340, Ease.OUTQUAD);
            key(a.body.pitch, 5, -180, Ease.INQUAD);
            key(a.body.pitch, 7, -150, Ease.LINEAR);
            key(a.body.pitch, 11, 0, Ease.OUTQUAD);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 2, 0, Ease.LINEAR);
            key(a.body.y, 5, 0.5, Ease.INOUTSINE);
            key(a.body.y, 7, 0.55, Ease.LINEAR);
            key(a.body.y, 10, 0.2, Ease.INOUTSINE);
            key(a.body.y, 12, 0, Ease.OUTQUAD);
            arms(a, 0, 0, 0);
            arms(a, 2, -150, 8);
            arms(a, 5, -180, 8);
            arms(a, 7, -175, 8);
            arms(a, 10, -140, 15);
            arms(a, 13, 0, 0);
            legs(a, 0, 0, 0);
            legs(a, 2, -10, -10);
            legs(a, 5, 10, -15);
            legs(a, 8, 20, -25);
            legs(a, 12, 0, 0);
        }));

        // OJO con los ángulos de aquí abajo: "body" gira el personaje ENTERO, así que al inclinarlo también se inclinan
        // brazos y piernas. Los ángulos de brazos y piernas son relativos a esa inclinación, y la pose que se ve es:
        //   ángulo visto = ángulo de la pieza - body.pitch
        // (inclinarse hacia delante, body negativo, echa hacia atrás lo que cuelga, como al hacer una reverencia).
        // Así, con el cuerpo echado 35° atrás, para que un brazo apunte al cielo (-180) hay que ponerle -145

        // Esquive hacia delante: zancada. Inclinado hacia delante y algo más bajo, brazo derecho delante e izquierdo atrás,
        // pierna derecha adelantada y la izquierda estirada hacia atrás (sin bendy-lib la rodilla no se puede doblar)
        ANIMATIONS.put(Move.DODGE_FORWARD, build("dodge_forward", 10, false, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 2, -18, Ease.OUTQUAD);
            key(a.body.pitch, 7, -15, Ease.LINEAR);
            key(a.body.pitch, 10, 0, Ease.INOUTSINE);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 2, -0.15, Ease.OUTQUAD);
            key(a.body.y, 7, -0.15, Ease.LINEAR);
            key(a.body.y, 10, 0, Ease.INOUTSINE);
            key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
            key(a.rightArm.pitch, 2, -93, Ease.OUTQUAD);
            key(a.rightArm.pitch, 7, -88, Ease.LINEAR);
            key(a.rightArm.pitch, 10, 0, Ease.INOUTSINE);
            key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
            key(a.leftArm.pitch, 2, 27, Ease.OUTQUAD);
            key(a.leftArm.pitch, 7, 25, Ease.LINEAR);
            key(a.leftArm.pitch, 10, 0, Ease.INOUTSINE);
            legs(a, 0, 0, 0);
            legs(a, 2, -58, 27);
            legs(a, 7, -55, 25);
            legs(a, 10, 0, 0);
        }));

        // Esquive de lado: rodar por el suelo hacia ese lado, hecho una bola (brazos y piernas encogidos). Boca abajo, a mitad
        // de la vuelta, se sube el cuerpo para que la cabeza no atraviese el suelo
        ANIMATIONS.put(Move.DODGE_LEFT, sideRoll("dodge_left", 1));
        ANIMATIONS.put(Move.DODGE_RIGHT, sideRoll("dodge_right", -1));

        // Esquive hacia atrás: se desliza hacia atrás algo echado atrás, con los dos brazos estirados al frente y los pies
        // un poco adelantados, como si se empujara en el aire
        ANIMATIONS.put(Move.DODGE_BACK, build("dodge_back", 10, false, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 2, 15, Ease.OUTQUAD);
            key(a.body.pitch, 7, 12, Ease.LINEAR);
            key(a.body.pitch, 10, 0, Ease.INOUTSINE);
            arms(a, 0, 0, 0);
            arms(a, 2, -75, 10);
            arms(a, 7, -78, 10);
            arms(a, 10, 0, 0);
            legs(a, 0, 0, 0);
            legs(a, 2, -15, -15);
            legs(a, 7, -12, -12);
            legs(a, 10, 0, 0);
        }));

        // Saltito atrás (esquive sin dirección): rápido, echándose un poco atrás con los brazos delante
        ANIMATIONS.put(Move.BACKSTEP, build("backstep", 7, false, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 2, 10, Ease.OUTQUAD);
            key(a.body.pitch, 7, 0, Ease.INOUTSINE);
            arms(a, 0, 0, 0);
            arms(a, 2, -40, 15);
            arms(a, 7, 0, 0);
            legs(a, 0, 0, 0);
            legs(a, 2, -15, 15);
            legs(a, 7, 0, 0);
        }));

        // Voltereta de aterrizaje: rueda hacia delante hecho una bola al tocar el suelo. Va de 360 a 0 (hacia delante),
        // como el doble salto, y sube el cuerpo a mitad de giro para que la cabeza no atraviese el suelo
        ANIMATIONS.put(Move.BREAKFALL, build("breakfall", 10, false, a -> {
            key(a.body.pitch, 0, 360, Ease.LINEAR);
            key(a.body.pitch, 9, 0, Ease.INOUTSINE);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 4, 0.45, Ease.INOUTSINE);
            key(a.body.y, 5, 0.45, Ease.LINEAR);
            key(a.body.y, 9, 0, Ease.INOUTSINE);
            arms(a, 0, 0, 0);
            arms(a, 2, -60, 15);
            arms(a, 7, -60, 15);
            arms(a, 10, 0, 0);
            legs(a, 0, 0, 0);
            legs(a, 2, -80, -80);
            legs(a, 7, -80, -80);
            legs(a, 10, 0, 0);
        }));

        // Deslizamiento: echado hacia atrás y muy bajo, la pierna derecha estirada al frente (casi horizontal), la izquierda
        // algo menos, la mano izquierda rozando el suelo un poco por detrás y abierta hacia fuera, y el brazo derecho
        // levantado al aire (casi vertical, algo abierto) para equilibrarse. Se mantiene mientras se desliza
        ANIMATIONS.put(Move.SLIDE, build("slide", 4, true, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 4, 35, Ease.OUTCUBIC);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 4, -0.55, Ease.OUTCUBIC);
            legs(a, 0, 0, 0);
            legs(a, 4, -55, -40);
            key(a.rightLeg.yaw, 0, 0, Ease.LINEAR);
            key(a.rightLeg.yaw, 4, 8, Ease.OUTCUBIC);
            key(a.leftLeg.yaw, 0, 0, Ease.LINEAR);
            key(a.leftLeg.yaw, 4, -12, Ease.OUTCUBIC);
            key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
            key(a.leftArm.pitch, 4, 50, Ease.OUTCUBIC);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 4, -25, Ease.OUTCUBIC);
            key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
            key(a.rightArm.pitch, 4, -135, Ease.OUTCUBIC);
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 4, 20, Ease.OUTCUBIC);
        }));

        // Correr por la pared en horizontal: los pies hacia la pared y la cabeza hacia fuera (el cuerpo ladeado 30°, como al
        // apoyar los pies en ella), algo inclinado adelante, corriendo en bucle con brazos y piernas alternados
        ANIMATIONS.put(Move.WALL_RUN_LEFT, wallRun("wall_run_left", 1));
        ANIMATIONS.put(Move.WALL_RUN_RIGHT, wallRun("wall_run_right", -1));

        // Correr pared arriba: inclinado hacia la pared, rodillas (piernas) muy altas y brazos estirándose hacia arriba por
        // turnos, más rápido que en horizontal
        ANIMATIONS.put(Move.WALL_RUN_UP, loop("wall_run_up", 3, 6, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 3, -20, Ease.OUTQUAD);
            key(a.body.pitch, 9, -20, Ease.LINEAR);
            runCycle(a, 3, 6, -85, -10, -170, -120);
        }));

        // Agarrado a la pared: los dos brazos arriba abiertos en diagonal (formando la parte de arriba de una X), las
        // piernas con un pie algo más alto que el otro y el cuerpo apenas inclinado hacia la pared
        ANIMATIONS.put(Move.CLIMB_HANG, build("climb_hang", 4, true, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 4, -5, Ease.OUTQUAD);
            arms(a, 0, 0, 0);
            arms(a, 4, -160, 30);
            legs(a, 0, 0, 0);
            legs(a, 4, -12, 6);
        }));

        // Moviéndose agarrado: el brazo del lado hacia el que va se estira más hacia fuera y el otro lo sigue, en bucle;
        // las piernas se alternan un poco
        ANIMATIONS.put(Move.CLIMB_SHIMMY_LEFT, shimmy("climb_shimmy_left", 1));
        ANIMATIONS.put(Move.CLIMB_SHIMMY_RIGHT, shimmy("climb_shimmy_right", -1));

        // Impulso al escalar: desde la X, los brazos se juntan arriba hasta quedar rectos y luego bajan (solo suben y bajan,
        // como al tirar del cuerpo hacia arriba). Las piernas empujan. La pose final se queda hasta volver a agarrarse
        ANIMATIONS.put(Move.CLIMB_UP, build("climb_up", 6, true, a -> {
            key(a.body.pitch, 0, -5, Ease.LINEAR);
            key(a.body.pitch, 6, -5, Ease.LINEAR);
            arms(a, 0, -160, 30);
            arms(a, 2, -180, 0);
            arms(a, 6, -50, 0);
            legs(a, 0, -12, 6);
            legs(a, 2, -35, -5);
            legs(a, 6, 0, 0);
        }));

        // Caída fuerte (Ocarina of Time): de golpe muy bajo y echado hacia delante, la mano derecha apoyada en el suelo, la
        // izquierda algo atrás y la cabeza gacha; las piernas separadas (derecha delante, izquierda atrás: sin rodillas, es la
        // forma de bajar tanto sin que los pies atraviesen el suelo). Aguanta y en el último tercio se levanta despacio.
        // Con el cuerpo echado 50° adelante: brazo derecho -55 = casi vertical hacia el suelo; piernas -112 / 12 = ±62°
        ANIMATIONS.put(Move.HARD_LANDING, build("hard_landing", 24, false, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 2, -50, Ease.OUTCUBIC);
            key(a.body.pitch, 16, -45, Ease.LINEAR);
            key(a.body.pitch, 24, 0, Ease.INOUTSINE);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 2, -0.35, Ease.OUTCUBIC);
            key(a.body.y, 16, -0.33, Ease.LINEAR);
            key(a.body.y, 24, 0, Ease.INOUTSINE);
            key(a.head.pitch, 0, 0, Ease.LINEAR);
            key(a.head.pitch, 2, 20, Ease.OUTCUBIC);
            key(a.head.pitch, 16, 20, Ease.LINEAR);
            key(a.head.pitch, 24, 0, Ease.INOUTSINE);
            key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
            key(a.rightArm.pitch, 2, -55, Ease.OUTCUBIC);
            key(a.rightArm.pitch, 16, -50, Ease.LINEAR);
            key(a.rightArm.pitch, 24, 0, Ease.INOUTSINE);
            key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
            key(a.leftArm.pitch, 2, -30, Ease.OUTCUBIC);
            key(a.leftArm.pitch, 16, -28, Ease.LINEAR);
            key(a.leftArm.pitch, 24, 0, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 2, -20, Ease.OUTCUBIC);
            key(a.leftArm.roll, 24, 0, Ease.INOUTSINE);
            legs(a, 0, 0, 0);
            legs(a, 2, -112, 12);
            legs(a, 16, -108, 15);
            legs(a, 24, 0, 0);
        }));

        // Deslizarse pared abajo: de cara a la pared, algo inclinado hacia ella, los dos brazos estirados hacia arriba y
        // apoyados en ella (abiertos), que bajan y suben por turnos como si fuera frenando con las manos; los pies algo
        // adelantados, empujando contra la pared. En bucle mientras dura
        ANIMATIONS.put(Move.WALL_SLIDE, loop("wall_slide", 3, 8, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 3, -8, Ease.OUTQUAD);
            key(a.body.pitch, 11, -8, Ease.LINEAR);
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 3, 22, Ease.OUTQUAD);
            key(a.rightArm.roll, 11, 22, Ease.LINEAR);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 3, -22, Ease.OUTQUAD);
            key(a.leftArm.roll, 11, -22, Ease.LINEAR);
            key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
            key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
            for (int tick : new int[] { 3, 7, 11 }) {
                boolean first = tick != 7;
                key(a.rightArm.pitch, tick, first ? -152 : -138, Ease.INOUTSINE);
                key(a.leftArm.pitch, tick, first ? -138 : -152, Ease.INOUTSINE);
            }
            legs(a, 0, 0, 0);
            legs(a, 3, -25, -10);
            legs(a, 11, -25, -10);
        }));

        // Final de la zambullida: al tocar el suelo sigue girando hacia delante hecho una bola hasta quedar de pie.
        // Empieza justo en la pose de la zambullida (cuerpo a -75, que es lo mismo que 285) y baja hasta 0: así gira hacia
        // delante y termina en 0, sin "desgirar" al fundirse con la pose normal. A mitad (boca abajo) sube el cuerpo para que
        // la cabeza no atraviese el suelo
        ANIMATIONS.put(Move.DIVE_ROLL, build("dive_roll", 10, false, a -> {
            key(a.body.pitch, 0, 285, Ease.LINEAR);
            key(a.body.pitch, 9, 0, Ease.INOUTSINE);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 3, 0.45, Ease.INOUTSINE);
            key(a.body.y, 5, 0.45, Ease.LINEAR);
            key(a.body.y, 9, 0, Ease.INOUTSINE);
            arms(a, 0, -170, 6);
            arms(a, 2, -60, 15);
            arms(a, 7, -60, 15);
            arms(a, 10, 0, 0);
            legs(a, 0, 8, 8);
            legs(a, 2, -80, -80);
            legs(a, 7, -80, -80);
            legs(a, 10, 0, 0);
        }));

        // Salto desde la pared: brazos arriba y piernas encogidas un momento
        ANIMATIONS.put(Move.WALL_JUMP, build("wall_jump", 8, false, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 2, -15, Ease.OUTQUAD);
            key(a.body.pitch, 8, 0, Ease.INOUTSINE);
            arms(a, 0, 0, 0);
            arms(a, 2, -150, 20);
            arms(a, 8, 0, 0);
            legs(a, 0, 0, 0);
            legs(a, 2, -50, -10);
            legs(a, 8, 0, 0);
        }));
    }

    // side = 1 hacia la izquierda, -1 hacia la derecha. El roll de cada brazo hacia fuera es positivo en el derecho y
    // negativo en el izquierdo. Empieza en la pose de agarrado para enlazar con ella
    private static KeyframeAnimation shimmy(String name, int side) {
        return loop(name, 2, 10, a -> {
            key(a.body.pitch, 0, -5, Ease.LINEAR);
            key(a.body.pitch, 12, -5, Ease.LINEAR);
            arms(a, 0, -160, 30);
            // El brazo que va delante (el del lado del movimiento) y el que lo sigue
            KeyframeAnimation.StateCollection lead = side > 0 ? a.leftArm : a.rightArm;
            KeyframeAnimation.StateCollection trail = side > 0 ? a.rightArm : a.leftArm;
            int leadOut = side > 0 ? -1 : 1;
            int trailOut = -leadOut;
            for (int tick : new int[] { 2, 7, 12 }) {
                boolean reaching = tick != 7;
                key(lead.roll, tick, leadOut * (reaching ? 50 : 25), Ease.INOUTSINE);
                key(lead.pitch, tick, reaching ? -165 : -158, Ease.INOUTSINE);
                key(trail.roll, tick, trailOut * (reaching ? 15 : 40), Ease.INOUTSINE);
                key(trail.pitch, tick, reaching ? -155 : -162, Ease.INOUTSINE);
            }
            legs(a, 0, -12, 6);
            legs(a, 2, -12, 6);
            legs(a, 7, 6, -12);
            legs(a, 12, -12, 6);
        });
    }

    // side = 1 con la pared a la izquierda, -1 a la derecha. roll negativo = ladeado a la derecha (cabeza a la derecha,
    // pies a la izquierda, hacia la pared)
    private static KeyframeAnimation wallRun(String name, int side) {
        return loop(name, 3, 8, a -> {
            key(a.body.roll, 0, 0, Ease.LINEAR);
            key(a.body.roll, 3, -30 * side, Ease.OUTQUAD);
            key(a.body.roll, 11, -30 * side, Ease.LINEAR);
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 3, -10, Ease.OUTQUAD);
            key(a.body.pitch, 11, -10, Ease.LINEAR);
            runCycle(a, 3, 8, -50, 30, -45, 35);
        });
    }

    // Una zancada completa en bucle desde "start", que dura "cycle" ticks: a mitad, piernas y brazos se intercambian.
    // legFront/legBack y armFront/armBack son los pitch de cada extremo; el brazo derecho va con la pierna izquierda
    private static void runCycle(KeyframeAnimation.AnimationBuilder a, int start, int cycle, double legFront, double legBack,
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
    private static KeyframeAnimation loop(String name, int intro, int cycle, Pose pose) {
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

    private MoveAnimations() {
    }

    public static KeyframeAnimation get(Move move) {
        return ANIMATIONS.get(move);
    }

    // Duración en ticks (en las que se mantienen hasta aterrizar, lo que tarda en llegar a la pose final)
    public static int lengthTicks(Move move) {
        KeyframeAnimation animation = ANIMATIONS.get(move);
        return animation == null ? 0 : animation.endTick;
    }

    // ¿Empieza girando de golpe? (el giro y la voltereta no pueden fundirse al empezar: arrancan en -360/360, que se ve
    // igual que 0, pero un fundido pasaría por los ángulos intermedios y se vería un giro raro)
    public static boolean startsWithSpin(Move move) {
        return move == Move.DASH_LEFT || move == Move.DASH_RIGHT || move == Move.DOUBLE_JUMP || move == Move.BACK_HANDSPRING
                || move == Move.DODGE_LEFT || move == Move.DODGE_RIGHT || move == Move.BREAKFALL || move == Move.DIVE_ROLL;
    }

    // side = 1 hacia la izquierda, -1 hacia la derecha. Como el giro del dash de lado, va de -360 a 0 para terminar en 0
    private static KeyframeAnimation sideRoll(String name, int side) {
        return build(name, 10, false, a -> {
            key(a.body.roll, 0, -360 * side, Ease.LINEAR);
            key(a.body.roll, 9, 0, Ease.INOUTSINE);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 4, 0.45, Ease.INOUTSINE);
            key(a.body.y, 5, 0.45, Ease.LINEAR);
            key(a.body.y, 9, 0, Ease.INOUTSINE);
            arms(a, 0, 0, 0);
            arms(a, 2, -60, 10);
            arms(a, 7, -60, 10);
            arms(a, 10, 0, 0);
            legs(a, 0, 0, 0);
            legs(a, 2, -70, -70);
            legs(a, 7, -70, -70);
            legs(a, 10, 0, 0);
        });
    }

    // side = 1 hacia la izquierda, -1 hacia la derecha
    private static KeyframeAnimation sideSpin(String name, int side) {
        return build(name, 10, false, a -> {
            key(a.body.yaw, 0, -360 * side, Ease.LINEAR);
            key(a.body.yaw, 9, 0, Ease.OUTCUBIC);
            key(a.body.roll, 0, 0, Ease.LINEAR);
            key(a.body.roll, 3, 15 * side, Ease.OUTQUAD);
            key(a.body.roll, 10, 0, Ease.INOUTSINE);
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 3, 35, Ease.OUTQUAD);
            key(a.rightArm.roll, 10, 0, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 3, -35, Ease.OUTQUAD);
            key(a.leftArm.roll, 10, 0, Ease.INOUTSINE);
        });
    }

    // Los dos brazos a la vez, con el mismo pitch; "spread" los abre hacia fuera (grados) para que no se vean como uno solo
    private static void arms(KeyframeAnimation.AnimationBuilder a, int tick, double pitch, double spread) {
        key(a.rightArm.pitch, tick, pitch, Ease.INOUTSINE);
        key(a.leftArm.pitch, tick, pitch, Ease.INOUTSINE);
        key(a.rightArm.roll, tick, spread, Ease.INOUTSINE);
        key(a.leftArm.roll, tick, -spread, Ease.INOUTSINE);
    }

    private static void legs(KeyframeAnimation.AnimationBuilder a, int tick, double rightPitch, double leftPitch) {
        key(a.rightLeg.pitch, tick, rightPitch, Ease.INOUTSINE);
        key(a.leftLeg.pitch, tick, leftPitch, Ease.INOUTSINE);
    }

    private interface Pose {
        void define(KeyframeAnimation.AnimationBuilder builder);
    }

    // hold = la última pose se queda fija (en bucle) hasta que MoveAnimator corte la animación al aterrizar
    private static KeyframeAnimation build(String name, int lengthTicks, boolean hold, Pose pose) {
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
    private static void key(State axis, int tick, double degrees, Ease ease) {
        axis.setEnabled(true);
        axis.addKeyFrame(tick, (float) degrees, ease, 0, true);
        lastValues.put(axis, (float) degrees);
    }
}
