package com.comfyghoster.comfyscritters;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

// Clase principal del mod. El valor de @Mod debe coincidir con mod_id en gradle.properties.
// Se carga en cliente y servidor: los comportamientos son lógica de servidor (IA de los animales),
// que en un mundo de un jugador también corre dentro del propio juego
@Mod(ComfysCritters.MODID)
public class ComfysCritters {
    public static final String MODID = "comfyscritters";

    public ComfysCritters(ModContainer container) {
        // Crea config/comfyscritters-common.toml (COMMON se carga en cliente y servidor y se puede editar desde el menú Mods)
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }
}
