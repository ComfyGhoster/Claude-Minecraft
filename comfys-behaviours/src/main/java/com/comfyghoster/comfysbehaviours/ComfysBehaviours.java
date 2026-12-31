package com.comfyghoster.comfysbehaviours;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

// COMFY'S BEHAVIOURS: un "cajón" de MECÁNICAS pequeñas y puntuales, para no crear un mod nuevo por cada una. Cada mecánica vive en
// su propia clase (paquete mechanics, y sus mixins en mixin) y tiene su opción en Config, así se puede apagar por separado (también
// desde el menú de ajustes de Comfy's HUD, la tecla J, que lista solo los mods comfys*).
// Mecánicas:
//  - FenceHitbox: vallas, puertas de valla y muros que los jugadores pueden saltar (su colisión, para jugadores, es la que se ve)
@Mod(ComfysBehaviours.MODID)
public class ComfysBehaviours {
    public static final String MODID = "comfysbehaviours";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ComfysBehaviours(IEventBus modEventBus, ModContainer container) {
        // COMMON (config/comfysbehaviours-common.toml): las mecánicas cambian colisiones y movimiento, así que el servidor y el cliente
        // tienen que pensar lo mismo
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }
}
