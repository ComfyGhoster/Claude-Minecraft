package com.comfyghoster.comfyscaptions;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

// Clase principal. Solo de cliente: los subtítulos son algo que se dibuja en tu pantalla
@Mod(value = ComfysCaptions.MODID, dist = Dist.CLIENT)
public class ComfysCaptions {
    public static final String MODID = "comfyscaptions";

    public ComfysCaptions(IEventBus modEventBus, ModContainer container) {
        // Crea config/comfyscaptions-client.toml y el botón "Config" del menú de Mods
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);

        // Bus del MOD: registrar nuestra capa del HUD (justo encima de la de subtítulos vanilla)
        modEventBus.addListener(ComfysCaptions::registerLayers);
        // Bus del JUEGO: cada frame, antes de dibujar la capa de subtítulos vanilla, la cancelamos
        NeoForge.EVENT_BUS.addListener(ComfysCaptions::onRenderLayer);
    }

    private static void registerLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.SUBTITLE_OVERLAY,
                ResourceLocation.fromNamespaceAndPath(MODID, "captions"), CaptionOverlay.INSTANCE::render);
    }

    // Así no salen los subtítulos duplicados (los feos de vanilla + los nuestros) si la opción vanilla está activada
    private static void onRenderLayer(RenderGuiLayerEvent.Pre event) {
        if (event.getName().equals(VanillaGuiLayers.SUBTITLE_OVERLAY)
                && Config.ENABLED.get() && Config.HIDE_VANILLA.get()) {
            event.setCanceled(true);
        }
    }
}
