package com.comfyghoster.comfysthoughts;

import java.util.Arrays;

import org.lwjgl.glfw.GLFW;

import com.mojang.brigadier.arguments.StringArgumentType;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

// Eventos que solo existen en el cliente (el juego con ventana)
@EventBusSubscriber(modid = ComfysThoughts.MODID, value = Dist.CLIENT)
public class ClientEvents {
    // Cada tick: primero el gestor (fin del audio, pensamientos aplazados), luego los detectores y por último los efectos
    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        ThoughtManager.tick(mc);
        ThoughtTriggers.tick(mc);
        ThoughtFx.tick(mc);
    }

    // El clic de ataque se detecta directamente en el ratón/teclado (igual que en Comfy's Voice), porque mods como
    // Better Combat cancelan el ataque normal de Minecraft antes de que lo veamos por los eventos habituales
    @SubscribeEvent
    static void onMouseButton(InputEvent.MouseButton.Post event) {
        if (event.getAction() == GLFW.GLFW_PRESS && Minecraft.getInstance().options.keyAttack.matchesMouse(event.getButton())) {
            ThoughtTriggers.onAttack();
        }
    }

    @SubscribeEvent
    static void onKey(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_PRESS
                && Minecraft.getInstance().options.keyAttack.matches(event.getKey(), event.getScanCode())) {
            ThoughtTriggers.onAttack();
        }
    }

    @SubscribeEvent
    static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        ThoughtManager.reset();
        ThoughtTriggers.onLogin();
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ThoughtManager.reset();
        ThoughtTriggers.reset();
    }

    // Minecraft crea un jugador nuevo al reaparecer tras morir (y también al cambiar de dimensión)
    @SubscribeEvent
    static void onPlayerReplaced(ClientPlayerNetworkEvent.Clone event) {
        LocalPlayer old = event.getOldPlayer();
        boolean deathScreen = old.shouldShowDeathScreen();
        // Si el mundo reaparece al momento (doImmediateRespawn), el jugador nuevo puede llegar antes de saberse que el viejo tenía 0 de vida.
        // En la misma dimensión solo puede ser por morir: los portales siempre la cambian
        boolean dead = old.isDeadOrDying()
                || !deathScreen && old.level().dimension() == event.getNewPlayer().level().dimension();
        ThoughtTriggers.onPlayerReplaced(dead, deathScreen);
    }

    // El zoom: reduce un poco el campo de visión de la cámara (no el de la mano, para que no se deforme)
    @SubscribeEvent
    static void onComputeFov(ViewportEvent.ComputeFov event) {
        if (event.usedConfiguredFov()) {
            event.setFOV(event.getFOV() * ThoughtFx.fovMultiplier());
        }
    }

    // Comando solo de cliente para probar: /thought night, /thought diamond, /thought tool_broken...
    @SubscribeEvent
    static void registerCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("thought")
                .then(Commands.argument("id", StringArgumentType.word())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                Arrays.stream(Thought.values()).map(Thought::id), builder))
                        .executes(context -> {
                            String id = StringArgumentType.getString(context, "id");
                            for (Thought thought : Thought.values()) {
                                if (thought.id().equals(id)) {
                                    boolean played = ThoughtManager.force(thought);
                                    context.getSource().sendSuccess(() -> Component.translatable(
                                            played ? "comfysthoughts.command.playing" : "comfysthoughts.command.silent", id), false);
                                    return played ? 1 : 0;
                                }
                            }
                            context.getSource().sendFailure(Component.translatable("comfysthoughts.command.unknown", id));
                            return 0;
                        })));
    }

    // Registra las dos capas que dibujamos sobre el juego: la viñeta (debajo de la barra de objetos)
    // y el texto del pensamiento (encima de todo)
    @SubscribeEvent
    static void registerLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS,
                ResourceLocation.fromNamespaceAndPath(ComfysThoughts.MODID, "vignette"), ThoughtOverlay::renderVignette);
        event.registerAboveAll(
                ResourceLocation.fromNamespaceAndPath(ComfysThoughts.MODID, "thought_text"), ThoughtOverlay::renderText);
    }
}
