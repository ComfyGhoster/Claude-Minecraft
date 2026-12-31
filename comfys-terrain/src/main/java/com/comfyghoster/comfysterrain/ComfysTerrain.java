package com.comfyghoster.comfysterrain;

import org.slf4j.Logger;

import com.comfyghoster.comfysterrain.worldgen.ComfysWorldgen;
import com.mojang.logging.LogUtils;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;

// Clase principal de Comfy's Terrain: un tipo de mundo nuevo ("Comfy's Terrain") con terreno a gran escala (continentes,
// cordilleras erosionadas, mesetas, ríos de verdad y lagos) y un editor con vista previa al crear el mundo.
// Lo de servidor (generador, funciones de densidad, agua de los ríos) se apunta aquí; la pantalla del editor, en el cliente
@Mod(ComfysTerrain.MODID)
public class ComfysTerrain {
    public static final String MODID = "comfysterrain";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ComfysTerrain(IEventBus modBus, ModContainer container) {
        ComfysWorldgen.register(modBus);
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON, Config.SPEC);
        if (FMLEnvironment.dist.isClient()) {
            com.comfyghoster.comfysterrain.client.TerrainClient.init(modBus);
        }
    }
}
