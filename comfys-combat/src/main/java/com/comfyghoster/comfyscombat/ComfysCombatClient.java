package com.comfyghoster.comfyscombat;

import com.comfyghoster.comfyscombat.client.ChargeHud;
import com.comfyghoster.comfyscombat.client.DownedClient;
import com.comfyghoster.comfyscombat.client.DownedRoll;
import com.comfyghoster.comfyscombat.client.RevivePose;
import com.comfyghoster.comfyscore.api.client.EmfPoses;
import com.comfyghoster.comfyscore.api.client.FirstPersonActions;
import com.comfyghoster.comfyscombat.client.FistAnimations;
import com.comfyghoster.comfyscombat.client.FistAnimator;
import com.comfyghoster.comfyscombat.client.LegAnimations;
import com.comfyghoster.comfyscombat.client.LockOn;
import com.comfyghoster.comfyscombat.client.MiningSwing;
import com.comfyghoster.comfyscombat.client.ShieldPose;
import com.comfyghoster.comfyscombat.client.SpinAnimations;
import com.comfyghoster.comfyscombat.client.StanceAnimations;
import com.comfyghoster.comfyscombat.client.SpinAnimator;
import com.comfyghoster.comfyscombat.client.WeaponAnimations;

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
@Mod(value = ComfysCombat.MODID, dist = Dist.CLIENT)
public class ComfysCombatClient {
    // Las capas de animación del jugador. Tienen que existir antes de que aparezca ningún jugador, pero NO se crean en el constructor:
    // los mods se construyen a la vez (en varios hilos) y la lista de capas de Player Animator no aguanta que dos mods añadan capas al
    // mismo tiempo (ArrayIndexOutOfBoundsException en registerFactory). En enqueueWork van de una en una (igual que Movements y Animations)
    private static void registerLayers() {
        SpinAnimator.registerLayer();
        // La embestida cargada (corriendo rápido)
        com.comfyghoster.comfyscombat.client.RushAnimator.registerLayer();
        FistAnimator.registerLayer();
        // La postura de tirador con ballesta
        com.comfyghoster.comfyscombat.client.CrossbowStance.registerLayer();
        ShieldPose.registerLayer();
        RevivePose.registerLayer();
        DownedRoll.registerLayer();
        // El derribo por un golpe fuerte (en el aire, tirado, levantándose)
        com.comfyghoster.comfyscombat.client.TumbleClient.registerLayer();
        MiningSwing.registerLayer();
        // Colocar bloques
        com.comfyghoster.comfyscombat.client.PlaceSwing.registerLayer();
        // Picar y usar herramientas (pico, hacha, pala, azada, espada...)
        com.comfyghoster.comfyscombat.client.ToolSwing.registerLayer();
        // (las dos manos en el mango al usar las herramientas de dos manos: encima de todas, también de la de primera persona)
        com.comfyghoster.comfyscombat.client.TwoHandGrip.registerLayer();
        com.comfyghoster.comfyscombat.client.HungerHand.registerLayer();
        // La postura con espada (a dos manos quieto, a una mano andando)
        com.comfyghoster.comfyscombat.client.SwordStance.registerLayer();
        // El mazo alzado para lanzarlo y el lanzamiento
        com.comfyghoster.comfyscombat.client.MaceThrowClient.registerLayer();
        com.comfyghoster.comfyscombat.client.TridentAim.registerLayer();
    }

