package com.comfyghoster.comfysscarymonsters;

import com.comfyghoster.comfysscarymonsters.client.BowClient;
import com.comfyghoster.comfysscarymonsters.client.CrawlClient;
import com.comfyghoster.comfysscarymonsters.client.EmfCompat;
import com.comfyghoster.comfysscarymonsters.client.GrabClient;
import com.comfyghoster.comfysscarymonsters.client.StealthClient;
import com.comfyghoster.comfysscarymonsters.client.MobAnimClient;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

// Esta clase solo se carga en el cliente (el juego con ventana), nunca en un servidor dedicado
@Mod(value = ComfysScaryMonsters.MODID, dist = Dist.CLIENT)
public class ComfysScaryMonstersClient {
    public ComfysScaryMonstersClient(IEventBus modEventBus, ModContainer container) {
        // config/comfysscarymonsters-client.toml: opciones solo visuales
        container.registerConfig(ModConfig.Type.CLIENT, ClientConfig.SPEC);
        // Añade el botón "Config" en el menú de Mods para cambiar las opciones desde el juego
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        // Con los mods ya cargados: que EMF (Fresh Animations) no tape nuestras animaciones
        modEventBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(EmfCompat::register));
        // Al recargar los recursos, las caras pintadas (FaceExpressions) se rehacen con las texturas nuevas
        modEventBus.addListener(net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent.class, event -> event.registerReloadListener(
                (net.minecraft.server.packs.resources.ResourceManagerReloadListener) manager -> com.comfyghoster.comfysscarymonsters.client.FaceExpressions.clear()));
        // Pruebas de desarrollo (src/dev/java, ver build.gradle): solo existen al probar el mod con runClient, nunca en el jar que se publica
        if (!net.neoforged.fml.loading.FMLEnvironment.production) {
            try {
                Class.forName("com.comfyghoster.comfysscarymonsters.client.DevTests").getMethod("init").invoke(null);
            } catch (ReflectiveOperationException | LinkageError e) {
                // (sin las pruebas: no pasa nada)
            }
        }
        // La barra de "pulsa espacio para soltarte", justo debajo de la mira
        modEventBus.addListener(RegisterGuiLayersEvent.class, event -> event.registerAbove(VanillaGuiLayers.CROSSHAIR,
                ResourceLocation.fromNamespaceAndPath(ComfysScaryMonsters.MODID, "grab_escape"), GrabClient::renderHud));
        // Sigilo: el ojo de detección sobre los monstruos que te han notado (y flechas en el borde para los que no ves)
        modEventBus.addListener(RegisterGuiLayersEvent.class, event -> event.registerAbove(VanillaGuiLayers.CROSSHAIR,
                ResourceLocation.fromNamespaceAndPath(ComfysScaryMonsters.MODID, "stealth_indicator"), StealthClient::renderHud));
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderLevelStageEvent.class, StealthClient::onRenderLevel);
        // Luna zombie: el aviso del anochecer (arriba, discreto)
        modEventBus.addListener(RegisterGuiLayersEvent.class, event -> event.registerAbove(VanillaGuiLayers.CROSSHAIR,
                ResourceLocation.fromNamespaceAndPath(ComfysScaryMonsters.MODID, "zombie_moon_warning"),
                com.comfyghoster.comfysscarymonsters.client.ZombieMoonClient::renderHud));
        // Cada tick: caída al suelo de los que gatean, animaciones acabadas y pulsaciones para soltarse
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> {
            CrawlClient.tick();
            MobAnimClient.tick();
            // (los dobles, después: miran si el mob gatea o está en otra animación)
            com.comfyghoster.comfysscarymonsters.client.MobDoubles.tick();
            GrabClient.tick();
            com.comfyghoster.comfysscarymonsters.client.ZombieMoonClient.tick();
        });
        // Agarrado: sin moverse ni atacar/usar, cámara que tiembla y brazos arriba en primera persona
        NeoForge.EVENT_BUS.addListener(MovementInputUpdateEvent.class, GrabClient::onMovementInput);
        NeoForge.EVENT_BUS.addListener(InputEvent.InteractionKeyMappingTriggered.class, GrabClient::onInteractionKey);
        NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeCameraAngles.class, GrabClient::onCameraAngles);
        NeoForge.EVENT_BUS.addListener(RenderHandEvent.class, GrabClient::onRenderHand);
        // El arco a la espalda de los esqueletos: una capa más al dibujar mobs humanoides
        modEventBus.addListener(EntityRenderersEvent.AddLayers.class, BowClient::addLayers);
        // Al salir del mundo, olvidar todo
        NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> {
            GrabClient.reset();
            MobAnimClient.clear();
            com.comfyghoster.comfysscarymonsters.client.MobDoubles.clear();
            BowClient.clear();
            CrawlClient.clear();
            StealthClient.clear();
            com.comfyghoster.comfysscarymonsters.client.ZombieMoonClient.clear();
            com.comfyghoster.comfysscarymonsters.moon.MoonClientState.clear();
        });
    }
}
