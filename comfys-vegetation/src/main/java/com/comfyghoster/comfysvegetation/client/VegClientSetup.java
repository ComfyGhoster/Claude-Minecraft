package com.comfyghoster.comfysvegetation.client;

import com.comfyghoster.comfysvegetation.ComfysVegetation;

import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

// Lo del cliente que se registra al arrancar: la tecla Planear, la capa de animación y la hoja dibujada sobre los jugadores
@EventBusSubscriber(modid = ComfysVegetation.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class VegClientSetup {
    private VegClientSetup() {
    }

    @SubscribeEvent
    static void onKeys(RegisterKeyMappingsEvent event) {
        event.register(GlideClient.GLIDE_KEY);
    }

    @SubscribeEvent
    static void onSetup(FMLClientSetupEvent event) {
        event.enqueueWork(GlideAnimation::register);
    }

    @SubscribeEvent
    static void onLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                renderer.addLayer(new LeafLayer(renderer));
            }
        }
    }
}
