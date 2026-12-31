package com.comfyghoster.comfysmonitor;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import com.comfyghoster.comfysmonitor.core.StartupProfiler;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// Clase principal de Comfy's Monitor. Es solo de cliente (dist = CLIENT): mide tu juego en tu PC. En un mundo de un jugador también mide
// el servidor integrado (que corre dentro de tu juego). El valor de @Mod debe coincidir con mod_id en gradle.properties
@Mod(value = ComfysMonitor.MODID, dist = Dist.CLIENT)
public class ComfysMonitor {
    public static final String MODID = "comfysmonitor";

    public ComfysMonitor(IEventBus modEventBus, ModContainer container) {
        // Crea config/comfysmonitor-client.toml
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        // Botón "Config" en el menú de Mods
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        // Cuánto tarda en cargar el juego (por fases y por mod): empieza a medir ya mismo
        StartupProfiler.begin(modEventBus);
        // Teclas, mini panel y todos los relojes del monitor
        MonitorEvents.register(modEventBus);
        // Las pruebas de desarrollo (src/dev/java) no van en el jar: se buscan por su nombre, solo al probar desde el proyecto (runClient)
        if (!FMLEnvironment.production) {
            try {
                Class.forName("com.comfyghoster.comfysmonitor.dev.DevTests").getMethod("init").invoke(null);
            } catch (ReflectiveOperationException | LinkageError e) {
                // (sin las pruebas: no pasa nada)
            }
        }
    }
}
