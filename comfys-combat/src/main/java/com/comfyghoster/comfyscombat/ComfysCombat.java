package com.comfyghoster.comfyscombat;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

// Clase principal del mod. El valor de @Mod debe coincidir con mod_id en gradle.properties
@Mod(ComfysCombat.MODID)
public class ComfysCombat {
    public static final String MODID = "comfyscombat";
    public static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    public ComfysCombat(IEventBus modEventBus, ModContainer container) {
        // config/comfyscombat-common.toml: tiempos de carga, radios, daño, cooldown...
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        modEventBus.addListener(ModNetwork::register);
        // El efecto "Aturdido" del combate a mano
        ModEffects.register(modEventBus);
    }
}
