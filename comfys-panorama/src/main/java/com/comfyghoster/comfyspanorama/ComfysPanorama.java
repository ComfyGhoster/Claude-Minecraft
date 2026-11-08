package com.comfyghoster.comfyspanorama;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// Clase principal del mod. El valor de @Mod debe coincidir con mod_id en gradle.properties.
// El mod es solo de cliente (dist = CLIENT): en un servidor dedicado ni siquiera se carga
@Mod(value = ComfysPanorama.MODID, dist = Dist.CLIENT)
public class ComfysPanorama {
    public static final String MODID = "comfyspanorama";

    public ComfysPanorama(IEventBus modEventBus, ModContainer container) {
        // Crea config/comfyspanorama-client.toml
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        // Añade el botón "Config" en el menú de Mods para cambiar las opciones desde el juego
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        // Registra la tecla (aparece en Opciones > Controles)
        modEventBus.addListener(ClientEvents::registerKeys);
    }
}
