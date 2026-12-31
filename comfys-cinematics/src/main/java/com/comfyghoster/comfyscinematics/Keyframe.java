package com.comfyghoster.comfyscinematics;

// Un punto del camino de la cámara, en el "marco" de la cinemática: un origen (los pies del jugador, o el suelo bajo él) y una
// dirección "adelante". forward = hacia delante, right = hacia la derecha, up = hacia arriba (bloques). Lo mismo para el punto al
// que mira (look*). fov = cuánto se abre la vista (1 = la normal; 0,8 = más cerrada, como un teleobjetivo). roll = cuánto se
// inclina la cámara de lado (grados), como un dron al girar.
// Dos fotogramas clave casi en el mismo tick (menos de 0,05) son un CAMBIO DE TOMA: la cámara salta de uno a otro sin curva
public record Keyframe(double tick, double forward, double right, double up, double lookForward, double lookRight, double lookUp,
        double fov, double roll) {
    // Sin inclinación (casi todas)
    public Keyframe(double tick, double forward, double right, double up, double lookForward, double lookRight, double lookUp,
            double fov) {
        this(tick, forward, right, up, lookForward, lookRight, lookUp, fov, 0.0);
    }
}
