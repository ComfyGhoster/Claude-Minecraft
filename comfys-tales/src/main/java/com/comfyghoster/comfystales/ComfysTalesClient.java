package com.comfyghoster.comfystales;

import com.comfyghoster.comfystales.client.AbilityAnimator;
import com.comfyghoster.comfystales.client.AbilityHud;
import com.comfyghoster.comfystales.client.ClientAbilities;
import com.comfyghoster.comfystales.client.ClientRaces;
import com.comfyghoster.comfystales.client.DeerHopController;
import com.comfyghoster.comfystales.client.DeerStepAnimator;
import com.comfyghoster.comfystales.client.ElfLayer;
import com.comfyghoster.comfystales.client.EmfCompat;
import com.comfyghoster.comfystales.client.LegSweepCompat;
import com.comfyghoster.comfystales.client.PanoramaCapture;
import com.comfyghoster.comfystales.client.RootsRenderer;
import com.comfyghoster.comfystales.client.TalesClientConfig;
import com.comfyghoster.comfystales.client.TitleScreenHook;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

// Esta clase solo se carga en el cliente (el juego con ventana), nunca en un servidor dedicado
@Mod(value = ComfysTales.MODID, dist = Dist.CLIENT)
public class ComfysTalesClient {
    public ComfysTalesClient(IEventBus modEventBus, ModContainer container) {
        // Abrir la pantalla cuando el servidor lo pide (en cuanto no haya otra pantalla delante) y olvidar las razas al salir
        NeoForge.EVENT_BUS.register(ClientRaces.class);
        NeoForge.EVENT_BUS.register(com.comfyghoster.comfystales.client.CreatorHold.class);
        // Las capas de animación hay que crearlas antes de que aparezca ningún jugador: la carrera a saltitos del elfo y
        // la de lanzar habilidades
        // (en el "client setup" y en el hilo principal: si varios mods las registran a la vez al construirse, en paralelo, Player Animator
        // puede romperse y el juego no arranca)
        modEventBus.addListener(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent.class, event -> event.enqueueWork(() -> {
            DeerStepAnimator.registerLayer();
            AbilityAnimator.registerLayer();
        }));
        NeoForge.EVENT_BUS.register(DeerStepAnimator.class);
        NeoForge.EVENT_BUS.register(AbilityAnimator.class);
        // Y los brincos de verdad de tu propio personaje
        NeoForge.EVENT_BUS.register(DeerHopController.class);
        // El guardarropa: lo que sabe el cliente, las formas 3D de las prendas y, sobre el modelo, en este orden: el cuerpo en
        // ropa interior, las prendas (también en los zombis) y las orejas y la capa de los elfos
        NeoForge.EVENT_BUS.register(com.comfyghoster.comfystales.client.ClientWardrobe.class);
        // Los huecos de la ropa en el inventario de Minecraft (con Comfy's HUD no: tiene los suyos)
        if (!net.neoforged.fml.ModList.get().isLoaded("comfyshud")) {
            NeoForge.EVENT_BUS.register(com.comfyghoster.comfystales.client.ClothingColumn.class);
        }
        NeoForge.EVENT_BUS.register(com.comfyghoster.comfystales.client.NakedLayer.class);
        // Las piernas del elfo se esconden (van sus patas de ciervo): ElfLayer.onRenderPlayer
        NeoForge.EVENT_BUS.register(ElfLayer.class);
        NeoForge.EVENT_BUS.register(com.comfyghoster.comfystales.client.HairPhysics.class);
        modEventBus.addListener(EntityRenderersEvent.RegisterLayerDefinitions.class,
                com.comfyghoster.comfystales.client.GarmentModels::registerLayers);
        modEventBus.addListener(EntityRenderersEvent.AddLayers.class, com.comfyghoster.comfystales.client.NakedLayer::register);
        modEventBus.addListener(EntityRenderersEvent.AddLayers.class, com.comfyghoster.comfystales.client.GarmentLayer::register);
        // Al recargar los recursos, el relieve de las prendas se vuelve a leer de sus texturas
        modEventBus.addListener(net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent.class, event -> event.registerReloadListener(
                (net.minecraft.server.packs.resources.ResourceManagerReloadListener) manager -> {
                    com.comfyghoster.comfystales.client.GarmentMesh.clear();
                    // (y las caras de Minecraft: con otro paquete de recursos pueden ser otras)
                    com.comfyghoster.comfystales.client.ClientAppearance.clearPainted();
                }));
        // Las orejas y el manto de los elfos, sobre el modelo del jugador
        modEventBus.addListener(EntityRenderersEvent.AddLayers.class, ElfLayer::register);
        // El personaje creado (pantalla de creación): su cabeza pintada, el pelo y la barba 3D y el pecho (la cabeza de la skin se esconde)
        modEventBus.addListener(EntityRenderersEvent.AddLayers.class, com.comfyghoster.comfystales.client.CharacterLayer::register);
        NeoForge.EVENT_BUS.register(com.comfyghoster.comfystales.client.CharacterLayer.class);
        // Las caras animadas (ojos que parpadean, boca al hablar, expresiones), en jugadores y compañeros
        modEventBus.addListener(EntityRenderersEvent.AddLayers.class, com.comfyghoster.comfystales.client.FaceLayer::register);
        // Habilidades activas: la tecla (Ctrl+F), sus recargas y el indicador junto a la barra de objetos
        modEventBus.addListener(RegisterKeyMappingsEvent.class, ClientAbilities::registerKeys);
        NeoForge.EVENT_BUS.register(ClientAbilities.class);
        modEventBus.addListener(RegisterGuiLayersEvent.class, event -> event.registerAbove(VanillaGuiLayers.HOTBAR,
                ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "ability"), AbilityHud::render));
        // Las raíces en los pies de los enraizados
        NeoForge.EVENT_BUS.register(RootsRenderer.class);
        // Con los mods ya cargados: que EMF (Fresh Animations) no tape nuestras animaciones
        modEventBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(EmfCompat::register));
        // Con Comfy's Combat: los barridos de pierna del elfo levantan sus hojas
        modEventBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(LegSweepCompat::register));
        // Opciones del cliente (menú de historia) y el enganche que sustituye el menú principal de Minecraft y pone su música
        container.registerConfig(ModConfig.Type.CLIENT, TalesClientConfig.SPEC);
        // La pantalla de ajustes de la lista de mods (las mismas opciones están en Ajustes > Cuentos de Comfy)
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        NeoForge.EVENT_BUS.register(TitleScreenHook.class);
        // La pausa con la estética del menú (TalesPause): sus opciones en texto, y los botones de otros mods en "Más opciones"
        NeoForge.EVENT_BUS.register(com.comfyghoster.comfystales.client.TalesPause.class);
        // Las pantallas de espera (generando mundo, cargando terreno...) con la estética del menú
        NeoForge.EVENT_BUS.register(com.comfyghoster.comfystales.client.TalesLoadingScreens.class);
        NeoForge.EVENT_BUS.register(com.comfyghoster.comfystales.client.loading.WorldEntryScreen.class);
        NeoForge.EVENT_BUS.register(com.comfyghoster.comfystales.client.loading.EntryView.class);
        // /comfystales panorama <menu|race>: tus propios fondos, sacados desde tu mundo
        NeoForge.EVENT_BUS.register(PanoramaCapture.class);
        // /comfystales intro ...: grabar tu propia intro desde tu mundo
        NeoForge.EVENT_BUS.register(com.comfyghoster.comfystales.client.intro.IntroRecorder.class);
        // Las pruebas de desarrollo: solo existen al probar desde el proyecto (runClient), no van en el jar (ver src/dev/java)
        if (!FMLEnvironment.production) {
            try {
                Class.forName("com.comfyghoster.comfystales.DevTests").getMethod("init").invoke(null);
            } catch (ReflectiveOperationException | LinkageError e) {
                // (sin las pruebas: no pasa nada)
            }
        }
    }
}
