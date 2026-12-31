package com.comfyghoster.comfystales.client.loading;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.comfyghoster.comfystales.ComfysTales;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// QUÉ SE VE AL SALIR DEL DESTELLO DEL PORTAL (WorldEntryScreen):
// - con Comfy's Cinematics, su animación de entrada: ella releva el destello y nunca se ve la vista del jugador
// - sin ella, la vista que tenías al dejar el mundo, primera o tercera persona. Con Comfy's Camera la recuerda y la pone ella (el hombro, la
//   cenital...); sin Camera se hace aquí, porque Minecraft empieza siempre en primera persona al abrir el juego
public final class EntryView {
    private static CameraType saved;
    // Se acaba de entrar y aún no se ha puesto la vista: mientras, no se guarda nada
    private static boolean pending;
    private static boolean resolved;
    private static Method cinematicsBlocking;

    private EntryView() {
    }

    // Estos mods ya se ocupan de la vista
    private static boolean handledElsewhere() {
        return ModList.get().isLoaded("comfyscamera") || ModList.get().isLoaded("comfyscinematics");
    }

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("comfystales-view.txt");
    }

    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        pending = !handledElsewhere();
    }

    // La pone (la llama WorldEntryScreen con la pantalla tapada del todo)
    static void restore() {
        if (!pending) {
            return;
        }
        pending = false;
        Minecraft.getInstance().options.setCameraType(saved());
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || mc.getOverlay() != null || handledElsewhere()) {
            return;
        }
        // (con las pantallas de carga de Tales apagadas no hay destello: se pone en cuanto se ve el mundo)
        if (pending) {
            if (!com.comfyghoster.comfystales.client.TalesLoadingScreens.entryActive()) {
                restore();
            }
            return;
        }
        CameraType now = mc.options.getCameraType();
        if (mc.getCameraEntity() == mc.player && now != saved()) {
            saved = now;
            try {
                Files.writeString(file(), now.name(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                ComfysTales.LOGGER.warn("Could not save the camera view", e);
            }
        }
    }

    private static CameraType saved() {
        if (saved == null) {
            saved = CameraType.FIRST_PERSON;
            try {
                if (Files.exists(file())) {
                    saved = CameraType.valueOf(Files.readString(file(), StandardCharsets.UTF_8).trim());
                }
            } catch (IOException | IllegalArgumentException e) {
                ComfysTales.LOGGER.warn("Could not read the saved camera view", e);
            }
        }
        return saved;
    }

    // ¿Está Comfy's Cinematics a punto de empezar su animación de entrada? (por reflexión)
    static boolean cinematicWaiting() {
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded("comfyscinematics")) {
                try {
                    cinematicsBlocking = Class.forName("com.comfyghoster.comfyscinematics.CinematicDirector").getMethod("blocking");
                } catch (ReflectiveOperationException | LinkageError e) {
                    cinematicsBlocking = null;
                }
            }
        }
        try {
            return cinematicsBlocking != null && Boolean.TRUE.equals(cinematicsBlocking.invoke(null));
        } catch (ReflectiveOperationException | RuntimeException e) {
            cinematicsBlocking = null;
            return false;
        }
    }
}
