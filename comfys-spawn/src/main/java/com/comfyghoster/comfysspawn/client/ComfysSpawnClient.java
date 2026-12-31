package com.comfyghoster.comfysspawn.client;

import com.comfyghoster.comfysspawn.ComfysSpawn;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// La parte SOLO DEL CLIENTE de Comfy's Spawn (dist = CLIENT: en un servidor dedicado esta clase ni se carga):
// el dibujo de la gran puerta, la sacudida de cámara, la pantalla de opciones y la prueba de desarrollo
@Mod(value = ComfysSpawn.MODID, dist = Dist.CLIENT)
public class ComfysSpawnClient {
    public ComfysSpawnClient(IEventBus modEventBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modEventBus.addListener(EntityRenderersEvent.RegisterRenderers.class,
                e -> e.registerBlockEntityRenderer(ComfysSpawn.GRAN_PUERTA_ENTITY.get(), GranPuertaRenderer::new));
        DoorCameraShake.init();
        DevSpawnTest.init();
    }
}
