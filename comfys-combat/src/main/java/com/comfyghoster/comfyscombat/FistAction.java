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
    JUMP_STAB_LAND,
    // Estocada en picado con espada (en el aire mirando abajo): empieza a caer clavando la espada, y el golpe al llegar abajo
    PLUNGE_START,
    PLUNGE_LAND,
    // Un golpe a mano (puñetazo o patada) a un bloque que se está picando. En "combo" va qué golpe es (client.MiningMoves): el
    // servidor hace sonar la voz de vez en cuando y se lo enseña a los demás
    BLOCK_STRIKE,
    // El giro en horizontal en el aire tras el mortal hacia atrás (AirTornado): empieza y acaba
    TORNADO_START,
    TORNADO_STOP,
    // Barrida de patada atacando mientras se desliza, y patada en picado atacando tras el doble salto (Comfy's Movements)
    SLIDE_KICK,
    DIVE_KICK,
    // Nadando: el primer golpe tras un dash en el agua puede enganchar al enemigo ("armado"), y soltarlo
    LATCH_ARM,
    LATCH_RELEASE,
    // Arco en el aire: al disparar, la voltereta hacia atrás (para que la vean los demás)
    AIR_BOW_FLIP,
    // (Solo al propio jugador) acabas de bloquear un golpe (guardia o escudo): se abre la ventana del contraataque (riposte)
    BLOCKED,
    // Acabas de colocar un bloque (en "combo", el brazo: 0 = derecho, 1 = izquierdo): solo para que los demás vean el gesto
    BLOCK_PLACE,
    // Mazazo en picado (en el aire mirando abajo con el mazo): alza el mazo, empieza a bajarlo y golpea
    MACE_DIVE,
    MACE_DIVE_SWING,
    MACE_DIVE_HIT,
    // ...o llega al suelo sin haber dado a nadie: el mazo golpea el suelo
    MACE_DIVE_LAND,
    // Desde muy alto: se pone cabeza abajo con el mazo por delante, y el mazo amortigua la caída ("combo" 1 = una caída enorme). El segundo lo
    // decide el servidor
    MACE_DIVE_TURN,
    MACE_DIVE_CUSHION;

    public static FistAction byId(int id) {
        FistAction[] all = values();
        return id >= 0 && id < all.length ? all[id] : null;
    }
}
