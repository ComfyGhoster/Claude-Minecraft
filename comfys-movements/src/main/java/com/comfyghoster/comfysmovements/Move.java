package com.comfyghoster.comfysmovements;

// Todos los movimientos especiales. Su número (ordinal) es lo que viaja por la red, así que solo se añaden al FINAL
// (si se cambia el orden, un cliente y un servidor con versiones distintas del mod se entenderían mal)
public enum Move {
    // Dash corto en el suelo (o en el aire hacia los lados/atrás): hacia delante, hacia atrás y de lado con giro de 360°
    DASH_FORWARD(true, false),
    DASH_BACK(true, false),
    DASH_LEFT(true, false),
    DASH_RIGHT(true, false),
    // Dash corriendo: salto largo estilo Mario 64, con pies y brazos hacia delante (la pose dura hasta tocar el suelo)
    LONG_JUMP(true, true),
    // Dash en el aire: zambullida con los brazos estirados al frente
    AIR_DIVE(true, true),
    // Zambullida sobre un precipicio: clavado de cabeza
    CLIFF_DIVE(true, true),
    // Salto en el aire, con voltereta hacia delante
    DOUBLE_JUMP(false, false),
    // Dash hacia atrás en el suelo: voltereta hacia atrás apoyando las manos (estilo Naruto Ninja Storm), deslizándose
    // por el suelo y con un segundo empujón al impulsarse con las manos
    BACK_HANDSPRING(true, false),

    // Esquivar (E), en el suelo o una vez por salto en el aire. Hacia delante: zancada (brazo derecho delante, izquierdo atrás, pierna derecha
    // adelantada y la izquierda estirada atrás)
    DODGE_FORWARD(false, false),
    // De lado: rodar por el suelo
    DODGE_LEFT(false, false),
    DODGE_RIGHT(false, false),
    // Hacia atrás: se desliza hacia atrás con los brazos estirados al frente, como si se empujara en el aire
    DODGE_BACK(false, false),
    // Sin pulsar dirección: saltito rápido hacia atrás
    BACKSTEP(false, false),
    // Voltereta al aterrizar (E justo antes de tocar el suelo): quita gran parte del daño de la caída
    BREAKFALL(false, false),
    // Deslizarse por el suelo (agacharse mientras corre). La pose dura mientras se desliza
    SLIDE(false, false),

    // Correr por la pared en horizontal, con la pared a la izquierda o a la derecha (la pose dura hasta que termina:
    // llega WALL_RUN_END o toca el suelo)
    WALL_RUN_LEFT(false, true),
    WALL_RUN_RIGHT(false, true),
    // Correr pared arriba, de frente a ella
    WALL_RUN_UP(false, true),
    // Salto desde la pared (hacia arriba, nunca hacia atrás)
    WALL_JUMP(false, false),
    // No es una animación: avisa de que terminó de correr por la pared, para cortar la pose
    WALL_RUN_END(false, false),

    // No es una animación: terminó el deslizamiento (el servidor le devuelve su tamaño normal)
    SLIDE_END(false, false),
    // Agarrado a la pared (clic derecho), con los brazos arriba en X. Se mantiene hasta soltarse
    CLIMB_HANG(false, true),
    // Moviéndose agarrado hacia la izquierda o la derecha
    CLIMB_SHIMMY_LEFT(false, true),
    CLIMB_SHIMMY_RIGHT(false, true),
    // Impulso hacia arriba tras acertar el minijuego (la pose final se queda hasta volver a agarrarse)
    CLIMB_UP(false, true),
    // No es una animación: se soltó de la pared (o se cayó)
    CLIMB_END(false, false),

    // No son animaciones: se tumba a gatear (V) y deja de hacerlo. La postura de gatear la dibuja Minecraft
    CRAWL(false, false),
    CRAWL_END(false, false),

    // Caída fuerte (como en Ocarina of Time): aterriza agachado, con una mano en el suelo, y se queda aturdido un momento.
    // La decide el servidor al tocar el suelo y se la manda también al propio jugador (para que no pueda moverse)
    HARD_LANDING(false, false),

    // Deslizarse pared abajo con las manos apoyadas (agacharse en el aire contra una pared). La pose dura hasta que termina
    WALL_SLIDE(false, true),
    // No es una animación: dejó de deslizarse por la pared
    WALL_SLIDE_END(false, false),

    // Al aterrizar de la zambullida: voltereta hacia delante por el suelo, hecho una bola, aprovechando el impulso
    DIVE_ROLL(false, false);

    // ¿Gasta el cooldown del dash?
    private final boolean dash;
    // ¿La pose se mantiene hasta aterrizar (o caer al agua) en vez de durar un tiempo fijo?
    private final boolean holdUntilLanding;

    Move(boolean dash, boolean holdUntilLanding) {
        this.dash = dash;
        this.holdUntilLanding = holdUntilLanding;
    }

    public boolean isDash() {
        return dash;
    }

    // ¿Es uno de los esquives de E? (dan unos instantes de invulnerabilidad y gastan el cooldown del esquive)
    public boolean isDodge() {
        return this == DODGE_FORWARD || this == DODGE_LEFT || this == DODGE_RIGHT || this == DODGE_BACK || this == BACKSTEP;
    }

    public boolean holdsUntilLanding() {
        return holdUntilLanding;
    }

    public boolean isWallRun() {
        return this == WALL_RUN_LEFT || this == WALL_RUN_RIGHT || this == WALL_RUN_UP;
    }

    public boolean isClimb() {
        return this == CLIMB_HANG || this == CLIMB_SHIMMY_LEFT || this == CLIMB_SHIMMY_RIGHT || this == CLIMB_UP;
    }

    // El movimiento con ese número, o null si el número no existe (mensaje de una versión distinta del mod)
    public static Move byId(int id) {
        Move[] all = values();
        return id >= 0 && id < all.length ? all[id] : null;
    }
}
