package com.comfyghoster.comfysfirstperson;

import org.slf4j.Logger;

import com.comfyghoster.comfysfirstperson.client.FirstPersonLayer;
import com.mojang.logging.LogUtils;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// Clase principal de Comfy's First Person: la PRIMERA PERSONA de los mods Comfy's (nuestra versión de lo que hacen mods como Punchy, hecha
// desde cero): las dos manos siempre a la vista, con vida (respiran, se balancean al andar, se retrasan al girar la cámara, rebotan al
// aterrizar...) y todos los ataques y movimientos de Comfy's Combat y Comfy's Movements vistos desde los ojos. Solo de cliente
@Mod(value = ComfysFirstPerson.MODID, dist = Dist.CLIENT)
public class ComfysFirstPerson {
    public static final String MODID = "comfysfirstperson";
    public static final Logger LOGGER = LogUtils.getLogger();
    // La tecla del editor en vivo de las manos (sin asignar de serie: se pone en Controles)
    public static final net.minecraft.client.KeyMapping EDITOR_KEY = new net.minecraft.client.KeyMapping("key.comfysfirstperson.editor",
            com.mojang.blaze3d.platform.InputConstants.UNKNOWN.getValue(), "key.categories.comfysfirstperson");

    public ComfysFirstPerson(IEventBus modEventBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        // Los ajustes (botón de la lista de mods): el editor en vivo de las manos
        container.registerExtensionPoint(IConfigScreenFactory.class,
                (IConfigScreenFactory) (mod, parent) -> new com.comfyghoster.comfysfirstperson.client.HandEditorScreen(parent));
        modEventBus.addListener((net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent event) -> event.register(EDITOR_KEY));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientTickEvent.Post.class, e -> {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            while (EDITOR_KEY.consumeClick()) {
                if (mc.screen == null && mc.player != null) {
                    mc.setScreen(new com.comfyghoster.comfysfirstperson.client.HandEditorScreen(null));
                }
            }
        });
        // El FOV real del mundo, al final de todos los mods (para que los brazos no cambien con él)
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, net.neoforged.neoforge.client.event.ViewportEvent.ComputeFov.class,
                com.comfyghoster.comfysfirstperson.client.FovLock::onFov);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut.class,
                e -> FirstPersonLayer.onLogout());
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderLevelStageEvent.class, FirstPersonLayer::onRenderStage);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.client.event.RenderFrameEvent.Pre.class, FirstPersonLayer::onFrame);
        modEventBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(FirstPersonLayer::register));
        // Mientras nuestra primera persona está encendida, Player Animator aplica en esa pasada TODAS las capas activas (los puñetazos, el
        // dash... no la piden una a una). Lo hace el AnimationStackMixin de Comfy's Core (antes había una copia aquí)
        com.comfyghoster.comfyscore.api.client.FirstPersonActions.allLayersWhile(() -> FirstPersonLayer.active);
        // Solo al probar desde el proyecto: las pruebas automáticas (src/dev/java, no van en el jar publicado)
        if (!net.neoforged.fml.loading.FMLEnvironment.production) {
            try {
                Class.forName("com.comfyghoster.comfysfirstperson.DevFirstPersonTest").getMethod("init").invoke(null);
            } catch (ClassNotFoundException e) {
                // (sin las pruebas: nada que hacer)
            } catch (ReflectiveOperationException | LinkageError e) {
                LOGGER.warn("Could not start the dev tests", e);
            }
        }
    }
}
