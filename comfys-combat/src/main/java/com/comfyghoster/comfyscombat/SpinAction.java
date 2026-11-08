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
    KICK_GREAT_SPIN;

    public boolean isKick() {
        return this == KICK_CHARGE_START || this == KICK_SPIN || this == KICK_GREAT_SPIN;
    }

    public boolean isChargeStart() {
        return this == CHARGE_START || this == KICK_CHARGE_START;
    }

    public boolean isSpin() {
        return this == SPIN || this == GREAT_SPIN || this == KICK_SPIN || this == KICK_GREAT_SPIN;
    }

    public boolean isGreat() {
        return this == GREAT_SPIN || this == KICK_GREAT_SPIN;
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
