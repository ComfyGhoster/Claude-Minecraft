package com.comfyghoster.comfysmovements;

import com.comfyghoster.comfysmovements.client.ClimbHud;
import com.comfyghoster.comfysmovements.client.CooldownHud;
import com.comfyghoster.comfysmovements.client.EmfCompat;
import com.comfyghoster.comfysmovements.client.MoveAnimations;
import com.comfyghoster.comfysmovements.client.MoveAnimator;
import com.comfyghoster.comfysmovements.client.MovementController;
import com.comfyghoster.comfysmovements.client.SlowMotionFx;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

// Esta clase solo se carga en el cliente (el juego con ventana), nunca en un servidor dedicado
@Mod(value = ComfysMovements.MODID, dist = Dist.CLIENT)
public class ComfysMovementsClient {
    public ComfysMovementsClient(IEventBus modEventBus, ModContainer container) {
        // Añade el botón "Config" en el menú de Mods para cambiar las opciones desde el juego
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modEventBus.addListener(ComfysMovementsClient::registerKeys);
        modEventBus.addListener(ComfysMovementsClient::registerGuiLayers);
        // La capa de animación hay que crearla antes de que aparezca ningún jugador: aquí, al cargar el mod
        MoveAnimator.registerLayer();
        // Construye ya las animaciones (si alguna estuviera mal, el fallo sale al arrancar y no al pulsar Q en mitad del juego)
        MoveAnimations.get(Move.DASH_FORWARD);
        // Con los mods ya cargados: que EMF (Fresh Animations) no tape las animaciones de los movimientos
        modEventBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(EmfCompat::register));
    }

    private static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(MovementController.DASH_KEY);
        event.register(MovementController.DODGE_KEY);
        event.register(MovementController.SLIDE_KEY);
        event.register(MovementController.DOUBLE_JUMP_KEY);
        event.register(MovementController.WALL_RUN_KEY);
        event.register(MovementController.CLIMB_KEY);
        event.register(MovementController.CLIMB_DROP_KEY);
        event.register(MovementController.CRAWL_KEY);
        event.register(MovementController.WALL_SLIDE_KEY);
    }

    private static void registerGuiLayers(RegisterGuiLayersEvent event) {
        // El tinte azul y la viñeta de la zona lenta, por debajo de la interfaz (vida, barra de objetos...)
        event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "slow_motion"),
                SlowMotionFx::render);
        // Los círculos de cooldown, justo encima de la mira
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "cooldowns"),
                CooldownHud::render);
        // El agarre y el minijuego de la escalada, debajo de la mira
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "climb"),
                ClimbHud::render);
    }
}
