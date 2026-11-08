package com.comfyghoster.comfystales;

import net.minecraft.server.level.ServerPlayer;

// Una habilidad activa (se usa con Ctrl+F). Cada raza tiene las suyas (Race.Ability con Kind.ACTIVE); aquí está lo que
// hacen de verdad, en el servidor
public interface ActiveAbility {
    // Ticks de recarga (20 = 1 segundo)
    int cooldownTicks();

    // Lanza la habilidad. Ya se ha comprobado que es de su raza y que no está en recarga
    void cast(ServerPlayer player);
}
