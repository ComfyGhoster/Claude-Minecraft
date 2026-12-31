package com.comfyghoster.comfyscinematics;

import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

// Lo que solo existe en el cliente
final class ClientInit {
    private ClientInit() {
    }

    static void init(IEventBus modEventBus, ModContainer container) {
        // El botón "Configuración" de la lista de mods
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        // Todo pasa en estos tres: el director (estado, cámara y pantalla), la guardia de ventanas ajenas y el detector de hordas
        NeoForge.EVENT_BUS.register(CinematicDirector.class);
        NeoForge.EVENT_BUS.register(ScreenGuard.class);
        NeoForge.EVENT_BUS.register(HordeWatcher.class);
        // Dormir: la noche que pasa deprisa
        NeoForge.EVENT_BUS.register(SleepClient.class);
        // El ratón no mueve a tu personaje durante las cinemáticas
        NeoForge.EVENT_BUS.register(MouseLock.class);
        // El efecto del teletransporte (viento, hojas y luz; y el vuelo desde el cielo en los saltos largos)
        NeoForge.EVENT_BUS.register(TeleportFx.class);
        // En la toma de la horda en primera persona, la cámara está en tu cabeza: tu cuerpo no se dibuja
        NeoForge.EVENT_BUS.addListener(RenderPlayerEvent.Pre.class, event -> {
            if (CinematicDirector.hidesPlayer() && event.getEntity() == Minecraft.getInstance().player) {
                event.setCanceled(true);
            }
        });
        // La capa de animación de la pose de caída (Player Animator)
        modEventBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(FallPose::registerLayer));
        // Solo al probar el mod desde la carpeta del proyecto (runClient)
        // Las pruebas de desarrollo (src/dev/java) no van en el jar: se buscan por su nombre
        if (!FMLEnvironment.production) {
            try {
                Class.forName("com.comfyghoster.comfyscinematics.DevTests").getMethod("init").invoke(null);
            } catch (ReflectiveOperationException | LinkageError e) {
                // (sin las pruebas: no pasa nada)
            }
        }
    }
}