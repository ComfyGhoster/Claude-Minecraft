package com.comfyghoster.comfyszoom;

import org.slf4j.Logger;

import com.comfyghoster.comfyszoom.client.DevZoomTest;
import com.comfyghoster.comfyszoom.client.Zoom;
import com.mojang.logging.LogUtils;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// Clase principal de Comfy's Zoom: un zoom que se siente como ENTRECERRAR LOS OJOS (viñeta en forma de almendra, pestañas, un parpadeo)
// y que en tercera persona primero lleva la cámara dentro de la cabeza del personaje. Solo de cliente
@Mod(value = ComfysZoom.MODID, dist = Dist.CLIENT)
public class ComfysZoom {
    public static final String MODID = "comfyszoom";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ComfysZoom(IEventBus modEventBus, ModContainer container) {
        // Crea config/comfyszoom-client.toml
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modEventBus.addListener(Zoom::registerKeys);
        Zoom.init();
        DevZoomTest.init();
        warnOtherZooms();
    }

    // Otros mods de zoom pueden pelear con este (los dos cambian el campo de visión). No se tocan: solo se avisa en el registro
    private static void warnOtherZooms() {
        ModList.get().getMods().forEach(mod -> {
            String id = mod.getModId();
            if (!id.equals(MODID) && (id.contains("zoom") || id.equals("zoomify") || id.equals("okzoomer"))) {
                LOGGER.warn("Comfy's Zoom: el mod '{}' ({}) también parece hacer zoom; si los dos usan la misma tecla o se ve raro, desactiva uno",
                        mod.getDisplayName(), id);
            }
        });
    }
}
