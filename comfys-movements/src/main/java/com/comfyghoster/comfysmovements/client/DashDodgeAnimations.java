package com.comfyghoster.comfysmovements.client;

import static com.comfyghoster.comfysmovements.client.AnimKit.*;

import java.util.Map;

import com.comfyghoster.comfysmovements.Move;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;

// Animaciones del DASH, el ESQUIVE y las volteretas: dash de lado/delante/atrás, salto largo, zambullida y clavado, doble salto y
// mortal hacia atrás, voltereta con las manos, esquives (plancha, rodar, atrás, saltito), voltereta de aterrizaje, deslizamiento y
// la voltereta del final de la zambullida. Las piezas comunes (build, key, arms...) están en AnimKit; se juntan en MoveAnimations
final class DashDodgeAnimations {
    private static final Map<Move, KeyframeAnimation> ANIMATIONS = MoveAnimations.ANIMATIONS;

    private DashDodgeAnimations() {
    }

    // Lo llama MoveAnimations al cargarse (una vez)
    static void register() {
        groundPound();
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

        // Doble salto: un impulso hacia arriba sacando pecho. Se encoge un instante (brazos un poco arriba y adelante,
        // piernas recogidas) y empuja el aire hacia abajo: el pecho se abre hacia arriba (el cuerpo se arquea un poco
        // hacia atrás), los brazos quedan estirados en diagonal hacia abajo y hacia fuera, y las piernas juntas y estiradas
        // hacia abajo (una algo más atrás). Se mantiene mientras sube y vuelve a la pose normal. Con WindFx: las rachas de
        // viento salen de las manos
        ANIMATIONS.put(Move.DOUBLE_JUMP, build("double_jump", 14, false, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 1, -8, Ease.OUTQUAD);
            key(a.body.pitch, 4, 18, Ease.OUTCUBIC);
            key(a.body.pitch, 9, 13, Ease.LINEAR);
            key(a.body.pitch, 14, 0, Ease.INOUTSINE);
            arms(a, 0, 0, 0);
            arms(a, 1, -35, 15);
            arms(a, 4, 18, 50);
            arms(a, 9, 15, 45);
            arms(a, 14, 0, 0);
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 1, -25, Ease.OUTQUAD);
            key(a.rightLeg.pitch, 4, 12, Ease.OUTCUBIC);
            key(a.rightLeg.pitch, 9, 10, Ease.LINEAR);
            key(a.rightLeg.pitch, 14, 0, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 1, -12, Ease.OUTQUAD);
            key(a.leftLeg.pitch, 4, 22, Ease.OUTCUBIC);
            key(a.leftLeg.pitch, 9, 18, Ease.LINEAR);
            key(a.leftLeg.pitch, 14, 0, Ease.INOUTSINE);
            // Se encoge del todo (rodillas y codos recogidos) y se estira al empujar el aire
            knees(a, 0, 0, 0);
            knees(a, 1, 85, 85);
            knees(a, 4, 10, 18);
            knees(a, 9, 12, 20);
            knees(a, 14, 0, 0);
            elbows(a, 0, 0, 0);
            elbows(a, 1, 70, 70);
            elbows(a, 4, 8, 8);
            elbows(a, 14, 0, 0);
        }));

        // Voltereta hacia atrás con las manos (estilo Naruto Ninja Storm): se echa hacia atrás subiendo los brazos, queda boca
        // abajo con las manos en el suelo (tick 5, a la vez que el empujón de DashMove.HANDS_DOWN_TICK), pasa las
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

        // Esquive hacia delante: voltereta en plancha. Se tira hacia delante con los dos brazos estirados al frente (casi
        // horizontal, como en plancha), apoya las manos en el suelo, rueda hecho una bola (piernas y brazos encogidos) y se
        // levanta. La misma voltereta que el empujón del derribado de Comfy's Combat (DownedRoll), pero empezando de pie.
        // El cuerpo va de 360 a 0 (hacia delante), como las demás volteretas: así termina en 0 sin "desgirar". Ángulos de
        // la pieza = ángulo que se ve MÁS la inclinación del cuerpo (p. ej. a 280, o sea -80, unos brazos que se ven a -100,
        // al frente, llevan -180). La altura del cuerpo (body.y) sigue a cada fase: boca abajo se sube (si no, la cabeza
        // atravesaría el suelo) y al rodar sobre la espalda la cadera baja casi hasta el suelo
        ANIMATIONS.put(Move.DODGE_FORWARD, build("dodge_forward", 16, false, AnimKit::diveRoll));

        // Esquive de lado: la MISMA voltereta en plancha, pero hacia ese lado: el cuerpo se gira 90° hacia allí al tirarse
        // (en los dos primeros ticks), rueda y, al incorporarse, vuelve a mirar al frente
        ANIMATIONS.put(Move.DODGE_LEFT, build("dodge_left", 16, false, a -> sideDiveRoll(a, 1)));
        ANIMATIONS.put(Move.DODGE_RIGHT, build("dodge_right", 16, false, a -> sideDiveRoll(a, -1)));

        // Mortal hacia atrás: tras saltar de una pared, saltar otra vez yendo hacia atrás (S). Echa los brazos arriba, da
        // una vuelta entera hacia atrás hecho una bola (piernas y brazos recogidos) y se abre al terminar. Va de -360 a 0 (hacia
        // atrás), como la voltereta con las manos. A mitad (boca abajo) se sube un poco el cuerpo
        ANIMATIONS.put(Move.WALL_BACKFLIP, build("wall_backflip", 12, false, a -> {
            key(a.body.pitch, 0, -360, Ease.LINEAR);
            key(a.body.pitch, 2, -335, Ease.OUTQUAD);
            key(a.body.pitch, 6, -180, Ease.LINEAR);
            key(a.body.pitch, 10, -25, Ease.OUTQUAD);
            key(a.body.pitch, 12, 0, Ease.INOUTSINE);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 6, 0.25, Ease.INOUTSINE);
            key(a.body.y, 12, 0, Ease.INOUTSINE);
            arms(a, 0, 0, 0);
            arms(a, 2, -165, 15);
            arms(a, 4, -70, 20);
            arms(a, 8, -70, 20);
            arms(a, 12, 0, 0);
            legs(a, 0, 0, 0);
            legs(a, 2, -20, 10);
            legs(a, 4, -85, -85);
            legs(a, 8, -85, -85);
            legs(a, 12, 0, 0);
        }));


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
            key(a.body.pitch, 4, 62, Ease.OUTCUBIC);
            key(a.body.y, 0, 0, Ease.LINEAR);
            // (la cadera casi en el suelo; FloorGuard sube lo que falte para que nada lo atraviese)
            key(a.body.y, 4, -0.57, Ease.OUTCUBIC);
            // (giro y ladeo a cero: Minecraft cree que va agachado y el agachado en sigilo de Comfy's Animations se colaba por debajo)
            for (int tick = 0; tick <= 4; tick += 4) {
                key(a.body.yaw, tick, 0, Ease.LINEAR);
                key(a.body.roll, tick, 0, Ease.LINEAR);
            }
            legs(a, 0, 0, 0);
            legs(a, 4, -27, -54);
            // Rodillas propias, por lo mismo: la derecha casi recta y la izquierda recogida, con el pie apoyado
            knees(a, 0, 0, 0);
            knees(a, 4, 8, 66);
            key(a.rightLeg.yaw, 0, 0, Ease.LINEAR);
            key(a.rightLeg.yaw, 4, 8, Ease.OUTCUBIC);
            key(a.leftLeg.yaw, 0, 0, Ease.LINEAR);
            key(a.leftLeg.yaw, 4, -12, Ease.OUTCUBIC);
            key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
            key(a.leftArm.pitch, 4, 85, Ease.OUTCUBIC);
            elbows(a, 0, 0, 0);
            elbows(a, 4, 20, 30);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 4, -83, Ease.OUTCUBIC);
            key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
            key(a.rightArm.pitch, 4, -115, Ease.OUTCUBIC);
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 4, 65, Ease.OUTCUBIC);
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

    // EL TRASERO AL SUELO: una voltereta hacia delante hecho una bola, en el sitio, que se abre en la pose de caer sentado (el trasero abajo, las piernas
    // al frente y arriba, los brazos en alto); y el golpe: sentado en el suelo, rebota un poco y se levanta
    private static void groundPound() {
        int spin = GroundPound.SPIN_TICKS;
        ANIMATIONS.put(Move.GROUND_POUND, build("ground_pound", spin + 3, true, a -> {
            key(a.body.pitch, 0, 360, Ease.INOUTSINE);
            key(a.body.pitch, spin, 14, Ease.OUTQUAD);
            key(a.body.pitch, spin + 3, 10, Ease.INOUTSINE);
            key(a.head.pitch, 0, 0, Ease.LINEAR);
            key(a.head.pitch, 2, 35, Ease.INOUTSINE);
            key(a.head.pitch, spin, 10, Ease.INOUTSINE);
            arms(a, 0, 0, 0);
            arms(a, 2, -85, -6);
            arms(a, spin - 2, -85, -6);
            arms(a, spin + 1, -150, 32);
            arms(a, spin + 3, -142, 38);
            elbows(a, 0, 0, 0);
            elbows(a, 2, 70, 70);
            elbows(a, spin - 2, 70, 70);
            elbows(a, spin + 1, 25, 25);
            legs(a, 0, 0, 0);
            legs(a, 2, -115, -110);
            legs(a, spin, -100, -96);
            legs(a, spin + 3, -98, -94);
            knees(a, 0, 0, 0);
            knees(a, 2, 130, 130);
            knees(a, spin - 1, 120, 120);
            knees(a, spin + 2, 38, 46);
        }));
        ANIMATIONS.put(Move.GROUND_POUND_LAND, build("ground_pound_land", 17, false, a -> {
            key(a.body.pitch, 0, 10, Ease.OUTQUAD);
            key(a.body.pitch, 3, 2, Ease.OUTQUAD);
            key(a.body.pitch, 8, 6, Ease.INOUTSINE);
            key(a.body.pitch, 12, -16, Ease.INOUTSINE);
            key(a.body.pitch, 17, 0, Ease.INOUTSINE);
            // (la cadera llega al suelo, rebota y se queda; luego sube con las piernas)
            key(a.body.y, 0, -0.56, Ease.OUTQUAD);
            key(a.body.y, 1, -0.6, Ease.OUTQUAD);
            key(a.body.y, 3, -0.5, Ease.INOUTSINE);
            key(a.body.y, 5, -0.6, Ease.LINEAR);
            key(a.body.y, 8, -0.6, Ease.INOUTSINE);
            key(a.body.y, 12, -0.3, Ease.INOUTSINE);
            key(a.body.y, 17, 0, Ease.INOUTSINE);
            arms(a, 0, -142, 38);
            arms(a, 2, -40, 62);
            arms(a, 5, -8, 40);
            arms(a, 8, 8, 30);
            arms(a, 12, -24, 14);
            arms(a, 17, 0, 0);
            elbows(a, 0, 25, 25);
            elbows(a, 5, 10, 10);
            elbows(a, 12, 30, 30);
            elbows(a, 17, 0, 0);
            legs(a, 0, -98, -94);
            legs(a, 3, -84, -80);
            legs(a, 5, -90, -86);
            legs(a, 8, -90, -86);
            legs(a, 12, -62, -40);
            legs(a, 17, 0, 0);
            knees(a, 0, 38, 46);
            knees(a, 3, 12, 20);
            knees(a, 8, 16, 26);
            knees(a, 12, 96, 72);
            knees(a, 17, 0, 0);
        }));
    }
}
