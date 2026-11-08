package com.comfyghoster.comfyscombat;

// Lo que hace el jugador en el combate a mano. Su número (ordinal) viaja por la red: añadir solo al FINAL
public enum FistAction {
    // Un golpe de un combo (con su número de combo y de golpe)
    STRIKE,
    // Levanta la guardia de boxeo
    GUARD_START,
    // Baja la guardia (o se cancela el combo)
    GUARD_STOP,
    // Martillazo en el aire
    AIR_SMASH,
    // Patada voladora al golpear corriendo
    DROPKICK,
    // Salto con la espada (corriendo): empieza la pose de lanzarla hacia delante, y la estocada al caer
    JUMP_STAB_START,
    JUMP_STAB_LAND;

    public static FistAction byId(int id) {
        FistAction[] all = values();
        return id >= 0 && id < all.length ? all[id] : null;
    }
}
