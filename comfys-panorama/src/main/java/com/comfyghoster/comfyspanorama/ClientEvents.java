package com.comfyghoster.comfyspanorama;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

// Eventos del cliente: la tecla, el campo de visión y la capa de las franjas
@EventBusSubscriber(modid = ComfysPanorama.MODID, value = Dist.CLIENT)
public class ClientEvents {
    // Tecla H por defecto, cambiable en Opciones > Controles (categoría "Comfy's Panorama")
    private static final KeyMapping TOGGLE_KEY = new KeyMapping("key." + ComfysPanorama.MODID + ".toggle",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "key.categories." + ComfysPanorama.MODID);

    // Tope del campo de visión: por encima de esto la imagen se deforma demasiado
    private static final double MAX_FOV = 170.0;

    private ClientEvents() {
    }

    // Lo llama el constructor del mod (evento del bus del mod)
    static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE_KEY);
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        // consumeClick() devuelve true una vez por cada pulsación
        while (TOGGLE_KEY.consumeClick()) {
            PanoramaState.toggle();
        }
    }

    // Suma los grados extra al FOV de la cámara. "usedConfiguredFov" es false cuando se calcula el de la mano,
    // y a ese no lo tocamos para que la mano no se deforme
    @SubscribeEvent
    static void onComputeFov(ViewportEvent.ComputeFov event) {
        if (event.usedConfiguredFov()) {
            float progress = PanoramaState.progress();
            if (progress > 0.0f) {
                event.setFOV(Math.min(MAX_FOV, event.getFOV() + Config.EXTRA_FOV.get() * progress));
            }
        }
    }

    // Capa de las franjas: encima de los efectos de cámara y debajo de la mira, la barra de objetos y el resto del HUD
    @SubscribeEvent
    static void registerLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS,
                ResourceLocation.fromNamespaceAndPath(ComfysPanorama.MODID, "bars"), PanoramaOverlay::renderBars);
    }
}
