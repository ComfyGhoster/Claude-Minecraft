package com.comfyghoster.comfysmovements.client;

import static com.comfyghoster.comfysmovements.client.AnimKit.*;

import java.util.Map;

import com.comfyghoster.comfysmovements.Move;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;

// Animaciones de PAREDES: correr por la pared (de lado y hacia arriba), agarrarse y desplazarse (shimmy), colgar de una orilla,
// subirse a ella, deslizarse pared abajo, saltos entre paredes y el salto libre desde la pared
final class WallAnimations {
    private static final Map<Move, KeyframeAnimation> ANIMATIONS = MoveAnimations.ANIMATIONS;

    private WallAnimations() {
    }

    // Lo llama MoveAnimations al cargarse (una vez)
    static void register() {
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

        // COLGADO DE UNA ORILLA: los dos brazos estirados hacia ARRIBA en V (abiertos ~22 grados cada uno, codos casi rectos, manos sobre
        // el borde), el cuerpo recto colgando debajo y las piernas sueltas con un balanceo lento (en bucle)
        ANIMATIONS.put(Move.LEDGE_HANG, loop("ledge_hang", 4, 40, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 4, 0, Ease.LINEAR);
            arms(a, 0, 0, 0);
            arms(a, 4, -170, 43);
            elbows(a, 0, 0, 0);
            elbows(a, 4, 2, 2);
            // Balanceo de las piernas: adelante y atrás alternas, despacio, con las rodillas apenas dobladas
            legs(a, 0, 0, 0);
            legs(a, 4, -6, 4);
            legs(a, 24, 4, -6);
            legs(a, 44, -6, 4);
            knees(a, 0, 0, 0);
            knees(a, 4, 8, 12);
            knees(a, 24, 12, 8);
            knees(a, 44, 8, 12);
            key(a.body.roll, 4, 0, Ease.LINEAR);
            key(a.body.roll, 24, 2, Ease.INOUTSINE);
            key(a.body.roll, 44, 0, Ease.INOUTSINE);
        }));
        ANIMATIONS.put(Move.LEDGE_SHIMMY_LEFT, ledgeShimmy("ledge_shimmy_left", 1));
        ANIMATIONS.put(Move.LEDGE_SHIMMY_RIGHT, ledgeShimmy("ledge_shimmy_right", -1));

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

        // Subirse a la orilla, con las dos manos. Va a la par que la subida (ClimbController sube al jugador 0,3 bloques por
        // tick, pegado a la pared): las manos se quedan apoyadas arriba de la orilla mientras el cuerpo sube, así que los
        // brazos van girando de arriba a abajo:
        // - 0: colgado, las dos manos arriba sobre la orilla
        // - 2: los hombros llegan a la orilla: tira de sí con los antebrazos al frente, apoyados encima; sube la rodilla derecha
        // - 4: la cadera llega a la orilla: se echa sobre ella y empuja hacia abajo con los brazos rectos; la rodilla derecha,
        //      ya encima de la orilla
        // - 6: termina de empujar (brazos estirados un poco hacia atrás) y sube la otra pierna
        // - 8: casi de pie encima. Se queda así hasta que llega arriba (CLIMB_END) y se funde con la pose normal
        // Ángulo que se ve = el de la pieza MENOS la inclinación del cuerpo (a -25, unos brazos a -35 se ven casi rectos abajo)
        ANIMATIONS.put(Move.LEDGE_MANTLE, build("ledge_mantle", 8, true, a -> {
            key(a.body.pitch, 0, -5, Ease.LINEAR);
            key(a.body.pitch, 2, -12, Ease.INOUTSINE);
            key(a.body.pitch, 4, -25, Ease.INOUTSINE);
            key(a.body.pitch, 6, -18, Ease.INOUTSINE);
            key(a.body.pitch, 8, -8, Ease.INOUTSINE);
            arms(a, 0, -170, 15);
            arms(a, 2, -105, 12);
            arms(a, 4, -35, 10);
            arms(a, 6, 10, 8);
            arms(a, 8, 5, 5);
            legs(a, 0, -12, 6);
            legs(a, 2, -45, 8);
            legs(a, 4, -85, 15);
            legs(a, 6, -55, -20);
            legs(a, 8, -10, -5);
        }));

        // Deslizarse pared abajo (clic derecho en el aire junto a una pared): pegado a ella, UNA mano (la derecha) estirada en
        // vertical hacia arriba con la palma apoyada en la pared, frenando (tiembla un poco con el roce); la otra suelta, algo abierta
        // y relajada; las piernas algo recogidas (rodillas dobladas), con los pies rozando la pared. En bucle mientras dura
        ANIMATIONS.put(Move.WALL_SLIDE, loop("wall_slide", 3, 8, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 3, -6, Ease.OUTQUAD);
            key(a.body.pitch, 11, -6, Ease.LINEAR);
            key(a.body.roll, 0, 0, Ease.LINEAR);
            key(a.body.roll, 3, -4, Ease.OUTQUAD);
            key(a.body.roll, 11, -4, Ease.LINEAR);
            // Mano en la pared: casi vertical, con un temblor leve
            key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
            key(a.rightArm.pitch, 3, -172, Ease.OUTQUAD);
            key(a.rightArm.pitch, 7, -168, Ease.INOUTSINE);
            key(a.rightArm.pitch, 11, -172, Ease.INOUTSINE);
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 3, 8, Ease.OUTQUAD);
            key(a.rightArm.roll, 11, 8, Ease.LINEAR);
            key(a.rightArm.bend, 0, 0, Ease.LINEAR);
            key(a.rightArm.bend, 3, -10, Ease.OUTQUAD);
            key(a.rightArm.bend, 11, -10, Ease.LINEAR);
            // La otra, suelta y algo abierta, balanceándose un poco
            key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
            key(a.leftArm.pitch, 3, -25, Ease.OUTQUAD);
            key(a.leftArm.pitch, 7, -35, Ease.INOUTSINE);
            key(a.leftArm.pitch, 11, -25, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 3, -28, Ease.OUTQUAD);
            key(a.leftArm.roll, 11, -28, Ease.LINEAR);
            key(a.leftArm.bend, 0, 0, Ease.LINEAR);
            key(a.leftArm.bend, 3, -30, Ease.OUTQUAD);
            key(a.leftArm.bend, 11, -30, Ease.LINEAR);
            // Piernas recogidas
            legs(a, 0, 0, 0);
            legs(a, 3, -32, -18);
            legs(a, 11, -32, -18);
            knees(a, 0, 0, 0);
            knees(a, 3, 45, 30);
            knees(a, 11, 45, 30);
        }));

        // SALTO ENTRE PAREDES (dos versiones que se alternan al encadenarlos): impulso con un pie contra la pared (esa pierna se estira
        // empujando, la otra recogida con la rodilla al pecho), el torso y la cabeza giran hacia la nueva dirección, los brazos se abren
        // y luego se recogen, con un medio giro lateral en el aire; al final queda recogido para enlazar con el siguiente deslizamiento
        ANIMATIONS.put(Move.WALL_JUMP, wallKick("wall_jump", 1));
        ANIMATIONS.put(Move.WALL_JUMP_ALT, wallKick("wall_jump_alt", -1));

        // SALTO LIBRE DESDE LA PARED (enganchado + Espacio): se encoge contra la pared (rodillas al pecho), empuja con las dos piernas
        // estirándolas, el cuerpo gira un poco y se abre, los brazos suben por encima de la cabeza (al saltar a lo largo de la pared
        // vuelven a buscarla); luego se recoge para volver a engancharse o caer
        ANIMATIONS.put(Move.CLING_JUMP, build("cling_jump", 10, false, a -> {
            key(a.body.pitch, 0, -10, Ease.LINEAR);
            key(a.body.pitch, 2, -22, Ease.OUTQUAD);
            key(a.body.pitch, 5, 8, Ease.INOUTSINE);
            key(a.body.pitch, 10, 0, Ease.INOUTSINE);
            key(a.body.yaw, 0, 0, Ease.LINEAR);
            key(a.body.yaw, 4, 18, Ease.INOUTSINE);
            key(a.body.yaw, 10, 0, Ease.INOUTSINE);
            arms(a, 0, -150, 25);
            arms(a, 2, -95, 35);
            arms(a, 5, -175, 20);
            arms(a, 10, -150, 25);
            elbows(a, 0, 20, 20);
            elbows(a, 2, 70, 70);
            elbows(a, 5, 5, 5);
            elbows(a, 10, 20, 20);
            legs(a, 0, -20, -20);
            legs(a, 2, -85, -75);
            legs(a, 4, 15, 20);
            legs(a, 7, -10, -25);
            legs(a, 10, -15, -15);
            knees(a, 0, 30, 30);
            knees(a, 2, 110, 100);
            knees(a, 4, 5, 5);
            knees(a, 7, 40, 25);
            knees(a, 10, 25, 25);
        }));
    }

    // El salto entre paredes. side = 1: empuja con la pierna derecha y gira hacia la izquierda; -1 al revés
    private static KeyframeAnimation wallKick(String name, int side) {
        return build(name, 14, false, a -> {
            KeyframeAnimation.StateCollection pushLeg = side > 0 ? a.rightLeg : a.leftLeg;
            KeyframeAnimation.StateCollection tuckLeg = side > 0 ? a.leftLeg : a.rightLeg;
            // Torso: se encoge al empujar, gira hacia la nueva dirección y da medio giro lateral (roll) en el aire
            key(a.body.pitch, 0, -18, Ease.LINEAR);
            key(a.body.pitch, 2, -28, Ease.OUTQUAD);
            key(a.body.pitch, 6, 6, Ease.INOUTSINE);
            key(a.body.pitch, 14, -4, Ease.INOUTSINE);
            key(a.body.yaw, 0, 0, Ease.LINEAR);
            key(a.body.yaw, 3, side * 25, Ease.OUTQUAD);
            key(a.body.yaw, 8, side * 40, Ease.INOUTSINE);
            key(a.body.yaw, 14, 0, Ease.INOUTSINE);
            key(a.body.roll, 0, 0, Ease.LINEAR);
            key(a.body.roll, 3, side * 10, Ease.OUTQUAD);
            key(a.body.roll, 8, side * 35, Ease.INOUTSINE);
            key(a.body.roll, 14, 0, Ease.INOUTSINE);
            key(a.head.yaw, 0, 0, Ease.LINEAR);
            key(a.head.yaw, 3, side * 20, Ease.OUTQUAD);
            key(a.head.yaw, 14, 0, Ease.INOUTSINE);
            // Brazos: abiertos tras el impulso, luego recogidos ante el pecho para la llegada
            key(a.rightArm.pitch, 0, -40, Ease.LINEAR);
            key(a.leftArm.pitch, 0, -40, Ease.LINEAR);
            key(a.rightArm.pitch, 3, -110, Ease.OUTQUAD);
            key(a.leftArm.pitch, 3, -70, Ease.OUTQUAD);
            key(a.rightArm.roll, 0, 10, Ease.LINEAR);
            key(a.leftArm.roll, 0, -10, Ease.LINEAR);
            key(a.rightArm.roll, 4, 75, Ease.INOUTSINE);
            key(a.leftArm.roll, 4, -75, Ease.INOUTSINE);
            key(a.rightArm.pitch, 9, -60, Ease.INOUTSINE);
            key(a.leftArm.pitch, 9, -60, Ease.INOUTSINE);
            key(a.rightArm.roll, 10, 20, Ease.INOUTSINE);
            key(a.leftArm.roll, 10, -20, Ease.INOUTSINE);
            key(a.rightArm.pitch, 14, -35, Ease.INOUTSINE);
            key(a.leftArm.pitch, 14, -35, Ease.INOUTSINE);
            key(a.rightArm.roll, 14, 12, Ease.INOUTSINE);
            key(a.leftArm.roll, 14, -12, Ease.INOUTSINE);
            elbows(a, 0, 30, 30);
            elbows(a, 4, 10, 10);
            elbows(a, 10, 80, 80);
            elbows(a, 14, 40, 40);
            // Piernas: la que empuja se estira hacia atrás contra la pared; la otra se recoge con la rodilla al pecho
            key(pushLeg.pitch, 0, -30, Ease.LINEAR);
            key(pushLeg.pitch, 2, 35, Ease.OUTQUAD);
            key(pushLeg.pitch, 7, 20, Ease.INOUTSINE);
            key(pushLeg.pitch, 14, -25, Ease.INOUTSINE);
            key(tuckLeg.pitch, 0, -40, Ease.LINEAR);
            key(tuckLeg.pitch, 2, -85, Ease.OUTQUAD);
            key(tuckLeg.pitch, 8, -60, Ease.INOUTSINE);
            key(tuckLeg.pitch, 14, -30, Ease.INOUTSINE);
            key(pushLeg.bend, 0, 60, Ease.LINEAR);
            key(pushLeg.bend, 2, 0, Ease.OUTQUAD);
            key(pushLeg.bend, 8, 20, Ease.INOUTSINE);
            key(pushLeg.bend, 14, 40, Ease.INOUTSINE);
            key(tuckLeg.bend, 0, 60, Ease.LINEAR);
            key(tuckLeg.bend, 2, 115, Ease.OUTQUAD);
            key(tuckLeg.bend, 14, 50, Ease.INOUTSINE);
        });
    }

    // side = 1 hacia la izquierda, -1 hacia la derecha. El roll de cada brazo hacia fuera es positivo en el derecho y
    // negativo en el izquierdo. Empieza en la pose de agarrado para enlazar con ella
    // Desplazarse enganchado ("shimmy"), ciclo de 12 ticks a partir del tick 2:
    // - tick 2-4: la mano de DELANTE (la del lado al que va) se suelta, se estira hacia ese lado con el codo algo doblado y se apoya
    // - tick 5-7: la cadera se balancea hacia ese lado (el cuerpo se ladea y se desplaza), la pierna de delante da un paso corto
    // - tick 8-10: la mano de DETRÁS se suelta y se acerca a la otra (codo muy doblado), y la otra pierna sigue
    // - tick 11-14: la cadera vuelve al centro y se repite
    // Con codos y rodillas doblados (bendy-lib). La inercia al empezar/parar la da la mezcla suave entre poses
    // Moverse de lado COLGADO DE UNA ORILLA sin perder la V: la mano de delante se suelta un instante (baja un poco y dobla el codo),
    // se abre algo más hacia el lado y vuelve a agarrarse arriba; luego la de detrás la sigue. El cuerpo cuelga recto y se balancea hacia
    // el lado del movimiento; las piernas sueltas oscilan
    private static KeyframeAnimation ledgeShimmy(String name, int side) {
        return loop(name, 2, 12, a -> {
            KeyframeAnimation.StateCollection lead = side > 0 ? a.leftArm : a.rightArm;
            KeyframeAnimation.StateCollection trail = side > 0 ? a.rightArm : a.leftArm;
            // Roll hacia fuera: positivo en el brazo derecho, negativo en el izquierdo
            int leadOut = side > 0 ? -1 : 1;
            int trailOut = -leadOut;
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 14, 0, Ease.LINEAR);
            key(a.body.roll, 0, 0, Ease.LINEAR);
            key(a.body.roll, 2, 0, Ease.INOUTSINE);
            key(a.body.roll, 6, side * 6, Ease.INOUTSINE);
            key(a.body.roll, 10, side * 3, Ease.INOUTSINE);
            key(a.body.roll, 14, 0, Ease.INOUTSINE);
            // Mano de delante
            key(lead.pitch, 0, -172, Ease.LINEAR);
            key(lead.pitch, 2, -172, Ease.INOUTSINE);
            key(lead.pitch, 3, -158, Ease.INOUTSINE);
            key(lead.pitch, 5, -174, Ease.INOUTSINE);
            key(lead.pitch, 14, -172, Ease.INOUTSINE);
            key(lead.roll, 0, leadOut * 43, Ease.LINEAR);
            key(lead.roll, 2, leadOut * 43, Ease.INOUTSINE);
            key(lead.roll, 4, leadOut * 55, Ease.INOUTSINE);
            key(lead.roll, 8, leadOut * 48, Ease.INOUTSINE);
            key(lead.roll, 14, leadOut * 43, Ease.INOUTSINE);
            key(lead.bend, 0, -6, Ease.LINEAR);
            key(lead.bend, 3, -28, Ease.INOUTSINE);
            key(lead.bend, 5, -6, Ease.INOUTSINE);
            key(lead.bend, 14, -6, Ease.INOUTSINE);
            // Mano de detrás: aguanta, se suelta y se acerca, y se vuelve a agarrar (siempre dentro de la V)
            key(trail.pitch, 0, -172, Ease.LINEAR);
            key(trail.pitch, 7, -172, Ease.INOUTSINE);
            key(trail.pitch, 8, -158, Ease.INOUTSINE);
            key(trail.pitch, 10, -174, Ease.INOUTSINE);
            key(trail.pitch, 14, -172, Ease.INOUTSINE);
            key(trail.roll, 0, trailOut * 43, Ease.LINEAR);
            key(trail.roll, 7, trailOut * 36, Ease.INOUTSINE);
            key(trail.roll, 10, trailOut * 30, Ease.INOUTSINE);
            key(trail.roll, 14, trailOut * 43, Ease.INOUTSINE);
            key(trail.bend, 0, -6, Ease.LINEAR);
            key(trail.bend, 8, -28, Ease.INOUTSINE);
            key(trail.bend, 10, -6, Ease.INOUTSINE);
            key(trail.bend, 14, -6, Ease.INOUTSINE);
            // Piernas sueltas: oscilan con el movimiento
            legs(a, 0, -4, 4);
            legs(a, 7, 6, -6);
            legs(a, 14, -4, 4);
            knees(a, 0, 10, 10);
            knees(a, 7, 16, 8);
            knees(a, 14, 10, 10);
        });
    }

    private static KeyframeAnimation shimmy(String name, int side) {
        return loop(name, 2, 12, a -> {
            KeyframeAnimation.StateCollection lead = side > 0 ? a.leftArm : a.rightArm;
            KeyframeAnimation.StateCollection trail = side > 0 ? a.rightArm : a.leftArm;
            KeyframeAnimation.StateCollection leadLeg = side > 0 ? a.leftLeg : a.rightLeg;
            KeyframeAnimation.StateCollection trailLeg = side > 0 ? a.rightLeg : a.leftLeg;
            // Roll hacia fuera: positivo en el brazo derecho, negativo en el izquierdo
            int leadOut = side > 0 ? -1 : 1;
            int trailOut = -leadOut;
            key(a.body.pitch, 0, -6, Ease.LINEAR);
            key(a.body.pitch, 14, -6, Ease.LINEAR);
            // Balanceo de la cadera: el cuerpo se ladea hacia el lado del movimiento y vuelve
            key(a.body.roll, 0, 0, Ease.LINEAR);
            key(a.body.roll, 2, 0, Ease.INOUTSINE);
            key(a.body.roll, 6, side * 9, Ease.INOUTSINE);
            key(a.body.roll, 10, side * 4, Ease.INOUTSINE);
            key(a.body.roll, 14, 0, Ease.INOUTSINE);
            key(a.body.x, 0, 0, Ease.LINEAR);
            key(a.body.x, 2, 0, Ease.INOUTSINE);
            key(a.body.x, 6, side * 0.06, Ease.INOUTSINE);
            key(a.body.x, 14, 0, Ease.INOUTSINE);
            // Mano de delante: se suelta (baja un poco), se estira hacia el lado y se vuelve a apoyar arriba
            key(lead.pitch, 0, -160, Ease.LINEAR);
            key(lead.pitch, 2, -160, Ease.INOUTSINE);
            key(lead.pitch, 3, -140, Ease.INOUTSINE);
            key(lead.pitch, 5, -168, Ease.INOUTSINE);
            key(lead.pitch, 14, -160, Ease.INOUTSINE);
            key(lead.roll, 0, leadOut * 30, Ease.LINEAR);
            key(lead.roll, 2, leadOut * 30, Ease.INOUTSINE);
            key(lead.roll, 4, leadOut * 58, Ease.INOUTSINE);
            key(lead.roll, 8, leadOut * 50, Ease.INOUTSINE);
            key(lead.roll, 14, leadOut * 30, Ease.INOUTSINE);
            key(lead.bend, 0, -20, Ease.LINEAR);
            key(lead.bend, 3, -45, Ease.INOUTSINE);
            key(lead.bend, 5, -15, Ease.INOUTSINE);
            key(lead.bend, 14, -20, Ease.INOUTSINE);
            // Mano de detrás: aguanta y luego se acerca a la de delante (codo muy doblado) y se apoya
            key(trail.pitch, 0, -160, Ease.LINEAR);
            key(trail.pitch, 7, -162, Ease.INOUTSINE);
            key(trail.pitch, 8, -140, Ease.INOUTSINE);
            key(trail.pitch, 10, -166, Ease.INOUTSINE);
            key(trail.pitch, 14, -160, Ease.INOUTSINE);
            key(trail.roll, 0, trailOut * 30, Ease.LINEAR);
            key(trail.roll, 7, trailOut * 18, Ease.INOUTSINE);
            key(trail.roll, 10, trailOut * 8, Ease.INOUTSINE);
            key(trail.roll, 14, trailOut * 30, Ease.INOUTSINE);
            key(trail.bend, 0, -20, Ease.LINEAR);
            key(trail.bend, 8, -55, Ease.INOUTSINE);
            key(trail.bend, 10, -25, Ease.INOUTSINE);
            key(trail.bend, 14, -20, Ease.INOUTSINE);
            // Pies: pasitos cortos contra la pared, la de delante primero; rodillas dobladas
            key(leadLeg.pitch, 0, -14, Ease.LINEAR);
            key(leadLeg.pitch, 5, -28, Ease.INOUTSINE);
            key(leadLeg.pitch, 8, -12, Ease.INOUTSINE);
            key(leadLeg.pitch, 14, -14, Ease.INOUTSINE);
            key(leadLeg.roll, 0, 0, Ease.LINEAR);
            key(leadLeg.roll, 5, -leadOut * 10, Ease.INOUTSINE);
            key(leadLeg.roll, 14, 0, Ease.INOUTSINE);
            key(trailLeg.pitch, 0, -8, Ease.LINEAR);
            key(trailLeg.pitch, 9, -24, Ease.INOUTSINE);
            key(trailLeg.pitch, 12, -8, Ease.INOUTSINE);
            key(trailLeg.pitch, 14, -8, Ease.INOUTSINE);
            key(leadLeg.bend, 0, 25, Ease.LINEAR);
            key(leadLeg.bend, 5, 45, Ease.INOUTSINE);
            key(leadLeg.bend, 14, 25, Ease.INOUTSINE);
            key(trailLeg.bend, 0, 25, Ease.LINEAR);
            key(trailLeg.bend, 9, 42, Ease.INOUTSINE);
            key(trailLeg.bend, 14, 25, Ease.INOUTSINE);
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
}
