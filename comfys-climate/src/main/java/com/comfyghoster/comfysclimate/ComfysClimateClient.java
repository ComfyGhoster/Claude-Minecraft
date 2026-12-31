package com.comfyghoster.comfysclimate;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// Esta clase solo se carga en el cliente (el juego con ventana)
@Mod(value = ComfysClimate.MODID, dist = Dist.CLIENT)
public class ComfysClimateClient {
    public ComfysClimateClient(IEventBus modEventBus, ModContainer container) {
        // El botón "Config" en la lista de mods (Comfy's HUD lo cambia por su pantalla de ajustes)
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        // La escarcha, el brillo del calor y el sudor en pantalla
        modEventBus.addListener(com.comfyghoster.comfysclimate.client.ClimateOverlay::register);
        // Solo al probar desde el proyecto (runClient + run/comfysclimate-prueba.txt)
        com.comfyghoster.comfysclimate.client.DevClimateTest.init();
    }
}
