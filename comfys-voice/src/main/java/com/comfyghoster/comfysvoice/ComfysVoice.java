package com.comfyghoster.comfysvoice;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

// Clase principal del mod. El valor de @Mod debe coincidir con mod_id en gradle.properties
@Mod(ComfysVoice.MODID)
public class ComfysVoice {
    public static final String MODID = "comfysvoice";
    public static final Logger LOGGER = LogUtils.getLogger();

    // El constructor es lo primero que se ejecuta cuando NeoForge carga el mod
    public ComfysVoice(IEventBus modEventBus, ModContainer modContainer) {
        // Registramos los datos que guardamos en cada jugador. (Los sonidos NO se registran: NeoForge echaría del servidor a quien no
        // tenga el mod. Ver ModSounds)
        ModAttachments.ATTACHMENT_TYPES.register(modEventBus);

        // Crea el archivo config/comfysvoice-common.toml con las opciones del mod
        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }
}
