package com.comfyghoster.comfystales;

import com.comfyghoster.comfystales.client.AbilityAnimator;
import com.comfyghoster.comfystales.client.AbilityHud;
import com.comfyghoster.comfystales.client.ClientAbilities;
import com.comfyghoster.comfystales.client.ClientRaces;
import com.comfyghoster.comfystales.client.DeerHopController;
import com.comfyghoster.comfystales.client.DeerStepAnimator;
import com.comfyghoster.comfystales.client.DevPreview;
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
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

// Esta clase solo se carga en el cliente (el juego con ventana), nunca en un servidor dedicado
@Mod(value = ComfysTales.MODID, dist = Dist.CLIENT)
public class ComfysTalesClient {
    public ComfysTalesClient(IEventBus modEventBus, ModContainer container) {
        // Abrir la pantalla cuando el servidor lo pide (en cuanto no haya otra pantalla delante) y olvidar las razas al salir
        NeoForge.EVENT_BUS.register(ClientRaces.class);
        // Las capas de animación hay que crearlas antes de que aparezca ningún jugador: la carrera a saltitos del elfo y
        // la de lanzar habilidades
        DeerStepAnimator.registerLayer();
        NeoForge.EVENT_BUS.register(DeerStepAnimator.class);
        AbilityAnimator.registerLayer();
        NeoForge.EVENT_BUS.register(AbilityAnimator.class);
        // Y los brincos de verdad de tu propio personaje
        NeoForge.EVENT_BUS.register(DeerHopController.class);
        // Las orejas y el manto de los elfos, sobre el modelo del jugador
        modEventBus.addListener(EntityRenderersEvent.AddLayers.class, ElfLayer::register);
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
        NeoForge.EVENT_BUS.register(TitleScreenHook.class);
        // La pausa con la estética del modpack (redibuja encima los botones normales, sin cambiar la pantalla ni sus widgets)
        NeoForge.EVENT_BUS.register(com.comfyghoster.comfystales.client.PauseStyle.class);
        // /comfystales panorama <menu|race>: tus propios fondos, sacados desde tu mundo
        NeoForge.EVENT_BUS.register(PanoramaCapture.class);
        // Solo al probar el mod desde la carpeta del proyecto: abre la pantalla en el menú principal y hace capturas
        DevPreview.init();
    }
}
