package com.comfyghoster.comfysmovements.client;

import java.util.EnumMap;
import java.util.Map;

import com.comfyghoster.comfysmovements.Move;

import dev.kosmx.playerAnim.core.data.KeyframeAnimation;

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
//
// Las animaciones están repartidas por familias (cada una en su archivo): DashDodgeAnimations (dash, esquive, volteretas,
// deslizamiento), JumpAnimations (saltos, caídas y aterrizajes), WallAnimations (paredes y orillas) y ObstacleAnimations (valla y
// puerta). Las herramientas para construirlas están en AnimKit. Para añadir una animación: ponerla en su familia (o en una nueva y
// llamarla desde aquí). OJO: Comfy's Combat llama a MoveAnimations.get por su nombre (reflexión): no renombrarlo
public final class MoveAnimations {
    static final Map<Move, KeyframeAnimation> ANIMATIONS = new EnumMap<>(Move.class);

    // ATERRIZAJE ANTICIPADO: ticks de preparación antes de tocar el suelo (ver AnimKit.early y JumpController)
    public static final int PREP_TICKS = AnimKit.PREP_TICKS;

    static {
        DashDodgeAnimations.register();
        JumpAnimations.register();
        WallAnimations.register();
        ObstacleAnimations.register();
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
        return move == Move.DASH_LEFT || move == Move.DASH_RIGHT || move == Move.BACK_HANDSPRING
                || move == Move.DODGE_LEFT || move == Move.DODGE_RIGHT || move == Move.BREAKFALL || move == Move.DIVE_ROLL
                || move == Move.DODGE_FORWARD || move == Move.WALL_BACKFLIP || move == Move.JUMP_FLIP
                || move == Move.GROUND_POUND;
    }
}
