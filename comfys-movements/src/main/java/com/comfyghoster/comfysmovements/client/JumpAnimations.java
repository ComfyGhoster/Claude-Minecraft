package com.comfyghoster.comfysmovements.client;

import static com.comfyghoster.comfysmovements.client.AnimKit.*;

import java.util.Map;

import com.comfyghoster.comfysmovements.Move;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;

// Animaciones de SALTOS, CAÍDAS y ATERRIZAJES (las elige JumpController): saltos quieto/andando/corriendo (estilo Naruto), los
// especiales (Mario, estrella, celebración, mortal), caer, planear, aterrizajes (ligero, suave, fuerte y sus versiones anticipadas),
// bomba, bala de heno y la caída fuerte de rodilla (HARD_LANDING)
final class JumpAnimations {
    private static final Map<Move, KeyframeAnimation> ANIMATIONS = MoveAnimations.ANIMATIONS;

    private JumpAnimations() {
    }

    // Lo llama MoveAnimations al cargarse (una vez)
    static void register() {
        TridentJump.register();
        // Saltos normales al estilo Naruto: el cuerpo se inclina hacia delante y los DOS brazos van estirados hacia atrás (subiendo suave,
        // sin golpe), con un pie delante y el otro detrás. En cada salto se alterna el pie de delante (JumpController elige la versión en
        // espejo). Parado: poco inclinado y piernas poco abiertas; andando, más; corriendo, inclinado del todo y zancada larga
        ANIMATIONS.put(Move.JUMP_STAND, narutoJump("jump_stand", 12, -8, 84, -24, 16, false));
        ANIMATIONS.put(Move.JUMP_STAND_MIRROR, narutoJump("jump_stand_mirror", 12, -8, 84, -24, 16, true));
        ANIMATIONS.put(Move.JUMP_WALK, narutoJump("jump_walk", 12, -14, 92, -42, 28, false));
        ANIMATIONS.put(Move.JUMP_WALK_MIRROR, narutoJump("jump_walk_mirror", 12, -14, 92, -42, 28, true));
        ANIMATIONS.put(Move.JUMP_RUN, narutoJump("jump_run", 14, -22, 100, -62, 42, false));
        ANIMATIONS.put(Move.JUMP_RUN_MIRROR, narutoJump("jump_run_mirror", 14, -22, 100, -62, 42, true));

        // Salto tipo Mario: el puño derecho estirado hacia arriba, el brazo izquierdo abajo (algo atrás y abierto) y la pierna derecha
        // adelantada (recta, levantada desde la cadera) con la izquierda un poco atrás. El cuerpo, recto y un pelín echado atrás
        ANIMATIONS.put(Move.JUMP_MARIO, build("jump_mario", 12, false, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 3, 5, Ease.OUTQUAD);
            key(a.body.pitch, 9, 4, Ease.LINEAR);
            key(a.body.pitch, 12, 0, Ease.INOUTSINE);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 1, -0.06, Ease.OUTQUAD);
            key(a.body.y, 4, 0, Ease.INOUTSINE);
            // (el brazo se sube por el costado, con el giro lateral: subido de frente y luego abierto, se cerraría hacia la cara)
            key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
            key(a.rightArm.pitch, 3, -12, Ease.OUTQUAD);
            key(a.rightArm.pitch, 12, 0, Ease.INOUTSINE);
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 3, 162, Ease.OUTQUAD);
            key(a.rightArm.roll, 9, 156, Ease.LINEAR);
            key(a.rightArm.roll, 12, 0, Ease.INOUTSINE);
            key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
            key(a.leftArm.pitch, 3, 22, Ease.OUTQUAD);
            key(a.leftArm.pitch, 9, 18, Ease.LINEAR);
            key(a.leftArm.pitch, 12, 0, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 3, -24, Ease.OUTQUAD);
            key(a.leftArm.roll, 9, -20, Ease.LINEAR);
            key(a.leftArm.roll, 12, 0, Ease.INOUTSINE);
            legs(a, 0, 0, 0);
            legs(a, 3, -58, 18);
            legs(a, 9, -50, 14);
            legs(a, 12, 0, 0);
            // La rodilla de delante arriba y doblada, como Mario; el brazo de abajo algo doblado
            knees(a, 0, 0, 0);
            knees(a, 3, 88, 25);
            knees(a, 9, 80, 22);
            knees(a, 12, 0, 0);
            elbows(a, 0, 0, 0);
            elbows(a, 3, 0, 35);
            elbows(a, 9, 0, 30);
            elbows(a, 12, 0, 0);
        }));

        // Salto en estrella: brazos y piernas se abren a los lados en X (los brazos casi en diagonal hacia arriba) y se cierran al caer
        ANIMATIONS.put(Move.JUMP_STAR, build("jump_star", 12, false, a -> {
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 1, -0.06, Ease.OUTQUAD);
            key(a.body.y, 4, 0, Ease.INOUTSINE);
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 3, 128, Ease.OUTQUAD);
            key(a.rightArm.roll, 9, 120, Ease.LINEAR);
            key(a.rightArm.roll, 12, 0, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 3, -128, Ease.OUTQUAD);
            key(a.leftArm.roll, 9, -120, Ease.LINEAR);
            key(a.leftArm.roll, 12, 0, Ease.INOUTSINE);
            key(a.rightLeg.roll, 0, 0, Ease.LINEAR);
            key(a.rightLeg.roll, 3, 24, Ease.OUTQUAD);
            key(a.rightLeg.roll, 9, 20, Ease.LINEAR);
            key(a.rightLeg.roll, 12, 0, Ease.INOUTSINE);
            key(a.leftLeg.roll, 0, 0, Ease.LINEAR);
            key(a.leftLeg.roll, 3, -24, Ease.OUTQUAD);
            key(a.leftLeg.roll, 9, -20, Ease.LINEAR);
            key(a.leftLeg.roll, 12, 0, Ease.INOUTSINE);
        }));

        // Salto de celebración: los dos brazos estirados hacia arriba (un poco abiertos), el cuerpo arqueado hacia atrás y las piernas
        // juntas, un poco hacia atrás
        ANIMATIONS.put(Move.JUMP_CHEER, build("jump_cheer", 12, false, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 3, 9, Ease.OUTQUAD);
            key(a.body.pitch, 9, 7, Ease.LINEAR);
            key(a.body.pitch, 12, 0, Ease.INOUTSINE);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 1, -0.06, Ease.OUTQUAD);
            key(a.body.y, 4, 0, Ease.INOUTSINE);
            // (los brazos suben por los costados, en V: con el giro lateral, como en el salto en estrella pero más arriba)
            arms(a, 0, 0, 0);
            arms(a, 3, -10, 148);
            arms(a, 9, -8, 142);
            arms(a, 12, 0, 0);
            legs(a, 0, 0, 0);
            legs(a, 3, 20, 20);
            legs(a, 9, 16, 16);
            legs(a, 12, 0, 0);
            // Los talones hacia atrás (las rodillas dobladas)
            knees(a, 0, 0, 0);
            knees(a, 3, 75, 75);
            knees(a, 9, 65, 65);
            knees(a, 12, 0, 0);
        }));

        // Salto con voltereta hacia delante: brazos arriba al impulsarse, se recoge en carpa (piernas rectas al frente, brazos hacia ellas),
        // da la vuelta entera y se abre al caer. Va de 360 a 0 (hacia delante), como las demás volteretas, para terminar sin "desgirar"
        ANIMATIONS.put(Move.JUMP_FLIP, build("jump_flip", 12, false, a -> {
            key(a.body.pitch, 0, 360, Ease.LINEAR);
            key(a.body.pitch, 2, 348, Ease.OUTQUAD);
            key(a.body.pitch, 5, 245, Ease.LINEAR);
            key(a.body.pitch, 8, 115, Ease.LINEAR);
            key(a.body.pitch, 10, 25, Ease.OUTQUAD);
            key(a.body.pitch, 12, 0, Ease.INOUTSINE);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 6, 0.2, Ease.INOUTSINE);
            key(a.body.y, 12, 0, Ease.INOUTSINE);
            arms(a, 0, 0, 0);
            arms(a, 2, -160, 15);
            arms(a, 4, -75, 18);
            arms(a, 9, -70, 18);
            arms(a, 12, 0, 0);
            legs(a, 0, 0, 0);
            legs(a, 2, -12, 8);
            legs(a, 4, -85, -85);
            legs(a, 9, -80, -80);
            legs(a, 12, 0, 0);
            // Hecho una bola: rodillas al pecho y los brazos abrazándolas
            knees(a, 0, 0, 0);
            knees(a, 2, 20, 20);
            knees(a, 4, 115, 115);
            knees(a, 9, 110, 110);
            knees(a, 12, 0, 0);
            elbows(a, 0, 0, 0);
            elbows(a, 4, 90, 90);
            elbows(a, 9, 90, 90);
            elbows(a, 12, 0, 0);
        }));

        // Cayendo desde muy alto: los brazos dan vueltas como molinos (cada uno a destiempo), bien abiertos, y las piernas patalean;
        // el cuerpo, algo echado hacia atrás. En bucle hasta tocar el suelo o el agua
        ANIMATIONS.put(Move.FALLING, loop("falling", 4, 8, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 4, 10, Ease.OUTQUAD);
            key(a.body.pitch, 8, 6, Ease.INOUTSINE);
            key(a.body.pitch, 12, 10, Ease.INOUTSINE);
            key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
            key(a.rightArm.pitch, 4, -155, Ease.INOUTSINE);
            key(a.rightArm.pitch, 8, -55, Ease.INOUTSINE);
            key(a.rightArm.pitch, 12, -155, Ease.INOUTSINE);
            key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
            key(a.leftArm.pitch, 4, -55, Ease.INOUTSINE);
            key(a.leftArm.pitch, 8, -155, Ease.INOUTSINE);
            key(a.leftArm.pitch, 12, -55, Ease.INOUTSINE);
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 4, 50, Ease.INOUTSINE);
            key(a.rightArm.roll, 8, 30, Ease.INOUTSINE);
            key(a.rightArm.roll, 12, 50, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 4, -30, Ease.INOUTSINE);
            key(a.leftArm.roll, 8, -50, Ease.INOUTSINE);
            key(a.leftArm.roll, 12, -30, Ease.INOUTSINE);
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 4, 28, Ease.INOUTSINE);
            key(a.rightLeg.pitch, 8, -30, Ease.INOUTSINE);
            key(a.rightLeg.pitch, 12, 28, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 4, -30, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 8, 28, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 12, -30, Ease.INOUTSINE);
            key(a.rightLeg.roll, 0, 0, Ease.LINEAR);
            key(a.rightLeg.roll, 4, 12, Ease.INOUTSINE);
            key(a.rightLeg.roll, 12, 12, Ease.INOUTSINE);
            key(a.leftLeg.roll, 0, 0, Ease.LINEAR);
            // Pedalea doblando las rodillas por turnos; los codos algo sueltos
            knees(a, 0, 20, 20);
            knees(a, 4, 55, 10);
            knees(a, 8, 10, 55);
            knees(a, 12, 55, 10);
            elbows(a, 0, 15, 15);
            elbows(a, 4, 25, 35);
            elbows(a, 8, 35, 25);
            elbows(a, 12, 25, 35);
            key(a.leftLeg.roll, 4, -12, Ease.INOUTSINE);
            key(a.leftLeg.roll, 12, -12, Ease.INOUTSINE);
        }));

        // CAYENDO (desde cualquier altura, hasta tocar el suelo): los brazos abiertos hacia abajo en V invertida (separados del cuerpo, los
        // codos sueltos), las piernas algo recogidas y separadas, una un poco adelantada, preparándose para el golpe. Un vaivén lento en
        // bucle para que no parezca congelado. (Desde muy alto se usa FALLING, agitando los brazos)
        ANIMATIONS.put(Move.FALL_GLIDE, loop("fall_glide", 5, 16, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 5, 4, Ease.OUTQUAD);
            key(a.body.pitch, 13, 6, Ease.INOUTSINE);
            key(a.body.pitch, 21, 4, Ease.INOUTSINE);
            key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
            key(a.rightArm.pitch, 5, -14, Ease.OUTQUAD);
            key(a.rightArm.pitch, 13, -20, Ease.INOUTSINE);
            key(a.rightArm.pitch, 21, -14, Ease.INOUTSINE);
            key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
            key(a.leftArm.pitch, 5, -18, Ease.OUTQUAD);
            key(a.leftArm.pitch, 13, -12, Ease.INOUTSINE);
            key(a.leftArm.pitch, 21, -18, Ease.INOUTSINE);
            // La V invertida: cada brazo hacia fuera (el derecho en positivo, el izquierdo en negativo), subiendo y bajando un poco
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 5, 42, Ease.OUTQUAD);
            key(a.rightArm.roll, 13, 50, Ease.INOUTSINE);
            key(a.rightArm.roll, 21, 42, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 5, -46, Ease.OUTQUAD);
            key(a.leftArm.roll, 13, -40, Ease.INOUTSINE);
            key(a.leftArm.roll, 21, -46, Ease.INOUTSINE);
            // Las piernas: separadas, la derecha algo adelantada y las rodillas un poco dobladas (listas para amortiguar)
            key(a.rightLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.rightLeg.pitch, 5, -16, Ease.OUTQUAD);
            key(a.rightLeg.pitch, 13, -12, Ease.INOUTSINE);
            key(a.rightLeg.pitch, 21, -16, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 0, 0, Ease.LINEAR);
            key(a.leftLeg.pitch, 5, 6, Ease.OUTQUAD);
            key(a.leftLeg.pitch, 13, 2, Ease.INOUTSINE);
            key(a.leftLeg.pitch, 21, 6, Ease.INOUTSINE);
            key(a.rightLeg.roll, 0, 0, Ease.LINEAR);
            key(a.rightLeg.roll, 5, 6, Ease.OUTQUAD);
            key(a.rightLeg.roll, 21, 6, Ease.INOUTSINE);
            key(a.leftLeg.roll, 0, 0, Ease.LINEAR);
            key(a.leftLeg.roll, 5, -6, Ease.OUTQUAD);
            key(a.leftLeg.roll, 21, -6, Ease.INOUTSINE);
            knees(a, 0, 0, 0);
            knees(a, 5, 30, 22);
            knees(a, 13, 24, 30);
            knees(a, 21, 30, 22);
            elbows(a, 0, 0, 0);
            elbows(a, 5, 22, 22);
            elbows(a, 13, 30, 26);
            elbows(a, 21, 22, 22);
        }));

        // ATERRIZAJE LIGERO (un salto, una caída pequeña): las rodillas amortiguan un poco, rebota suave hacia arriba, se asienta y vuelve
        // a la postura normal. Los muslos van algo adelante para que, con las rodillas dobladas, los pies sigan en el suelo: la cadera baja
        // lo justo (12 - 6 cos(muslo) - 6 cos(rodilla - muslo) píxeles). Los brazos, que venían abiertos en V, bajan con un pequeño rebote
        Pose landLight = a -> {
            // impacto (1), rebote hacia arriba (3), asentarse (5), de pie (12)
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 1, -0.071, Ease.OUTCUBIC);
            key(a.body.y, 3, 0.008, Ease.OUTQUAD);
            key(a.body.y, 5, -0.012, Ease.INOUTSINE);
            key(a.body.y, 8, 0, Ease.INOUTSINE);
            legs(a, 0, -10, 0);
            legs(a, 1, -22, -22);
            legs(a, 3, -4, -4);
            legs(a, 5, -8, -8);
            legs(a, 12, 0, 0);
            knees(a, 0, 20, 15);
            knees(a, 1, 50, 50);
            knees(a, 3, 8, 8);
            knees(a, 5, 18, 18);
            knees(a, 12, 0, 0);
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 1, -4, Ease.OUTCUBIC);
            key(a.body.pitch, 3, 1, Ease.OUTQUAD);
            key(a.body.pitch, 8, 0, Ease.INOUTSINE);
            // Los brazos: siguen un poco hacia fuera con el golpe (inercia) y bajan rebotando
            key(a.rightArm.pitch, 0, -12, Ease.LINEAR);
            key(a.rightArm.pitch, 1, -18, Ease.OUTCUBIC);
            key(a.rightArm.pitch, 4, -4, Ease.OUTQUAD);
            key(a.rightArm.pitch, 12, 0, Ease.INOUTSINE);
            key(a.leftArm.pitch, 0, -12, Ease.LINEAR);
            key(a.leftArm.pitch, 1, -18, Ease.OUTCUBIC);
            key(a.leftArm.pitch, 4, -4, Ease.OUTQUAD);
            key(a.leftArm.pitch, 12, 0, Ease.INOUTSINE);
            key(a.rightArm.roll, 0, 30, Ease.LINEAR);
            key(a.rightArm.roll, 1, 36, Ease.OUTCUBIC);
            key(a.rightArm.roll, 4, 8, Ease.OUTQUAD);
            key(a.rightArm.roll, 6, 12, Ease.INOUTSINE);
            key(a.rightArm.roll, 12, 0, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, -30, Ease.LINEAR);
            key(a.leftArm.roll, 1, -36, Ease.OUTCUBIC);
            key(a.leftArm.roll, 4, -8, Ease.OUTQUAD);
            key(a.leftArm.roll, 6, -12, Ease.INOUTSINE);
            key(a.leftArm.roll, 12, 0, Ease.INOUTSINE);
            elbows(a, 0, 18, 18);
            elbows(a, 1, 28, 28);
            elbows(a, 4, 2, 2);
            elbows(a, 12, 0, 0);
        };
        ANIMATIONS.put(Move.LAND_LIGHT, build("land_light", 12, false, landLight));
        ANIMATIONS.put(Move.LAND_LIGHT_EARLY, early("land_light_early", 12, landLight));

        // ATERRIZAJE desde algo de altura (3 a 6 bloques): una sentadilla más profunda (los muslos adelante y las rodillas dobladas, la de
        // atrás algo menos para que apoyen los dos pies), los brazos abiertos hacia abajo para equilibrarse, y luego el REBOTE: sube un
        // poco más de la cuenta, vuelve a bajar algo y se asienta despacio hasta quedar de pie
        Pose landSoft = a -> {
            // impacto (1), aguanta (4), rebote arriba (7), segundo apoyo (10), asentarse (14), de pie (18)
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 1, -14, Ease.OUTCUBIC);
            key(a.body.pitch, 4, -11, Ease.LINEAR);
            key(a.body.pitch, 7, 2, Ease.OUTQUAD);
            key(a.body.pitch, 10, -3, Ease.INOUTSINE);
            key(a.body.pitch, 18, 0, Ease.INOUTSINE);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 1, -0.22, Ease.OUTCUBIC);
            key(a.body.y, 4, -0.19, Ease.LINEAR);
            key(a.body.y, 7, 0.012, Ease.OUTQUAD);
            key(a.body.y, 10, -0.04, Ease.INOUTSINE);
            key(a.body.y, 14, 0, Ease.INOUTSINE);
            // Los brazos: con el golpe se abren hacia abajo (V invertida) y algo al frente; con el rebote suben un poco y bajan
            key(a.rightArm.pitch, 0, -14, Ease.LINEAR);
            key(a.rightArm.pitch, 1, -34, Ease.OUTCUBIC);
            key(a.rightArm.pitch, 4, -28, Ease.LINEAR);
            key(a.rightArm.pitch, 7, -8, Ease.OUTQUAD);
            key(a.rightArm.pitch, 10, -12, Ease.INOUTSINE);
            key(a.rightArm.pitch, 18, 0, Ease.INOUTSINE);
            key(a.leftArm.pitch, 0, -14, Ease.LINEAR);
            key(a.leftArm.pitch, 1, -34, Ease.OUTCUBIC);
            key(a.leftArm.pitch, 4, -28, Ease.LINEAR);
            key(a.leftArm.pitch, 7, -8, Ease.OUTQUAD);
            key(a.leftArm.pitch, 10, -12, Ease.INOUTSINE);
            key(a.leftArm.pitch, 18, 0, Ease.INOUTSINE);
            key(a.rightArm.roll, 0, 40, Ease.LINEAR);
            key(a.rightArm.roll, 1, 34, Ease.OUTCUBIC);
            key(a.rightArm.roll, 4, 30, Ease.LINEAR);
            key(a.rightArm.roll, 7, 18, Ease.OUTQUAD);
            key(a.rightArm.roll, 10, 14, Ease.INOUTSINE);
            key(a.rightArm.roll, 18, 0, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, -40, Ease.LINEAR);
            key(a.leftArm.roll, 1, -34, Ease.OUTCUBIC);
            key(a.leftArm.roll, 4, -30, Ease.LINEAR);
            key(a.leftArm.roll, 7, -18, Ease.OUTQUAD);
            key(a.leftArm.roll, 10, -14, Ease.INOUTSINE);
            key(a.leftArm.roll, 18, 0, Ease.INOUTSINE);
            legs(a, 0, -14, 4);
            legs(a, 1, -40, 14);
            legs(a, 4, -36, 12);
            legs(a, 7, -4, 2);
            legs(a, 10, -12, 4);
            legs(a, 18, 0, 0);
            knees(a, 0, 30, 22);
            knees(a, 1, 85, 45);
            knees(a, 4, 75, 40);
            knees(a, 7, 10, 8);
            knees(a, 10, 26, 16);
            knees(a, 18, 0, 0);
            elbows(a, 0, 22, 22);
            elbows(a, 1, 34, 34);
            elbows(a, 7, 10, 10);
            elbows(a, 18, 0, 0);
        };
        ANIMATIONS.put(Move.LAND_SOFT, build("land_soft", 18, false, landSoft));
        ANIMATIONS.put(Move.LAND_SOFT_EARLY, early("land_soft_early", 18, landSoft));

        // Aterrizaje desde bastante altura: casi a ras de suelo, echado hacia delante, la mano derecha apoyada en el suelo, la izquierda
        // abierta para equilibrarse y la cabeza gacha. Como la caída fuerte, pero más corta y sin quedarse aturdido
        Pose landHeavy = a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 2, -38, Ease.OUTCUBIC);
            key(a.body.pitch, 9, -32, Ease.LINEAR);
            key(a.body.pitch, 15, 0, Ease.INOUTSINE);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 2, -0.38, Ease.OUTCUBIC);
            key(a.body.y, 9, -0.35, Ease.LINEAR);
            key(a.body.y, 15, 0, Ease.INOUTSINE);
            key(a.head.pitch, 0, 0, Ease.LINEAR);
            key(a.head.pitch, 2, 15, Ease.OUTCUBIC);
            key(a.head.pitch, 15, 0, Ease.INOUTSINE);
            key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
            key(a.rightArm.pitch, 2, -48, Ease.OUTCUBIC);
            key(a.rightArm.pitch, 9, -44, Ease.LINEAR);
            key(a.rightArm.pitch, 15, 0, Ease.INOUTSINE);
            key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
            key(a.leftArm.pitch, 2, -20, Ease.OUTCUBIC);
            key(a.leftArm.pitch, 15, 0, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 2, -40, Ease.OUTCUBIC);
            key(a.leftArm.roll, 15, 0, Ease.INOUTSINE);
            legs(a, 0, 0, 0);
            legs(a, 2, -98, 18);
            legs(a, 9, -94, 20);
            legs(a, 15, 0, 0);
            // La pose de superhéroe: la rodilla de delante en ángulo recto y la de atrás en el suelo
            knees(a, 0, 0, 0);
            knees(a, 2, 100, 105);
            knees(a, 9, 95, 100);
            knees(a, 15, 0, 0);
            elbows(a, 0, 0, 0);
            elbows(a, 2, 20, 35);
            elbows(a, 15, 0, 0);
        };
        ANIMATIONS.put(Move.LAND_HEAVY, build("land_heavy", 15, false, landHeavy));
        ANIMATIONS.put(Move.LAND_HEAVY_EARLY, early("land_heavy_early", 15, landHeavy));

        // Bomba: se hace una bola, inclinado hacia delante, con las piernas juntas y rectas hacia el frente y los brazos rodeándolas, la
        // cabeza metida. Se mantiene hasta caer al agua o al suelo
        ANIMATIONS.put(Move.CANNONBALL, build("cannonball", 5, true, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 5, -28, Ease.OUTCUBIC);
            key(a.head.pitch, 0, 0, Ease.LINEAR);
            key(a.head.pitch, 5, 25, Ease.OUTCUBIC);
            arms(a, 0, 0, 0);
            arms(a, 5, -100, -14);
            legs(a, 0, 0, 0);
            legs(a, 5, -105, -100);
            // Las rodillas al pecho y los brazos abrazándolas
            knees(a, 0, 0, 0);
            knees(a, 5, 125, 125);
            elbows(a, 0, 0, 0);
            elbows(a, 5, 60, 60);
        }));

        // En la bala de heno: se deja caer de espaldas (piernas al frente, brazos abiertos sobre el heno), rebota un par de veces, se
        // queda tumbado un momento y se incorpora sentándose. Echado 75° atrás, las piernas rectas quedan casi horizontales al frente
        ANIMATIONS.put(Move.HAY_LANDING, build("hay_landing", 40, false, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 3, 75, Ease.OUTCUBIC);
            key(a.body.pitch, 6, 62, Ease.OUTQUAD);
            key(a.body.pitch, 9, 76, Ease.INQUAD);
            key(a.body.pitch, 12, 72, Ease.OUTQUAD);
            key(a.body.pitch, 26, 74, Ease.LINEAR);
            key(a.body.pitch, 33, 25, Ease.INOUTSINE);
            key(a.body.pitch, 40, 0, Ease.INOUTSINE);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 3, -0.45, Ease.OUTCUBIC);
            key(a.body.y, 6, -0.3, Ease.OUTQUAD);
            key(a.body.y, 9, -0.46, Ease.INQUAD);
            key(a.body.y, 12, -0.42, Ease.OUTQUAD);
            key(a.body.y, 26, -0.45, Ease.LINEAR);
            key(a.body.y, 33, -0.3, Ease.INOUTSINE);
            key(a.body.y, 40, 0, Ease.INOUTSINE);
            arms(a, 0, 0, 0);
            arms(a, 3, -30, 75);
            arms(a, 26, -25, 70);
            arms(a, 33, 10, 20);
            arms(a, 40, 0, 0);
            legs(a, 0, 0, 0);
            legs(a, 3, -12, -6);
            legs(a, 6, -25, -18);
            legs(a, 9, -10, -4);
            legs(a, 26, -8, -12);
            legs(a, 33, -40, -40);
            legs(a, 40, 0, 0);
        }));

        // TROPEZAR corriendo con hambre: el pie se engancha y los brazos salen disparados delante (3), cae de bruces cuan largo es (7) con un
        // rebote pequeño, se queda un momento, se apoya en las manos y una rodilla (20) y se levanta (30)
        ANIMATIONS.put(Move.TRIP, build("trip", 30, false, a -> {
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 3, -34, Ease.INQUAD);
            key(a.body.pitch, 7, -88, Ease.INQUAD);
            key(a.body.pitch, 9, -84, Ease.OUTQUAD);
            key(a.body.pitch, 11, -88, Ease.INQUAD);
            key(a.body.pitch, 14, -88, Ease.LINEAR);
            key(a.body.pitch, 20, -48, Ease.INOUTSINE);
            key(a.body.pitch, 30, 0, Ease.INOUTSINE);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 3, -0.08, Ease.INQUAD);
            key(a.body.y, 7, -0.6, Ease.INQUAD);
            key(a.body.y, 9, -0.53, Ease.OUTQUAD);
            key(a.body.y, 11, -0.6, Ease.INQUAD);
            key(a.body.y, 14, -0.6, Ease.LINEAR);
            key(a.body.y, 20, -0.36, Ease.INOUTSINE);
            key(a.body.y, 30, 0, Ease.INOUTSINE);
            // La cabeza, levantada para no dar con la cara; al incorporarse, gacha
            key(a.head.pitch, 0, 0, Ease.LINEAR);
            key(a.head.pitch, 7, -38, Ease.INOUTSINE);
            key(a.head.pitch, 14, -20, Ease.INOUTSINE);
            key(a.head.pitch, 20, 14, Ease.INOUTSINE);
            key(a.head.pitch, 30, 0, Ease.INOUTSINE);
            arms(a, 0, 0, 0);
            arms(a, 3, -115, 22);
            arms(a, 7, -158, 26);
            arms(a, 14, -150, 24);
            arms(a, 20, -48, 10);
            arms(a, 30, 0, 0);
            elbows(a, 0, 0, 0);
            elbows(a, 3, 25, 25);
            elbows(a, 7, 40, 40);
            elbows(a, 14, 55, 55);
            elbows(a, 20, 6, 6);
            elbows(a, 30, 0, 0);
            // El pie derecho se queda enganchado atrás; en el suelo, los pies se levantan con el golpe y caen
            legs(a, 0, 0, 0);
            legs(a, 3, 18, -52);
            legs(a, 7, 6, -4);
            legs(a, 14, 0, 0);
            legs(a, 20, -8, -108);
            legs(a, 30, 0, 0);
            knees(a, 0, 0, 0);
            knees(a, 3, 62, 24);
            knees(a, 7, 58, 38);
            knees(a, 11, 6, 4);
            knees(a, 14, 4, 4);
            knees(a, 20, 66, 72);
            knees(a, 30, 0, 0);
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
    }

    // Un salto al estilo Naruto. lean = inclinación del cuerpo hacia delante (negativa); armsBack = cuánto se ven los brazos hacia atrás
    // (grados desde colgando); legFront / legBack = cómo se ven la pierna de delante (negativa) y la de detrás (positiva). mirror = con el
    // pie izquierdo delante. Como "body" inclina el personaje entero, a cada pieza se le suma la inclinación (ver la nota de arriba)
    private static KeyframeAnimation narutoJump(String name, int length, double lean, double armsBack, double legFront, double legBack,
            boolean mirror) {
        return build(name, length, false, a -> {
            int full = 5;
            int relax = length - 3;
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 1, lean * 0.4, Ease.OUTQUAD);
            key(a.body.pitch, full, lean, Ease.INOUTSINE);
            key(a.body.pitch, relax, lean * 0.85, Ease.LINEAR);
            key(a.body.pitch, length, 0, Ease.INOUTSINE);
            // Un pequeño impulso: baja un poco la cadera al despegar
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 1, -0.06, Ease.OUTQUAD);
            key(a.body.y, 4, 0, Ease.INOUTSINE);
            // Los brazos suben hacia atrás poco a poco (de colgando a estirados detrás), juntos y algo abiertos
            arms(a, 0, 0, 0);
            arms(a, 1, armsBack * 0.15 + lean * 0.4, 4);
            arms(a, 3, armsBack * 0.65 + lean * 0.8, 9);
            arms(a, full, armsBack + lean, 12);
            arms(a, relax, armsBack * 0.92 + lean * 0.85, 12);
            arms(a, length, 0, 0);
            double right = mirror ? legBack : legFront;
            double left = mirror ? legFront : legBack;
            legs(a, 0, 0, 0);
            legs(a, 1, right * 0.3 + lean * 0.4, left * 0.3 + lean * 0.4);
            legs(a, full, right + lean, left + lean);
            legs(a, relax, right * 0.85 + lean * 0.85, left * 0.85 + lean * 0.85);
            legs(a, length, 0, 0);
            // Las rodillas: se agacha al impulsarse; en el aire la de delante va recogida y la de atrás algo doblada. Codos algo sueltos
            double rightKnee = mirror ? 30 : 72;
            double leftKnee = mirror ? 72 : 30;
            knees(a, 0, 0, 0);
            knees(a, 1, 45, 45);
            knees(a, full, rightKnee, leftKnee);
            knees(a, relax, rightKnee * 0.8, leftKnee * 0.8);
            knees(a, length, 0, 0);
            elbows(a, 0, 0, 0);
            elbows(a, full, 15, 15);
            elbows(a, length, 0, 0);
        });
    }
}
