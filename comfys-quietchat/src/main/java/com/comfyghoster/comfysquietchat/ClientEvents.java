package com.comfyghoster.comfysquietchat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

// El HUD de Minecraft se dibuja por "capas" (vida, hambre, barra de objetos, chat...).
// Antes de dibujar cada capa NeoForge lanza RenderGuiLayerEvent.Pre; si lo cancelamos, esa capa no se dibuja ese frame.
// Aquí cancelamos SOLO la capa del chat vanilla. No borramos mensajes: siguen llegando y quedan guardados
// (E33Chat los captura por su cuenta y los muestra en su ventana). Solo dejan de verse los textos flotantes.
@EventBusSubscriber(modid = ComfysQuietChat.MODID, value = Dist.CLIENT)
public class ClientEvents {

    private ClientEvents() {
    }

    @SubscribeEvent
    static void onRenderLayer(RenderGuiLayerEvent.Pre event) {
        if (!event.getName().equals(VanillaGuiLayers.CHAT) || !Config.HIDE_VANILLA_CHAT.get()) {
            return;
        }
        // Si está abierta la pantalla de chat VANILLA (E33Chat desactivado), dejamos verlo para poder escribir.
        // La ventana de E33Chat no depende de esta capa, así que con E33Chat activo esto no cambia nada
        if (Config.SHOW_WHILE_TYPING.get() && Minecraft.getInstance().screen instanceof ChatScreen) {
            return;
        }
        event.setCanceled(true);
    }
}
