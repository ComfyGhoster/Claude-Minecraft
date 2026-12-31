package com.comfyghoster.comfysanimations;

import org.slf4j.Logger;

import com.comfyghoster.comfysanimations.client.ActionAnimator;
import com.comfyghoster.comfysanimations.client.BodyConfigMigration;
import com.comfyghoster.comfysanimations.client.BodyContact;
import com.comfyghoster.comfysanimations.client.Breathing;
import com.comfyghoster.comfysanimations.client.HeroicStance;
import com.comfyghoster.comfysanimations.client.BodyTicker;
import com.comfyghoster.comfysanimations.client.EdgeBalance;
import com.comfyghoster.comfysanimations.client.EquipDraw;
import com.comfyghoster.comfysanimations.client.FoliageSweep;
import com.comfyghoster.comfysanimations.client.HandReach;
import com.comfyghoster.comfysanimations.client.HeadLook;
import com.comfyghoster.comfysanimations.client.HungerLimp;
import com.comfyghoster.comfysanimations.client.IdleAnimations;
import com.comfyghoster.comfysanimations.client.Reactions;
import com.comfyghoster.comfysanimations.client.RideLayer;
import com.comfyghoster.comfysanimations.client.SpringLayer;
import com.comfyghoster.comfysanimations.client.StealthCrouch;
import com.comfyghoster.comfysanimations.client.StepAnimator;
import com.comfyghoster.comfysanimations.client.TorchLight;
import com.comfyghoster.comfysanimations.client.Waist;
import com.comfyghoster.comfyscore.api.client.FirstPersonActions;
import com.mojang.logging.LogUtils;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// Clase principal de Comfy's Animations: todo lo que hace que el personaje parezca VIVO. Solo de cliente.
//  - La cabeza mira lo que tiene cerca, gestos al estar quieto, reacciones (explosiones, truenos, caídas), mobs más vivos
//  - El cuerpo: pasos procedurales, manos que tocan paredes, botones y cofres, equilibrio en bordes, cojera por hambre, agachado en sigilo,
//    comer y beber, trepar escaleras, el cuerpo que no atraviesa las paredes (esto venía de Comfy's Movements)
//  - Apartar la vegetación, la postura de jinete y el muelle que conecta todas las animaciones
// Las habilidades (dash, esquivar, paredes...) son de Comfy's Movements: este mod funciona sin él (ver client/MovementsBridge)
@Mod(value = ComfysAnimations.MODID, dist = Dist.CLIENT)
public class ComfysAnimations {
    public static final String MODID = "comfysanimations";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ComfysAnimations(IEventBus modEventBus, ModContainer container) {
        // Antes de crear (o cargar) config/comfysanimations-client.toml: si es la primera vez con las opciones del cuerpo, se apuntan los
        // valores que el jugador tenía en el archivo de Movements para copiarlos en cuanto se cargue el de aquí
        BodyConfigMigration.prepare();
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        modEventBus.addListener(ModConfigEvent.Loading.class, BodyConfigMigration::onLoading);
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        // Las capas de animación: después de construir todos los mods, en el hilo principal (ver registerLayers)
        modEventBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(ComfysAnimations::registerLayers));
        BodyTicker.register();
        // Comfy's Core: estas capas cuentan como "acción" suave para los brazos en primera persona (y Comfy's First Person sabe de qué tipo es cada una)
        registerWithCore();
        // Con los mods ya cargados: que Punchy no tape los pasos procedurales
        modEventBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(
                com.comfyghoster.comfysanimations.client.PunchyCompat::register));
        // Solo al probar desde el proyecto: las pruebas automáticas (src/dev/java, no van en el jar publicado)
        if (!FMLEnvironment.production) {
            startDevTests();
        }
    }

    // Las capas de animación del jugador. Tienen que existir antes de que aparezca ningún jugador, pero NO se crean en el constructor:
    // los mods se construyen a la vez (en varios hilos) y la lista de capas de Player Animator no aguanta que dos mods añadan capas al
    // mismo tiempo (a veces un mod no arrancaba: ArrayIndexOutOfBoundsException en registerFactory). En enqueueWork van de una en una
    private static void registerLayers() {
        HeadLook.registerLayer();
        // El muelle de todas las animaciones (conectadas y con rebote) y la inercia del cuerpo
        SpringLayer.registerLayer();
        // La postura de jinete (jugadores y criaturas montadas)
        RideLayer.registerLayer();
        IdleAnimations.registerLayer();
        HeroicStance.registerLayer();
        Breathing.registerLayer();
        Waist.registerLayer();
        Reactions.registerLayer();
        // Apartar la vegetación de la cara con las manos
        FoliageSweep.registerLayer();
        // El cuerpo vivo (antes en Movements). Mismo orden de registro que allí: con prioridades distintas da igual, pero así no cambia nada
        StepAnimator.registerLayer();
        HandReach.registerLayer();
        // Que lo que se ve del cuerpo (brazos, manos, cabeza) no atraviese las paredes: la capa más alta de tercera persona
        BodyContact.registerLayer();
        EdgeBalance.registerLayer();
        HungerLimp.registerLayer();
        StealthCrouch.registerLayer();
        // Que los pies no se hundan en el suelo al andar, correr o agacharse (4440)
        com.comfyghoster.comfysanimations.client.FeetGuard.registerLayer();
        ActionAnimator.registerLayer();
        // Alumbrar con la antorcha de cualquier mano (657: solo ese brazo; ver TorchLight). No se apunta en Core para primera persona: allí
        // la segunda mano ya sale delante con la antorcha, y una "acción" encendida casi siempre cambiaría el encuadre de los dos brazos
        TorchLight.registerLayer();
        // Sacar el objeto del bolsillo al cambiarlo (656: solo el brazo de la mano principal y la cabeza; ver EquipDraw)
        EquipDraw.registerLayer();
        // En el aire: volar como Superman en creativo, flotar quieto y equilibrarse en caídas largas (690; ver FlightPose)
        com.comfyghoster.comfysanimations.client.FlightPose.registerLayer();
        // Sostener el Atlas con las dos manos en tercera persona (700: encima de pasos y posturas; ver BookHold)
        com.comfyghoster.comfysanimations.client.BookHold.registerLayer();
        // Tensar el arco con las dos manos (4420 en tercera persona y 5060 en primera; ver BowDraw)
        com.comfyghoster.comfysanimations.client.BowDraw.registerLayer();
        // Nadar como una tortuga (946: justo encima del nado de Movements; ver TurtleSwim)
        com.comfyghoster.comfysanimations.client.TurtleSwim.registerLayer();
    }

    private static void registerWithCore() {
        FirstPersonActions.addSoftLayer(layer("actions"), FirstPersonActions.Kind.REACH);
        FirstPersonActions.addSoftLayer(layer("hand_reach"), FirstPersonActions.Kind.REACH);
        FirstPersonActions.addSoftLayer(layer("edge_balance"), FirstPersonActions.Kind.BALANCE);
        FirstPersonActions.addSoftLayer(layer("hunger_limp"), FirstPersonActions.Kind.LIMP);
    }

    private static ResourceLocation layer(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }

    // Las pruebas viven en src/dev/java: en runClient están; en el jar publicado no (y entonces esto no hace nada)
    private static void startDevTests() {
        try {
            Class.forName("com.comfyghoster.comfysanimations.client.DevTests").getMethod("init").invoke(null);
        } catch (ClassNotFoundException e) {
            // (sin las pruebas: nada que hacer)
        } catch (ReflectiveOperationException | LinkageError e) {
            LOGGER.warn("Could not start the dev tests", e);
        }
    }
}
