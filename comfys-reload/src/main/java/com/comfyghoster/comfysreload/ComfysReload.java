package com.comfyghoster.comfysreload;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// Clase principal de Comfy's Reload: RECARGAS PARCIALES al cambiar paquetes de recursos. Si lo único que cambia son texturas (del
// mismo tamaño), se cambian en su sitio en un momento en vez de rehacer todo el juego (texturas, modelos, sonidos, idiomas...), que
// con muchos mods tarda minutos y necesita el doble de memoria. Todo el trabajo está en reload/PartialReload. Solo de cliente
@Mod(value = ComfysReload.MODID, dist = Dist.CLIENT)
public class ComfysReload {
    public static final String MODID = "comfysreload";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ComfysReload(IEventBus modEventBus, ModContainer container) {
        // Crea config/comfysreload-client.toml
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        // La guardia de memoria: escucha las recolecciones de basura de Java y mide las recargas completas
        com.comfyghoster.comfysreload.reload.MemoryGuard.init();
        // Solo al probar desde el proyecto: las pruebas automáticas (src/dev/java, no van en el jar publicado)
        if (!FMLEnvironment.production) {
            startDevTests();
        }
    }

    private static void startDevTests() {
        try {
            Class.forName("com.comfyghoster.comfysreload.client.DevReloadTest").getMethod("init").invoke(null);
        } catch (ClassNotFoundException e) {
            // (sin las pruebas: nada que hacer)
        } catch (ReflectiveOperationException | LinkageError e) {
            LOGGER.warn("Could not start the dev tests", e);
        }
    }
}
