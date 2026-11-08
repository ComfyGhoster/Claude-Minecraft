package com.comfyghoster.comfysquietchat;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// Clase principal del mod. El valor de @Mod debe coincidir con mod_id en gradle.properties.
// Solo de cliente (dist = CLIENT): el chat en pantalla es algo visual, el servidor no tiene nada que hacer aquí
@Mod(value = ComfysQuietChat.MODID, dist = Dist.CLIENT)
public class ComfysQuietChat {
    public static final String MODID = "comfysquietchat";

    public ComfysQuietChat(ModContainer container) {
        // Crea config/comfysquietchat-client.toml
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        // Botón "Config" en el menú de Mods para cambiar las opciones desde el juego
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
