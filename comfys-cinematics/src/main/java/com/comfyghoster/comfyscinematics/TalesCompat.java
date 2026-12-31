package com.comfyghoster.comfyscinematics;

import java.lang.reflect.Method;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;

// Compatibilidad con Comfy's Tales (por reflexión: si no está, no cambia nada). Al empezar un mundo, primero se crea el personaje (la
// pantalla de creación de Tales) y DESPUÉS van las cinemáticas: la caída del cielo espera a que tenga personaje (servidor) y la
// cinemática de entrada espera a que se cierre la pantalla de creación (cliente)
final class TalesCompat {
    private static boolean serverResolved;
    private static Method needsCharacter;
    private static boolean clientResolved;
    private static Method creatingCharacter;

    private TalesCompat() {
    }

    // Servidor: ¿aún tiene que crear su personaje?
    static boolean needsCharacter(ServerPlayer player) {
        if (!serverResolved) {
            serverResolved = true;
            if (ModList.get().isLoaded("comfystales")) {
                try {
                    needsCharacter = Class.forName("com.comfyghoster.comfystales.TalesApi").getMethod("needsCharacter", ServerPlayer.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    needsCharacter = null;
                }
            }
        }
        if (needsCharacter == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(needsCharacter.invoke(null, player));
        } catch (ReflectiveOperationException | RuntimeException e) {
            needsCharacter = null;
            return false;
        }
    }

    // Cliente: ¿es la pantalla de creación de personaje de Tales? (por su nombre: así no hace falta cargar Tales)
    static boolean isCreatorScreen(Object screen) {
        return screen.getClass().getName().equals("com.comfyghoster.comfystales.client.CharacterScreen");
    }

    // Cliente: ¿está la creación de personaje pendiente o abierta en tu pantalla?
    static boolean creatingCharacter() {
        if (!clientResolved) {
            clientResolved = true;
            if (ModList.get().isLoaded("comfystales")) {
                try {
                    creatingCharacter = Class.forName("com.comfyghoster.comfystales.client.ClientRaces").getMethod("creatingCharacter");
                } catch (ReflectiveOperationException | LinkageError e) {
                    creatingCharacter = null;
                }
            }
        }
        if (creatingCharacter == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(creatingCharacter.invoke(null));
        } catch (ReflectiveOperationException | RuntimeException e) {
            creatingCharacter = null;
            return false;
        }
    }

    private static boolean entryResolved;
    private static Method entryActive;

    // Cliente: ¿es la pantalla de entrada al mundo de Tales (la del portal)? Esa no se retiene: va antes que nuestra cinemática
    static boolean isEntryScreen(Object screen) {
        return screen.getClass().getName().equals("com.comfyghoster.comfystales.client.loading.WorldEntryScreen");
    }

    // Cliente: ¿está Tales haciendo su entrada al mundo (pantalla de carga con portal, cruce y destello)? Mientras, se espera.
    // Deja de estarlo en cuanto el destello tapa toda la pantalla (aún abierta): ahí la releva nuestra cinemática (takeOverFlash)
    static boolean entryActive() {
        if (!entryResolved) {
            entryResolved = true;
            if (ModList.get().isLoaded("comfystales")) {
                try {
                    entryActive = Class.forName("com.comfyghoster.comfystales.client.TalesLoadingScreens").getMethod("entryActive");
                } catch (ReflectiveOperationException | LinkageError e) {
                    entryActive = null;
                }
            }
        }
        if (entryActive == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(entryActive.invoke(null));
        } catch (ReflectiveOperationException | RuntimeException e) {
            entryActive = null;
            return false;
        }
    }
}
