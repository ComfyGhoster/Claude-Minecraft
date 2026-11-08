package com.comfyghoster.comfysthoughts;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// Esta clase solo se carga en el cliente (el juego con ventana), nunca en un servidor dedicado
@Mod(value = ComfysThoughts.MODID, dist = Dist.CLIENT)
public class ComfysThoughtsClient {
    public ComfysThoughtsClient(IEventBus modEventBus, ModContainer container) {
        // Añade el botón "Config" en el menú de Mods para cambiar las opciones desde el juego
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        // Al terminar de cargar el juego (cuando ya se sabe qué mods hay) se mira UNA vez si está Cinematic Respawn
        modEventBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(CinematicRespawnCompat::init));
    }
}
