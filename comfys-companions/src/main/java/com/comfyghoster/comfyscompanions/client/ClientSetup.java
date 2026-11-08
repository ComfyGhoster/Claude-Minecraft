package com.comfyghoster.comfyscompanions.client;

import com.comfyghoster.comfyscompanions.ComfysCompanions;
import com.comfyghoster.comfyscompanions.ModEntities;
import com.comfyghoster.comfyscompanions.ModMenus;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

// Registra lo que solo existe en el cliente: cómo se dibuja la compañera y su pantalla de equipo
@EventBusSubscriber(modid = ComfysCompanions.MODID, value = Dist.CLIENT)
public class ClientSetup {
    private ClientSetup() {
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.COMPANION.get(), CompanionRenderer::new);
    }

    // Las piernas con rodilla y los brazos con codo (ver LimbModels)
    @SubscribeEvent
    static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LimbModels.KNEES, LimbModels::createKnees);
        event.registerLayerDefinition(LimbModels.ARMS_SLIM, () -> LimbModels.createArms(true));
        event.registerLayerDefinition(LimbModels.ARMS_WIDE, () -> LimbModels.createArms(false));
    }

    // La capa del codo del gesto, para el modelo de jugador ancho y el fino
    @SubscribeEvent
    static void addPlayerLayers(EntityRenderersEvent.AddLayers event) {
        PlayerElbowLayer.addTo(event);
    }

    @SubscribeEvent
    static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.COMPANION.get(), CompanionScreen::new);
    }

    // La capa del subtítulo de las frases, por encima de todo lo demás
    @SubscribeEvent
    static void registerLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(ComfysCompanions.MODID, "voice_subtitle"), SubtitleOverlay::render);
        event.registerAboveAll(ResourceLocation.fromNamespaceAndPath(ComfysCompanions.MODID, "asha_subtitle"), AshaSubtitleOverlay::render);
    }
}
