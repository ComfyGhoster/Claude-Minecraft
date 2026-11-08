package com.comfyghoster.comfysmovements;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

// Clase principal del mod. El valor de @Mod debe coincidir con mod_id en gradle.properties
@Mod(ComfysMovements.MODID)
public class ComfysMovements {
    public static final String MODID = "comfysmovements";
    public static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    public ComfysMovements(IEventBus modEventBus, ModContainer container) {
        // config/comfysmovements-common.toml (fuerza de los impulsos, cooldowns) y
        // config/comfysmovements-client.toml (los círculos del HUD)
        container.registerConfig(ModConfig.Type.COMMON, Config.COMMON_SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, Config.CLIENT_SPEC);

        modEventBus.addListener(ModNetwork::register);
    }
}
