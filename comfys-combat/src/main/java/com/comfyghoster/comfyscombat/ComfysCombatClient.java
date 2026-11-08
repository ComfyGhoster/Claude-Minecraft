package com.comfyghoster.comfyscombat;

import com.comfyghoster.comfyscombat.client.ChargeHud;
import com.comfyghoster.comfyscombat.client.EmfCompat;
import com.comfyghoster.comfyscombat.client.FistAnimations;
import com.comfyghoster.comfyscombat.client.FistAnimator;
import com.comfyghoster.comfyscombat.client.LegAnimations;
import com.comfyghoster.comfyscombat.client.LockOn;
import com.comfyghoster.comfyscombat.client.SpinAnimations;
import com.comfyghoster.comfyscombat.client.StanceAnimations;
import com.comfyghoster.comfyscombat.client.StanceAnimator;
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
    public ComfysCombatClient(IEventBus modEventBus, ModContainer container) {
        // Añade el botón "Config" en el menú de Mods para cambiar las opciones desde el juego
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        // La capa de animación hay que crearla antes de que aparezca ningún jugador: aquí, al cargar el mod
        SpinAnimator.registerLayer();
        FistAnimator.registerLayer();
        StanceAnimator.registerLayer();
        // Construye ya las animaciones (si alguna estuviera mal, el fallo sale al arrancar y no al girar en mitad del juego)
        SpinAnimations.get(SpinAction.SPIN);
        FistAnimations.guard();
        FistAnimator.warmUp();
        StanceAnimations.of(StanceAnimations.Hands.FISTS, StanceAnimations.Mode.IDLE);
        LegAnimations.of(Strike.FRONT_KICK);
        // Solo al probar desde el proyecto (runClient + run/comfyscombat-preview.txt): capturas de las animaciones
        com.comfyghoster.comfyscombat.client.DevAnimShot.init();
        // Con los mods ya cargados: que EMF (Fresh Animations) no tape las animaciones del giro
        modEventBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(EmfCompat::register));
        // La tecla de fijar objetivo (Tab por defecto, la única de este mod)
        modEventBus.addListener(RegisterKeyMappingsEvent.class, event -> event.register(LockOn.KEY));
        // La barra de carga, justo debajo de la mira
        modEventBus.addListener(RegisterGuiLayersEvent.class, event -> {
            event.registerAbove(VanillaGuiLayers.CROSSHAIR,
                    ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "charge"), ChargeHud::render);
        });
    }
}
