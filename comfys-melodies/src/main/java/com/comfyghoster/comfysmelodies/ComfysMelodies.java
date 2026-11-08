package com.comfyghoster.comfysmelodies;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// Clase principal. El mod es solo de cliente (dist = CLIENT): la música suena en tu PC, el servidor no se entera
@Mod(value = ComfysMelodies.MODID, dist = Dist.CLIENT)
public class ComfysMelodies {
    public static final String MODID = "comfysmelodies";

    public ComfysMelodies(IEventBus modEventBus, ModContainer container) {
        // Crea config/comfysmelodies-client.toml
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        // Botón "Config" en el menú de Mods
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        // La lista de canciones (tracks.json) se lee al cargar los recursos y cada vez que se recargan (F3+T)
        modEventBus.addListener((RegisterClientReloadListenersEvent event) -> event.registerReloadListener(TrackLibrary.INSTANCE));
    }
}
