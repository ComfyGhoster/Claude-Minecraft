package com.comfyghoster.comfyshud;

import com.comfyghoster.comfyshud.client.CompassHud;
import com.comfyghoster.comfyshud.client.CompassLayer;
import com.comfyghoster.comfyshud.client.PouchLayer;
import com.comfyghoster.comfyshud.client.StatusHud;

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
@Mod(value = ComfysHud.MODID, dist = Dist.CLIENT)
public class ComfysHudClient {
    public ComfysHudClient(IEventBus modEventBus, ModContainer container) {
        // Añade el botón "Config" en el menú de Mods para cambiar las opciones desde el juego (luego se cambia por nuestra pantalla de
        // ajustes: ver registerSettingsScreens)
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modEventBus.addListener(ComfysHudClient::addLayers);
        // La barra de brújula de arriba de la pantalla
        modEventBus.addListener(CompassHud::registerLayer);
        // El retrato (abajo a la izquierda) y la vida, el hambre y la armadura (arriba a la derecha): ver HudLayout
        modEventBus.addListener(StatusHud::registerLayer);
        // Nuestra hotbar con el estilo del inventario
        modEventBus.addListener(com.comfyghoster.comfyshud.client.Hotbar::registerLayer);
        // El mapa de Comfy's Atlas, en tercera persona (AtlasMap)
        modEventBus.addListener(com.comfyghoster.comfyshud.client.AtlasMap::registerLayer);
        modEventBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) -> event.enqueueWork(
                com.comfyghoster.comfyshud.client.AtlasMap::link));
        // La mira con la recarga de la herramienta (Crosshair)
        modEventBus.addListener(com.comfyghoster.comfyshud.client.Crosshair::registerLayer);
        // La viñeta roja con poca vida
        modEventBus.addListener(com.comfyghoster.comfyshud.client.LowHealthVignette::registerLayer);
        modEventBus.addListener(com.comfyghoster.comfyshud.client.LowAir::registerLayer);
        // Las pruebas de desarrollo (src/dev/java): solo existen al probar desde el proyecto, no van en el jar publicado. Se buscan por su nombre
        if (!net.neoforged.fml.loading.FMLEnvironment.production) {
            try {
                Class.forName("com.comfyghoster.comfyshud.client.DevTests").getMethod("init").invoke(null);
            } catch (ReflectiveOperationException | LinkageError e) {
                // (sin las pruebas: no pasa nada)
            }
        }
        // Al recargar los recursos, las máscaras de cristal de los orbes se vuelven a leer de sus texturas
        modEventBus.addListener(net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent.class, event -> event.registerReloadListener(
                (net.minecraft.server.packs.resources.ResourceManagerReloadListener) manager -> com.comfyghoster.comfyshud.client.Orbs.clear()));
        // Pausar las animaciones de EMF (Fresh Animations) en el retrato
        modEventBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) -> event.enqueueWork(
                com.comfyghoster.comfyshud.client.Portrait::registerEmfPause));
        // Los ajustes de los mods Comfy's: el botón "Config" de CUALQUIER mod Comfy's en la lista de mods abre nuestra pantalla de ajustes
        // (en la pestaña de ese mod) en vez de la genérica de NeoForge. Se hace al terminar de cargar, para ganar a la que puso cada mod
        modEventBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) -> event.enqueueWork(
                ComfysHudClient::registerSettingsScreens));
        // La tecla de los ajustes (por defecto la I): se registra al arrancar y se mira cada tick si la has pulsado
        modEventBus.addListener(com.comfyghoster.comfyshud.client.settings.SettingsKey::register);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(com.comfyghoster.comfyshud.client.settings.SettingsKey::tick);
    }

    private static void registerSettingsScreens() {
        for (net.neoforged.neoforgespi.language.IModInfo info : net.neoforged.fml.ModList.get().getMods()) {
            String modId = info.getModId();
            if (!modId.startsWith("comfys")) {
                continue;
            }
            net.neoforged.fml.ModList.get().getModContainerById(modId).ifPresent(mod -> mod.registerExtensionPoint(IConfigScreenFactory.class,
                    (IConfigScreenFactory) (container, parent) -> new com.comfyghoster.comfyshud.client.settings.SettingsScreen(parent, modId, true)));
        }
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
