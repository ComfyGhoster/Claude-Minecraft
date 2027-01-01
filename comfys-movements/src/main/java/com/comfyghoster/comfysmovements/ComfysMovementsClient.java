package com.comfyghoster.comfysmovements;

import com.comfyghoster.comfysmovements.client.CooldownHud;
import com.comfyghoster.comfysmovements.client.CrawlAnimator;
import com.comfyghoster.comfyscore.api.client.EmfPoses;
import com.comfyghoster.comfyscore.api.client.FirstPersonActions;
import com.comfyghoster.comfysmovements.client.MoveAnimations;
import com.comfyghoster.comfysmovements.client.MoveAnimator;
import com.comfyghoster.comfysmovements.client.MovementController;
import com.comfyghoster.comfysmovements.client.SlideWindFx;
import com.comfyghoster.comfysmovements.client.SwimAnimator;
import com.comfyghoster.comfysmovements.client.SwimCooldownBar;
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
        // La capa que guarda la pose de los fantasmas del dash (jugadores y Asha)
        modEventBus.addListener(com.comfyghoster.comfysmovements.client.DashWindFx::onAddLayers);
        // (Los pasos, las manos que tocan, el equilibrio, la cojera, el sigilo, comer y trepar escaleras son ahora de Comfy's Animations)
        // Comfy's Core: qué capas cuentan como "acción" para sus brazos en primera persona, y qué animaciones no debe tapar EMF
        registerWithCore();
        // Construye ya las animaciones (si alguna estuviera mal, el fallo sale al arrancar y no al pulsar Q en mitad del juego)
        MoveAnimations.get(Move.DASH_FORWARD);
        // Solo al probar desde el proyecto: las pruebas automáticas (src/dev/java, no van en el jar publicado)
        if (!net.neoforged.fml.loading.FMLEnvironment.production) {
            startDevTests();
        }
        // Las capas de animación (movimientos, gateo y nado) tienen que existir antes de que aparezca ningún jugador, pero NO se crean en el
        // constructor: los mods se construyen a la vez (en varios hilos) y la lista de capas de Player Animator no aguanta que dos mods
        // añadan capas al mismo tiempo (a veces un mod no arrancaba: ArrayIndexOutOfBoundsException en registerFactory). Aquí van de una en una
        modEventBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(() -> {
            MoveAnimator.registerLayer();
            com.comfyghoster.comfysmovements.client.BallAnimator.registerLayer();
            com.comfyghoster.comfysmovements.client.FlyMoveLayer.registerLayer();
            CrawlAnimator.registerLayer();
            com.comfyghoster.comfysmovements.client.FloorGuard.registerLayer();
            SwimAnimator.registerLayer();
            // Que Punchy no tape el nado
            com.comfyghoster.comfysmovements.client.PunchyCompat.register();
            // Los mobs que se mueven como el jugador (Asha), con Mob Player Animator
            com.comfyghoster.comfysmovements.client.MobMoveAnimator.register();
        }));
    }

    // Lo que Comfy's Core hace por todos los mods Comfy's (antes cada mod tenía su copia):
    // - los brazos en primera persona: estas capas cuentan como "acción" (las suaves, con Punchy, se le dejan a Punchy), cada una con su
    //   tipo (Comfy's First Person encuadra distinto los movimientos y el gateo)
    // - EMF / Fresh Animations: mientras haya una animación de movimiento, gateo o nado, EMF no la tapa
    private static void registerWithCore() {
        FirstPersonActions.addLayer(layer("moves"), FirstPersonActions.Kind.MOVE);
        FirstPersonActions.addLayer(layer("ball"), FirstPersonActions.Kind.MOVE);
        FirstPersonActions.addLayer(layer("fly_moves"), FirstPersonActions.Kind.MOVE);
        FirstPersonActions.addSoftLayer(layer("swim"), FirstPersonActions.Kind.MOVE);
        FirstPersonActions.addSoftLayer(layer("crawl"), FirstPersonActions.Kind.CRAWL);
        EmfPoses.register(ComfysMovements.MODID,
                player -> MoveAnimator.isAnimating(player) || CrawlAnimator.isAnimating(player) || SwimAnimator.isAnimating(player));
    }

    // Las pruebas viven en src/dev/java: en runClient están; en el jar publicado no (y entonces esto no hace nada)
    private static void startDevTests() {
        try {
            Class.forName("com.comfyghoster.comfysmovements.client.DevTests").getMethod("init").invoke(null);
        } catch (ClassNotFoundException e) {
            // (sin las pruebas: nada que hacer)
        } catch (ReflectiveOperationException | LinkageError e) {
            ComfysMovements.LOGGER.warn("Could not start the dev tests", e);
        }
    }

    private static ResourceLocation layer(String path) {
        return ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, path);
    }

    private static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(MovementController.DASH_KEY);
        event.register(MovementController.DODGE_KEY);
        event.register(MovementController.SLIDE_KEY);
        event.register(MovementController.DOUBLE_JUMP_KEY);
        event.register(MovementController.WALL_RUN_KEY);
        event.register(MovementController.CLIMB_DROP_KEY);
        event.register(MovementController.CRAWL_KEY);
        event.register(com.comfyghoster.comfysmovements.client.SlowWalk.SLOW_WALK_KEY);
        event.register(MovementController.WALL_SLIDE_KEY);
    }

    private static void registerGuiLayers(RegisterGuiLayersEvent event) {
        // El tinte azul y la viñeta de la zona lenta, por debajo de la interfaz (vida, barra de objetos...)
        event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "slow_motion"),
                SlowMotionFx::render);
        // El viento del deslizamiento (viñeta clara y líneas de velocidad), también por debajo de la interfaz
        event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "slide_wind"),
                SlideWindFx::render);
        // Los círculos de cooldown, justo encima de la mira
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "cooldowns"),
                CooldownHud::render);
        // La barra de cooldown del dash del agua, encima de la barra de aire (que dibuja Comfy's HUD, 7 píxeles más abajo)
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "swim_cooldown"),
                SwimCooldownBar::render);
    }
}
