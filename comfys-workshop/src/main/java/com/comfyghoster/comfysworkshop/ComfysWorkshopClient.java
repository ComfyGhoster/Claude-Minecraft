package com.comfyghoster.comfysworkshop;

import com.comfyghoster.comfysworkshop.client.WorkshopScreen;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

// Esta clase solo se carga en el cliente (el juego con ventana), nunca en un servidor dedicado
@Mod(value = ComfysWorkshop.MODID, dist = Dist.CLIENT)
public class ComfysWorkshopClient {
    public ComfysWorkshopClient(IEventBus modEventBus, ModContainer container) {
        // Botón "Config" en el menú de Mods
        container.registerExtensionPoint(net.neoforged.neoforge.client.gui.IConfigScreenFactory.class,
                net.neoforged.neoforge.client.gui.ConfigurationScreen::new);
        modEventBus.addListener(ComfysWorkshopClient::registerScreens);
    }

    // Le dice a Minecraft qué pantalla dibujar cuando el servidor abre el menú de la mesa
    private static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ComfysWorkshop.WORKSHOP_MENU.get(), WorkshopScreen::new);
    }
}
