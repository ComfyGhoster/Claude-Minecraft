package com.comfyghoster.comfysmovements.client;

import static com.comfyghoster.comfysmovements.client.AnimKit.*;

import java.util.Map;

import com.comfyghoster.comfysmovements.Move;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Ease;

// Animaciones de OBSTÁCULOS al correr: el salto de valla (speed vault) y el golpe de hombro a la puerta
final class ObstacleAnimations {
    private static final Map<Move, KeyframeAnimation> ANIMATIONS = MoveAnimations.ANIMATIONS;

    private ObstacleAnimations() {
    }

    // Lo llama MoveAnimations al cargarse (una vez)
    static void register() {
        // SALTO DE VALLA ("speed vault" de parkour), corriendo: apoya la mano IZQUIERDA sobre la valla, se ladea hacia ella cargando el peso
        // en ese brazo, recoge las dos piernas (rodillas dobladas) y las pasa de lado por encima mientras el cuerpo gira un poco; el brazo
        // derecho se abre para equilibrarse. Cae al otro lado y vuelve a correr. Roll del cuerpo positivo = se ladea a la izquierda
        ANIMATIONS.put(Move.FENCE_VAULT, build("fence_vault", 12, false, a -> {
            key(a.body.pitch, 0, -10, Ease.LINEAR);
            key(a.body.pitch, 2, -25, Ease.INOUTSINE);
            key(a.body.pitch, 5, -15, Ease.INOUTSINE);
            key(a.body.pitch, 8, -12, Ease.INOUTSINE);
            key(a.body.pitch, 12, 0, Ease.INOUTSINE);
            key(a.body.roll, 0, 0, Ease.LINEAR);
            key(a.body.roll, 2, 15, Ease.INOUTSINE);
            key(a.body.roll, 5, 35, Ease.INOUTSINE);
            key(a.body.roll, 8, 10, Ease.INOUTSINE);
            key(a.body.roll, 12, 0, Ease.INOUTSINE);
            key(a.body.yaw, 0, 0, Ease.LINEAR);
            key(a.body.yaw, 5, 25, Ease.INOUTSINE);
            key(a.body.yaw, 8, 10, Ease.INOUTSINE);
            key(a.body.yaw, 12, 0, Ease.INOUTSINE);
            key(a.body.y, 0, 0, Ease.LINEAR);
            key(a.body.y, 5, 0.2, Ease.INOUTSINE);
            key(a.body.y, 8, 0.05, Ease.INOUTSINE);
            key(a.body.y, 12, 0, Ease.INOUTSINE);
            // La mano izquierda baja a apoyarse sobre la valla (delante y abajo) y aguanta; la derecha se abre hacia fuera
            key(a.leftArm.pitch, 0, -20, Ease.LINEAR);
            key(a.leftArm.pitch, 2, -45, Ease.INOUTSINE);
            key(a.leftArm.pitch, 5, -40, Ease.INOUTSINE);
            key(a.leftArm.pitch, 8, -10, Ease.INOUTSINE);
            key(a.leftArm.pitch, 12, 0, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 5, -10, Ease.INOUTSINE);
            key(a.leftArm.roll, 12, 0, Ease.INOUTSINE);
            key(a.rightArm.pitch, 0, 20, Ease.LINEAR);
            key(a.rightArm.pitch, 2, -20, Ease.INOUTSINE);
            key(a.rightArm.pitch, 5, 10, Ease.INOUTSINE);
            key(a.rightArm.pitch, 8, -5, Ease.INOUTSINE);
            key(a.rightArm.pitch, 12, 0, Ease.INOUTSINE);
            key(a.rightArm.roll, 0, 10, Ease.LINEAR);
            key(a.rightArm.roll, 2, 40, Ease.INOUTSINE);
            key(a.rightArm.roll, 5, 75, Ease.INOUTSINE);
            key(a.rightArm.roll, 8, 30, Ease.INOUTSINE);
            key(a.rightArm.roll, 12, 0, Ease.INOUTSINE);
            elbows(a, 0, 20, 20);
            elbows(a, 2, 25, 15);
            elbows(a, 5, 20, 5);
            elbows(a, 8, 15, 15);
            elbows(a, 12, 0, 0);
            // Las piernas: se recogen y pasan juntas por encima, y bajan escalonadas para seguir corriendo
            legs(a, 0, 20, -30);
            legs(a, 2, -30, 10);
            legs(a, 5, -85, -85);
            legs(a, 8, -20, -50);
            legs(a, 12, 0, 0);
            knees(a, 0, 20, 30);
            knees(a, 2, 30, 20);
            knees(a, 5, 80, 80);
            knees(a, 8, 20, 40);
            knees(a, 12, 0, 0);
        }));

        // Abrir una puerta de un golpe corriendo (Fortnite): una embestida de hombro. Solo se anima el cuerpo y los brazos
        // (las piernas siguen con la carrera de Minecraft). Coge impulso girando un poco al otro lado (1) y se pone de lado:
        // el cuerpo gira 70° hasta dejar el costado derecho de cara a la puerta y se ladea hacia ella cargando el peso (3,
        // el impacto). El brazo derecho va pegado al costado, algo abierto hacia fuera: golpean el hombro y la parte de atrás
        // del brazo (el tríceps), no la mano. El izquierdo se va hacia atrás para compensar. Aguanta un instante y vuelve a
        // correr de frente.
        // Yaw del cuerpo positivo = gira a la izquierda (el costado derecho va hacia delante); roll del cuerpo negativo =
        // se ladea a la derecha; roll del brazo derecho positivo = hacia fuera
        ANIMATIONS.put(Move.DOOR_BASH, build("door_bash", 10, false, a -> {
            key(a.body.yaw, 0, 0, Ease.LINEAR);
            key(a.body.yaw, 1, -12, Ease.OUTQUAD);
            key(a.body.yaw, 3, 70, Ease.OUTCUBIC);
            key(a.body.yaw, 5, 65, Ease.LINEAR);
            key(a.body.yaw, 7, 30, Ease.INOUTSINE);
            key(a.body.yaw, 10, 0, Ease.INOUTSINE);
            key(a.body.roll, 0, 0, Ease.LINEAR);
            key(a.body.roll, 1, 5, Ease.OUTQUAD);
            key(a.body.roll, 3, -14, Ease.OUTCUBIC);
            key(a.body.roll, 5, -12, Ease.LINEAR);
            key(a.body.roll, 10, 0, Ease.INOUTSINE);
            key(a.body.pitch, 0, 0, Ease.LINEAR);
            key(a.body.pitch, 3, -6, Ease.OUTQUAD);
            key(a.body.pitch, 10, 0, Ease.INOUTSINE);
            key(a.rightArm.pitch, 0, 0, Ease.LINEAR);
            key(a.rightArm.pitch, 1, 10, Ease.OUTQUAD);
            key(a.rightArm.pitch, 3, -12, Ease.OUTCUBIC);
            key(a.rightArm.pitch, 5, -10, Ease.LINEAR);
            key(a.rightArm.pitch, 10, 0, Ease.INOUTSINE);
            key(a.rightArm.roll, 0, 0, Ease.LINEAR);
            key(a.rightArm.roll, 1, 8, Ease.OUTQUAD);
            key(a.rightArm.roll, 3, 25, Ease.OUTCUBIC);
            key(a.rightArm.roll, 5, 22, Ease.LINEAR);
            key(a.rightArm.roll, 10, 0, Ease.INOUTSINE);
            key(a.leftArm.pitch, 0, 0, Ease.LINEAR);
            key(a.leftArm.pitch, 1, -15, Ease.OUTQUAD);
            key(a.leftArm.pitch, 3, 35, Ease.OUTCUBIC);
            key(a.leftArm.pitch, 5, 30, Ease.LINEAR);
            key(a.leftArm.pitch, 10, 0, Ease.INOUTSINE);
            key(a.leftArm.roll, 0, 0, Ease.LINEAR);
            key(a.leftArm.roll, 3, -15, Ease.OUTQUAD);
            key(a.leftArm.roll, 10, 0, Ease.INOUTSINE);
        }));
    }
}
