package com.comfyghoster.comfyscore;

import com.comfyghoster.comfyscore.client.ConfigMigration;
import com.comfyghoster.comfyscore.client.EmfBridge;
import com.comfyghoster.comfyscore.client.ArmGuard;
import com.comfyghoster.comfyscore.client.FirstPersonArms;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// La parte de cliente de Core (el juego con ventana). En un servidor dedicado esta clase ni se carga
@Mod(value = ComfysCore.MODID, dist = Dist.CLIENT)
public class ComfysCoreClient {
    public ComfysCoreClient(IEventBus modEventBus, ModContainer container) {
        // Antes de crear config/comfyscore-client.toml: si es la primera vez, se apuntan los valores que el jugador tenía en los archivos
        // de Movements y Combat (de ahí venían estas opciones) para copiarlos en cuanto se cargue el archivo nuevo
        ConfigMigration.prepare();
        container.registerConfig(ModConfig.Type.CLIENT, CoreConfig.CLIENT_SPEC);
        modEventBus.addListener(ModConfigEvent.Loading.class, ConfigMigration::onLoading);
        // El reloj del viento (se para con la pausa)
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre.class,
                com.comfyghoster.comfyscore.api.client.WorldWind::onFrame);
        // El botón "Config" en el menú de Mods
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        // Con todos los mods ya construidos, en el hilo principal:
        // - la capa de los brazos en primera persona (tiene que existir antes de que aparezca ningún jugador, pero no en el constructor: los
        //   mods se construyen a la vez y la lista de capas de Player Animator no aguanta que dos mods añadan capas al mismo tiempo)
        // - que EMF (Fresh Animations) no tape las animaciones de los mods Comfy's
        modEventBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(() -> {
            FirstPersonArms.registerLayer();
            ArmGuard.registerLayer();
            EmfBridge.register();
        }));
    }
}
