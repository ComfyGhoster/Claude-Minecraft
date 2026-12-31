package com.comfyghoster.comfyscinematics;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;

// Clase principal del mod. Las cinemáticas son cámara y pantalla (solo cliente), pero la caída del cielo de quien entra por primera vez
// la lleva también el servidor, para que los demás jugadores la vean en tiempo real: por eso el mod está en los dos lados. El valor de
// @Mod debe coincidir con mod_id
@Mod(ComfysCinematics.MODID)
public class ComfysCinematics {
    public static final String MODID = "comfyscinematics";
    public static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();

    public ComfysCinematics(IEventBus modEventBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        container.registerConfig(ModConfig.Type.COMMON, Config.COMMON_SPEC);
        modEventBus.addListener(FirstFallNetwork::register);
        if (FMLEnvironment.dist == Dist.CLIENT) {
            // (en otra clase para que el servidor no cargue nada del cliente)
            ClientInit.init(modEventBus, container);
        }
    }
}