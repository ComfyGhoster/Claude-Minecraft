package com.comfyghoster.comfyspack;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

// Clase principal del mod. El valor de @Mod debe coincidir con mod_id en gradle.properties
@Mod(ComfysPack.MODID)
public class ComfysPack {
    public static final String MODID = "comfyspack";
    public static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    public ComfysPack(IEventBus modEventBus, ModContainer container) {
        // config/comfyspack-client.toml: lo que ve cada jugador (es todo del cliente)
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
    }
}
