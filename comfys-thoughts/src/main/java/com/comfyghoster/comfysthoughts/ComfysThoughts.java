package com.comfyghoster.comfysthoughts;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

// Clase principal del mod. El valor de @Mod debe coincidir con mod_id en gradle.properties
@Mod(ComfysThoughts.MODID)
public class ComfysThoughts {
    public static final String MODID = "comfysthoughts";
    public static final Logger LOGGER = LogUtils.getLogger();

    // El constructor es lo primero que se ejecuta cuando NeoForge carga el mod
    public ComfysThoughts(IEventBus modEventBus, ModContainer modContainer) {
        // Registramos los sonidos de los pensamientos
        ModSounds.SOUNDS.register(modEventBus);

        // Crea config/comfysthoughts-client.toml. Es de tipo CLIENT porque todo (probabilidades, efectos...)
        // se decide en el juego de cada jugador, no en el servidor
        modContainer.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
    }
}
