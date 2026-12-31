package com.comfyghoster.comfyscamera;

import org.slf4j.Logger;

import com.comfyghoster.comfyscamera.client.CameraEvents;
import com.mojang.logging.LogUtils;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// Clase principal de Comfy's Camera: la cámara en tercera persona (al hombro, cenital y frontal). Solo de cliente (la cámara es cosa de tu
// pantalla: el servidor no tiene nada que hacer aquí)
@Mod(value = ComfysCamera.MODID, dist = Dist.CLIENT)
public class ComfysCamera {
    public static final String MODID = "comfyscamera";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ComfysCamera(IEventBus modEventBus, ModContainer container) {
        // Crea config/comfyscamera-client.toml
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modEventBus.addListener(CameraEvents::registerKeys);
        CameraEvents.init();
        // Las pruebas de desarrollo (src/dev/java): solo existen al probar desde el proyecto, no van en el jar. Se buscan por su nombre
        if (!FMLEnvironment.production) {
            try {
                Class.forName("com.comfyghoster.comfyscamera.client.DevTests").getMethod("init").invoke(null);
            } catch (ReflectiveOperationException | LinkageError e) {
                // (sin las pruebas: no pasa nada)
            }
        }
    }
}