    public ComfysCombatClient(IEventBus modEventBus, ModContainer container) {
        // Añade el botón "Config" en el menú de Mods para cambiar las opciones desde el juego
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        // Las capas de animación: después de construir todos los mods, en el hilo principal (ver registerLayers)
        modEventBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(ComfysCombatClient::registerLayers));
        // Comfy's Core: qué capas cuentan como "acción" para sus brazos en primera persona, y qué animaciones no debe tapar EMF
        registerWithCore();
        // El derribo (Tumble) pregunta aquí la fase de los jugadores que se ven
        Tumble.setClientPhases(com.comfyghoster.comfyscombat.client.TumbleClient::phaseOf);
        // (los mobs tirados por la barrida, para elegir los remates al suelo)
        Knockdown.setClientDown(com.comfyghoster.comfyscombat.client.KnockdownClient::isDown);
        // Construye ya las animaciones (si alguna estuviera mal, el fallo sale al arrancar y no al girar en mitad del juego)
        SpinAnimations.get(SpinAction.SPIN);
        FistAnimations.guard();
        FistAnimator.warmUp();
        StanceAnimations.of(StanceAnimations.Hands.FISTS, StanceAnimations.Mode.IDLE);
        LegAnimations.of(Strike.FRONT_KICK);
        // El mazo lanzado: cómo se dibuja, y el contorno del propio
        modEventBus.addListener(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers.class,
                event -> event.registerEntityRenderer(ModEntities.THROWN_MACE.get(), com.comfyghoster.comfyscombat.client.ThrownMaceRenderer::new));
        com.comfyghoster.comfyscombat.client.MaceFx.init();
        // AfterSwing (si está): sus estelas siguen nuestros golpes
        com.comfyghoster.comfyscombat.client.AfterSwingCompat.init();
        // Las pruebas de desarrollo (src/dev/java, ver DevTests): solo existen al probar desde el proyecto, no en el jar publicado
        if (!net.neoforged.fml.loading.FMLEnvironment.production) {
            try {
                Class.forName("com.comfyghoster.comfyscombat.client.DevTests").getMethod("init").invoke(null);
            } catch (ReflectiveOperationException | LinkageError e) {
                // (sin las pruebas: no pasa nada)
            }
        }
        // Con los mods ya cargados: los mobs animados como el jugador (Mob Player Animator)
        modEventBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(() -> {
            com.comfyghoster.comfyscombat.client.MobAnimator.register();
        }));
        // Si cambias tu estilo de combate en la config estando en un mundo, se le cuenta al servidor
        modEventBus.addListener(net.neoforged.fml.event.config.ModConfigEvent.Reloading.class, Styles.ClientSide::onConfigReload);
        // La tecla de fijar objetivo (Tab por defecto, la única de este mod)
        modEventBus.addListener(net.neoforged.neoforge.client.event.RegisterShadersEvent.class, com.comfyghoster.comfyscombat.client.OutlineOcclusion::registerShader);
        modEventBus.addListener(RegisterKeyMappingsEvent.class, event -> event.register(LockOn.KEY));
        // La barra de carga, justo debajo de la mira
        modEventBus.addListener(RegisterGuiLayersEvent.class, event -> {
            event.registerAbove(VanillaGuiLayers.CROSSHAIR,
                    ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "charge"), ChargeHud::render);
            // La barrita de la embestida cargada (y su cooldown mientras corres rápido)
            event.registerAbove(VanillaGuiLayers.CROSSHAIR,
                    ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "rush"), com.comfyghoster.comfyscombat.client.RushHud::render);
            // La secuencia de golpes seguidos con un enemigo: la barra de tira y afloja
            event.registerAbove(VanillaGuiLayers.CROSSHAIR,
                    ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "tangle"), com.comfyghoster.comfyscombat.client.TangleClient::render);
            // Derribado: tu estado, la barra de reanimar y el aviso al mirar a un derribado
            event.registerAbove(VanillaGuiLayers.CROSSHAIR,
                    ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "downed"), DownedClient::render);
            // La esgrima: el indicador de la guardia del rival; las hojas trabadas y el forcejeo 1 contra 1 (franjas y barra)
            event.registerAbove(VanillaGuiLayers.CROSSHAIR,
                    ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "fencing"), com.comfyghoster.comfyscombat.client.FencingClient::render);
            event.registerAbove(VanillaGuiLayers.CROSSHAIR,
                    ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "blade_lock"), com.comfyghoster.comfyscombat.client.BladeLockClient::render);
            // Tus cargas de parry: el emblema de madera con gemas bajo la mira
            event.registerAbove(VanillaGuiLayers.CROSSHAIR,
                    ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "parry_charges"), com.comfyghoster.comfyscombat.client.ParryChargesHud::render);
            // La marea del tridente: cinco gotas bajo la mira
            event.registerAbove(VanillaGuiLayers.CROSSHAIR,
                    ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "tide"), com.comfyghoster.comfyscombat.client.TideFx::render);
            // El impact frame de tu ataque giratorio (fogonazo y líneas de impacto en cada enemigo que golpea)
            event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS,
                    ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "spin_impact"), com.comfyghoster.comfyscombat.client.SpinImpactFrame::render);
            // El impact frame de cada golpe que das
            event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS,
                    ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "hit_impact"), com.comfyghoster.comfyscombat.client.HitImpactFrame::render);
        });
    }

    // Lo que Comfy's Core hace por todos los mods Comfy's (antes cada mod tenía su copia):
    // - los brazos en primera persona: mientras alguna de estas capas está activa, en primera persona se ven tus brazos animados
    // - EMF / Fresh Animations: mientras haya una animación de este mod (el giro, los golpes, la guardia...), EMF no la tapa
    private static void registerWithCore() {
        for (String layer : new String[] { "fists", "spin", "rush", "shield", "downed_roll", "revive", "mining_swing", "tool_swing", "mace_throw", "trident_aim" }) {
            FirstPersonActions.addLayer(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, layer));
        }
        // La postura con espada se ve casi siempre que se lleva una espada: solo para Comfy's First Person (la primera persona básica de
        // Core quitaría las manos de Minecraft todo el rato)
        FirstPersonActions.addFramedOnlyLayer(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "sword_stance"),
                com.comfyghoster.comfyscore.api.client.FirstPersonActions.Kind.ATTACK);
        // (colocar un bloque es muy corto: sin Comfy's First Person se deja la mano de Minecraft)
        FirstPersonActions.addFramedOnlyLayer(com.comfyghoster.comfyscombat.client.PlaceSwing.LAYER_ID,
                com.comfyghoster.comfyscore.api.client.FirstPersonActions.Kind.ATTACK);
        EmfPoses.register(ComfysCombat.MODID, player -> SpinAnimator.isAnimating(player) || FistAnimator.isAnimating(player)
                || com.comfyghoster.comfyscombat.client.RushAnimator.isAnimating(player)
                || ShieldPose.isAnimating(player) || RevivePose.isAnimating(player) || DownedRoll.isAnimating(player)
                || com.comfyghoster.comfyscombat.client.PlaceSwing.isAnimating(player)
                || MiningSwing.isAnimating(player) || com.comfyghoster.comfyscombat.client.ToolSwing.isAnimating(player)
                || com.comfyghoster.comfyscombat.client.SwordStance.isHolding(player));
    }
}
