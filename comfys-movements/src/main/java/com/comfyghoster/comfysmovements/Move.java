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

    // Esquivar (E), en el suelo o una vez por salto en el aire. Hacia delante: voltereta en plancha (se tira con las dos manos al
    // frente, las apoya y rueda por el suelo)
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
    DIVE_ROLL(false, false),

    // Subirse a la orilla (colgado de ella, Espacio; o al acabarse la pared escalando): apoya las dos manos arriba, tira,
    // se empuja con los brazos estirados y sube una rodilla. La pose final se queda hasta que llega arriba (CLIMB_END)
    LEDGE_MANTLE(false, true),

    // Abrir una puerta de madera de un golpe al llegar corriendo (como en Fortnite): la golpea con el brazo sin dejar de correr
    DOOR_BASH(false, false),
    // Mortal hacia atrás: el doble salto yendo hacia atrás (S), también tras saltar de una pared
    WALL_BACKFLIP(false, false),

    // Nado (ver SwimController y SwimAnimator). Ninguno gasta el cooldown del dash de Q: el del agua es aparte.
    // Dash en el agua (Espacio): impulso hacia donde apunta la cámara, con un anillo que sale de los pies
    SWIM_DASH(false, false),
    // Dash hacia arriba cerca de la superficie: sale disparado del agua como un delfín (la pose arqueada dura hasta volver al agua)
    DOLPHIN_LEAP(false, false),
    // No son animaciones: empieza / termina el nado rápido (el servidor lo necesita para que, en la superficie, también cuente como
    // "nadando": Minecraft solo deja empezar a nadar rápido con la cabeza bajo el agua)
    SWIM_FAST_START(false, false),
    SWIM_FAST_END(false, false),

    // Saltos normales (Espacio en el suelo), cada uno con su animación según cómo se salta (ver client/JumpController): parado,
    // andando, corriendo y, a veces, con una voltereta hacia delante
    JUMP_STAND(false, false),
    JUMP_WALK(false, false),
    JUMP_RUN(false, false),
    JUMP_FLIP(false, false),
    // Cayendo desde muy alto con la bomba apagada en los ajustes (si no, sale CANNONBALL): agita brazos y piernas (en bucle) hasta tocar el suelo o el agua
    FALLING(false, true),
    // Aterrizajes: desde algo de altura (amortigua flexionando) y desde bastante (casi a ras de suelo, con una mano apoyada)
    LAND_SOFT(false, false),
    LAND_HEAVY(false, false),
    // Bomba: al caer de lugares altos (sola), o con Espacio cayendo, con el doble salto ya gastado: hecho una bola, abrazado a las piernas, hasta caer
    CANNONBALL(false, true),
    // No es una animación: la bomba llegó al agua (una gran salpicadura que ven todos)
    CANNONBALL_SPLASH(false, false),
    // Caer desde alto en una bala de heno: se deja caer de espaldas, rebota un poco y se incorpora
    HAY_LANDING(false, false),
    // Los saltos normales en espejo (con el pie izquierdo delante): se alternan con los de arriba en cada salto
    JUMP_STAND_MIRROR(false, false),
    JUMP_WALK_MIRROR(false, false),
    JUMP_RUN_MIRROR(false, false),
    // Más saltos para variar (se eligen al azar): tipo Mario (brazo derecho arriba, el izquierdo abajo), en estrella (brazos y piernas
    // abiertos en X) y de celebración (los dos brazos arriba)
    JUMP_MARIO(false, false),
    JUMP_STAR(false, false),
    JUMP_CHEER(false, false),

    // No son animaciones: empieza / termina el CORRER RÁPIDO (ver client/FastSprint). El servidor se lo cuenta a los demás jugadores, que
    // dibujan sus brazos de dibujo animado (StepAnimator)
    FAST_SPRINT_START(false, false),
    FAST_SPRINT_END(false, false),

    // (Al final para no cambiar los números de los de arriba: van por la red)
    // Cayendo desde cualquier altura: los brazos abiertos hacia abajo en V invertida y las piernas algo recogidas, preparándose para
    // tocar el suelo (en bucle, con un leve vaivén, hasta aterrizar). Desde muy alto sale CANNONBALL (hecho una bola)
    FALL_GLIDE(false, true),
    // Aterrizaje de un salto o de una caída pequeña: flexiona un poco las rodillas con un rebote suave y se levanta
    LAND_LIGHT(false, false),
    // Los mismos aterrizajes, ANTICIPADOS: empiezan unos ticks antes de tocar el suelo (preparándose para recibirlo) y siguen con el
    // aterrizaje sin corte (ver client/JumpController y MoveAnimations.PREP_TICKS)
    LAND_LIGHT_EARLY(false, false),
    LAND_SOFT_EARLY(false, false),
    LAND_HEAVY_EARLY(false, false),
    // SALTO DE VALLA DE PARKOUR ("speed vault"): corriendo contra una valla, muro u obstáculo de ~1 bloque, apoya una mano encima y pasa
    // las piernas de lado por encima sin perder velocidad (ver client/ObstacleMoves.tryFenceVault)
    FENCE_VAULT(false, false),
    // SALTO LIBRE desde la pared estando enganchado (Espacio): arriba, a los lados, en diagonal o hacia fuera (ClimbController)
    CLING_JUMP(false, false),
    // Salto entre paredes, al otro lado (se alterna con WALL_JUMP al encadenarlos)
    WALL_JUMP_ALT(false, false),
    // COLGADO DE UNA ORILLA (no de una pared lisa): brazos estirados arriba en V sobre el borde, cuerpo recto colgando; y moviéndose de lado
    LEDGE_HANG(false, true),
    LEDGE_SHIMMY_LEFT(false, true),
    LEDGE_SHIMMY_RIGHT(false, true),
    // No son animaciones: empieza / termina el REMO RÁPIDO en barca (mantener la tecla de correr, ver client/FastRow). El servidor lo
    // necesita para gastar comida y se lo cuenta a los demás, que ven los remos (y los brazos) ir más rápido
    FAST_ROW_START(false, false),
    FAST_ROW_END(false, false),
    // TROPEZAR corriendo con hambre (client/HungrySprint): cae de bruces y se levanta
    TRIP(false, false),

    // EL TRASERO AL SUELO (agacharse en el aire, client/GroundPound): voltereta en el sitio y caída recta, sentado, hasta el suelo
    GROUND_POUND(false, true),
    // ...y el golpe contra el suelo: se queda sentado un instante y se levanta
    GROUND_POUND_LAND(false, false),
    // Saltar en pleno esquive (client/DodgeBall): hecho una bola que gira hasta caer. La dibuja client/BallAnimator
    DODGE_BALL(false, true),

    // VOLANDO EN CREATIVO (client/FlyMoves; las dibuja FlyMoveLayer): el dash hacia donde se mira; esquivar quieto (de lado, atrás y adelante) y
    // esquivar desplazándose (un tonel)
    FLY_DASH(true, false),
    FLY_DODGE_LEFT(false, false),
    FLY_DODGE_RIGHT(false, false),
    FLY_DODGE_BACK(false, false),
    FLY_DODGE_FORWARD(false, false),
    FLY_ROLL_LEFT(false, false),
    FLY_ROLL_RIGHT(false, false),

    // CON UN TRIDENTE EN LA MANO (client/TridentJump): solo son ASPECTOS del salto y del doble salto de siempre (MoveAnimator.lookOf los elige en cada
    // ordenador según lo que lleva el jugador; no viajan por la red). Las LEFT, para los zurdos
    TRIDENT_JUMP(false, false),
    TRIDENT_JUMP_LEFT(false, false),
    TRIDENT_DOUBLE_JUMP(false, false),
    TRIDENT_DOUBLE_JUMP_LEFT(false, false);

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
        return this == DODGE_FORWARD || this == DODGE_LEFT || this == DODGE_RIGHT || this == DODGE_BACK || this == BACKSTEP
                || isFlight() && this != FLY_DASH;
    }

    // ¿Es uno de los movimientos del vuelo de creativo?
    public boolean isFlight() {
        return this == FLY_DASH || this == FLY_DODGE_LEFT || this == FLY_DODGE_RIGHT || this == FLY_DODGE_BACK || this == FLY_DODGE_FORWARD
                || this == FLY_ROLL_LEFT || this == FLY_ROLL_RIGHT;
    }

    // ¿Es uno de los saltos normales? (su animación se corta al aterrizar, aunque no haya terminado)
    public boolean isJump() {
        return this == JUMP_STAND || this == JUMP_WALK || this == JUMP_RUN || this == JUMP_FLIP || this == JUMP_STAND_MIRROR
                || this == JUMP_WALK_MIRROR || this == JUMP_RUN_MIRROR || this == JUMP_MARIO || this == JUMP_STAR || this == JUMP_CHEER;
    }

    // ¿Es uno de los aterrizajes (normales o anticipados)?
    public boolean isLanding() {
        return this == LAND_LIGHT || this == LAND_SOFT || this == LAND_HEAVY || this == LAND_LIGHT_EARLY || this == LAND_SOFT_EARLY
                || this == LAND_HEAVY_EARLY;
    }

    // ¿Es un aterrizaje anticipado?
    public boolean isEarlyLanding() {
        return this == LAND_LIGHT_EARLY || this == LAND_SOFT_EARLY || this == LAND_HEAVY_EARLY;
    }

    public boolean holdsUntilLanding() {
        return holdUntilLanding;
    }

    public boolean isWallRun() {
        return this == WALL_RUN_LEFT || this == WALL_RUN_RIGHT || this == WALL_RUN_UP;
    }

    public boolean isClimb() {
        return this == CLIMB_HANG || this == CLIMB_SHIMMY_LEFT || this == CLIMB_SHIMMY_RIGHT || this == CLIMB_UP
                || this == LEDGE_MANTLE || this == LEDGE_HANG || this == LEDGE_SHIMMY_LEFT || this == LEDGE_SHIMMY_RIGHT;
    }

    // El movimiento con ese número, o null si el número no existe (mensaje de una versión distinta del mod)
    public static Move byId(int id) {
        Move[] all = values();
        return id >= 0 && id < all.length ? all[id] : null;
    }
}
