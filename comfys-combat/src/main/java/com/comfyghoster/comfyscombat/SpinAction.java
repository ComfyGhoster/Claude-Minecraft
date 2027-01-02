package com.comfyghoster.comfyscombat;

// Lo que puede hacer el jugador con el giro. Su número (ordinal) viaja por la red: añadir solo al FINAL
public enum SpinAction {
    // Empezó a cargar (espada atrás, andando despacio)
    CHARGE_START,
    // Dejó de cargar sin llegar a girar (soltó antes de tiempo, cambió de objeto...)
    CHARGE_CANCEL,
    // Giro normal
    SPIN,
    // Gran giro
    GREAT_SPIN,
    // Lo mismo, pero como PATADA giratoria (estilo ágil, sin espada). El cliente nunca las envía: el servidor decide si lo que
    // se carga es un giro de espada o una patada y avisa a los demás con estas variantes
    KICK_CHARGE_START,
    KICK_SPIN,
    KICK_GREAT_SPIN,
    // Apuntando HACIA ARRIBA con la patada cargada: la pose de carga distinta, y las dos patadas lanzándose hacia arriba como un trompo
    // (el servidor las difunde a los demás)
    KICK_CHARGE_UP,
    KICK_SPIN_UP,
    KICK_GREAT_SPIN_UP,
    // Lo que envía el cliente al soltar apuntando hacia arriba (el servidor las convierte en las de arriba)
    UP_SPIN,
    UP_GREAT_SPIN,
    // Con HACHA, lo que se carga no es un giro sino un HACHAZO fuerte hacia delante (el hacha sobre la cabeza y, al soltar, abajo con
    // todo el cuerpo). Como la patada: el cliente envía CHARGE_START / SPIN / GREAT_SPIN y el servidor, viendo el hacha, avisa a los
    // demás con estas
    AXE_CHARGE_START,
    AXE_CLEAVE,
    AXE_GREAT_CLEAVE,
    // Con ESPADA, soltando el giro (o el gran giro) apuntando hacia arriba: la RÁFAGA ASCENDENTE, tres tajos encadenados hacia arriba
    // (como el ataque aéreo hacia arriba de Link en Smash). El cliente envía UP_SPIN / UP_GREAT_SPIN y el servidor, viendo la espada,
    // avisa a los demás con estas (ver UpFlurry)
    UP_FLURRY,
    UP_GREAT_FLURRY,
    // Lo que envía el cliente al soltar CORRIENDO con espada, y lo que el servidor avisa a los demás: el TAJAZO A LA CARRERA, un tajo enorme
    // hacia delante en vez del giro (ver RunSlash)
    RUN_SPIN,
    RUN_GREAT_SPIN,
    RUN_SLASH,
    RUN_GREAT_SLASH,
    // El giro y el gran giro con ESPADA soltados EN EL AIRE: los mismos golpes con otra animación, ladeada (el cliente las envía y el servidor
    // avisa a los demás con las mismas)
    AIR_SPIN,
    AIR_GREAT_SPIN,
    // Con el TRIDENTE, soltar la carga en movimiento: la OLA MONTADA (TideRide). El cliente envía RUN_SPIN / RUN_GREAT_SPIN y el servidor, viendo el
    // tridente, avisa a los demás con estas
    TIDE_RIDE,
    TIDE_GREAT_RIDE;

    public boolean isTideRide() {
        return this == TIDE_RIDE || this == TIDE_GREAT_RIDE;
    }

    public boolean isAirSpin() {
        return this == AIR_SPIN || this == AIR_GREAT_SPIN;
    }

    // El tajazo a la carrera (normal o grande)
    public boolean isRunSlash() {
        return this == RUN_SLASH || this == RUN_GREAT_SLASH;
    }

    // La ráfaga ascendente (normal o potente)
    public boolean isFlurry() {
        return this == UP_FLURRY || this == UP_GREAT_FLURRY;
    }

    public boolean isAxe() {
        return this == AXE_CHARGE_START || this == AXE_CLEAVE || this == AXE_GREAT_CLEAVE;
    }

    // El hachazo (normal o grande) al soltar
    public boolean isCleave() {
        return this == AXE_CLEAVE || this == AXE_GREAT_CLEAVE;
    }

    // La versión con hacha de esta acción (las que no la tienen se quedan igual)
    public SpinAction asAxe() {
        return switch (this) {
            case CHARGE_START -> AXE_CHARGE_START;
            case SPIN -> AXE_CLEAVE;
            case GREAT_SPIN -> AXE_GREAT_CLEAVE;
            default -> this;
        };
    }

    public boolean isKick() {
        return this == KICK_CHARGE_START || this == KICK_SPIN || this == KICK_GREAT_SPIN || this == KICK_CHARGE_UP
                || this == KICK_SPIN_UP || this == KICK_GREAT_SPIN_UP;
    }

    public boolean isChargeStart() {
        return this == CHARGE_START || this == KICK_CHARGE_START || this == KICK_CHARGE_UP || this == AXE_CHARGE_START;
    }

    // La pose de cargar la patada apuntando hacia arriba
    public boolean isChargeUp() {
        return this == KICK_CHARGE_UP;
    }

    // Las patadas lanzadas hacia arriba (no cuentan como giro en horizontal: ni estela circular ni giro de cámara)
    public boolean isUpSpin() {
        return this == KICK_SPIN_UP || this == KICK_GREAT_SPIN_UP;
    }

    public boolean isSpin() {
        return this == SPIN || this == GREAT_SPIN || this == KICK_SPIN || this == KICK_GREAT_SPIN || isAirSpin();
    }

    public boolean isGreat() {
        return this == GREAT_SPIN || this == KICK_GREAT_SPIN || this == KICK_GREAT_SPIN_UP || this == UP_GREAT_SPIN
                || this == AXE_GREAT_CLEAVE || this == UP_GREAT_FLURRY || this == RUN_GREAT_SPIN || this == RUN_GREAT_SLASH
                || this == AIR_GREAT_SPIN || this == TIDE_GREAT_RIDE;
    }

    // Vueltas que da el giro (el gran giro, dos)
    public int turns() {
        return isGreat() ? 2 : 1;
    }

    // Duración (ticks) de la animación de un giro con un arma de ese peso (Swords.spinSlowness: 1 = espada normal). Las vueltas
    // acaban 2 ticks antes (lo último es volver a la postura normal). La usan la animación, la estela, la cámara y el servidor
    // (que golpea a cada enemigo cuando el arma pasa por él), así que todos van al mismo ritmo
    public int spinLengthTicks(double slowness) {
        int base = isGreat() ? 16 : 10;
        return Math.max(6, (int) Math.round(base * slowness));
    }

    // Ticks que tarda en dar las vueltas
    public int spinTicks(double slowness) {
        return Math.max(1, spinLengthTicks(slowness) - 2);
    }

    // La versión en patada de esta acción (las que no la tienen se quedan igual)
    public SpinAction asKick() {
        return switch (this) {
            case CHARGE_START -> KICK_CHARGE_START;
            case SPIN -> KICK_SPIN;
            case GREAT_SPIN -> KICK_GREAT_SPIN;
            default -> this;
        };
    }

    // La acción con ese número, o null si no existe (mensaje de una versión distinta del mod)
    public static SpinAction byId(int id) {
        SpinAction[] all = values();
        return id >= 0 && id < all.length ? all[id] : null;
    }
}
