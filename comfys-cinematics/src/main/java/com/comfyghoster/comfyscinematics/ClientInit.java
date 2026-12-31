package com.comfyghoster.comfyscinematics;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.common.NeoForge;

// Lo que solo existe en el cliente
final class ClientInit {
    private ClientInit() {
    }

    static void init(IEventBus modEventBus) {
        // Todo pasa en estos tres: el director (estado, cámara y pantalla), la guardia de ventanas ajenas y el detector de hordas
        NeoForge.EVENT_BUS.register(CinematicDirector.class);
        NeoForge.EVENT_BUS.register(ScreenGuard.class);
        NeoForge.EVENT_BUS.register(HordeWatcher.class);
        // El efecto del teletransporte (viento, hojas y luz; y el vuelo desde el cielo en los saltos largos)
        NeoForge.EVENT_BUS.register(TeleportFx.class);
        // La capa de animación de la pose de caída (Player Animator)
        modEventBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(FallPose::registerLayer));
        // Solo al probar el mod desde la carpeta del proyecto (runClient)
        DevCinematicTest.init();
        DevTeleportTest.init();
    }
}