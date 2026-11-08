package com.comfyghoster.comfyspack;

import com.comfyghoster.comfyspack.client.CompassHud;
import com.comfyghoster.comfyspack.client.CompassLayer;
import com.comfyghoster.comfyspack.client.PouchLayer;
import com.comfyghoster.comfyspack.client.StatusHud;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// Esta clase solo se carga en el cliente (el juego con ventana), nunca en un servidor dedicado
@Mod(value = ComfysPack.MODID, dist = Dist.CLIENT)
public class ComfysPackClient {
    public ComfysPackClient(IEventBus modEventBus, ModContainer container) {
        // Añade el botón "Config" en el menú de Mods para cambiar las opciones desde el juego
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modEventBus.addListener(ComfysPackClient::addLayers);
        // La barra de brújula de arriba de la pantalla
        modEventBus.addListener(CompassHud::registerLayer);
        // El retrato con las barras de vida, hambre y maná (arriba a la izquierda)
        modEventBus.addListener(StatusHud::registerLayer);
        // Nuestra hotbar con el estilo del inventario
        modEventBus.addListener(com.comfyghoster.comfyspack.client.Hotbar::registerLayer);
        // Solo al probar desde el proyecto (runClient + run/comfyspack-preview.txt): capturas del HUD
        com.comfyghoster.comfyspack.client.DevHudShot.init();
        // Pausar las animaciones de EMF (Fresh Animations) en el retrato
        modEventBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) -> event.enqueueWork(
                com.comfyghoster.comfyspack.client.Portrait::registerEmfPause));
    }

    // El saco de la cadera: se añade al dibujo de los jugadores (hay uno para cada tipo de brazos, normales y finos)
    private static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            EntityRenderer<? extends Player> renderer = event.getSkin(skin);
            if (renderer instanceof PlayerRenderer playerRenderer) {
                playerRenderer.addLayer(new PouchLayer(playerRenderer));
                playerRenderer.addLayer(new CompassLayer(playerRenderer));
            }
        }
    }
}
