package com.comfyghoster.comfystales.client;

import java.lang.reflect.Method;

import com.comfyghoster.comfystales.ComfysTales;

import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.fml.ModList;

// Comfy's Movements (dash, esquive, pared, escalada...): mientras uno de sus movimientos anima al jugador, no hay
// saltitos. Por reflexión: si Movements no está instalado, no pasa nada
final class MovementsCompat {
    private static boolean checked;
    private static Method isAnimating;

    private MovementsCompat() {
    }

    static boolean isBusy(AbstractClientPlayer player) {
        if (!checked) {
            checked = true;
            if (ModList.get().isLoaded("comfysmovements")) {
                try {
                    isAnimating = Class.forName("com.comfyghoster.comfysmovements.client.MoveAnimator")
                            .getMethod("isAnimating", AbstractClientPlayer.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    ComfysTales.LOGGER.warn("Comfy's Movements is installed but could not be reached", e);
                }
            }
        }
        if (isAnimating == null) {
            return false;
        }
        try {
            return (boolean) isAnimating.invoke(null, player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            isAnimating = null;
            return false;
        }
    }
}
