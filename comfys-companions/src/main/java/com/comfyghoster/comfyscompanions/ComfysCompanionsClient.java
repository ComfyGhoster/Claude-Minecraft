package com.comfyghoster.comfyscompanions;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

// Esta clase solo se carga en el cliente (el juego con ventana), nunca en un servidor dedicado
@Mod(value = ComfysCompanions.MODID, dist = Dist.CLIENT)
public class ComfysCompanionsClient {
    public ComfysCompanionsClient(IEventBus modEventBus, ModContainer container) {
        // Añade el botón "Config" en el menú de Mods para cambiar las opciones desde el juego
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modEventBus.addListener(ComfysCompanionsClient::registerKeys);
        // La capa de animación hay que crearla antes de que aparezca ningún jugador, pero en el "client setup" y en el hilo principal: si
        // varios mods la registran a la vez al construirse (en paralelo), Player Animator puede romperse y el juego no arranca
        modEventBus.addListener(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent.class,
                event -> event.enqueueWork(GesturePlayer::registerLayer));
        // Solo al probar desde el proyecto: Asha peleando como el jugador (run/comfyscompanions-pelea.txt)
        DevFightTest.init();
        // (y Asha sentándose con una canción para descansar: run/comfyscompanions-cancion.txt)
        DevRestSongTest.init();
        com.comfyghoster.comfyscompanions.client.DevScreenTest.init();
    }

    private static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(ClientEvents.COME_ON_KEY);
        event.register(ClientEvents.GO_AWAY_KEY);
        event.register(ClientEvents.MENU_KEY);
    }
}
