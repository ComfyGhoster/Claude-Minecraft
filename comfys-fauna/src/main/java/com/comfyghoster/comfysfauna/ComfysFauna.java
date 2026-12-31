package com.comfyghoster.comfysfauna;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

// Clase principal de Comfy's Fauna: los animales con personalidad de los mods Comfy's (parte de la historia de Comfy's Tales).
// De momento, la primera pieza: ANIMALES PISABLES (el cerdo): te subes encima, se aplasta y te hace rebotar, y te lleva al andar
@Mod(ComfysFauna.MODID)
public class ComfysFauna {
    public static final String MODID = "comfysfauna";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ComfysFauna(IEventBus modEventBus, ModContainer container) {
        // config/comfysfauna-common.toml: el servidor y el cliente deben estar de acuerdo en qué se puede pisar
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        modEventBus.addListener(ModNetwork::register);
        modEventBus.addListener(Config::onLoad);
        modEventBus.addListener(Config::onReload);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
