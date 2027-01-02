package com.comfyghoster.comfysatlas.client;

import java.lang.reflect.Method;

import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.fml.ModList;

// Comfy's Combat, por reflexión (no es obligatorio): ¿está dando un golpe ahora? Mientras pega, el libro se cierra
final class CombatBridge {
    private static Method striking;
    private static boolean checked;

    private CombatBridge() {
    }

    static boolean striking(AbstractClientPlayer player) {
        if (!checked) {
            checked = true;
            if (ModList.get().isLoaded("comfyscombat")) {
                try {
                    striking = Class.forName("com.comfyghoster.comfyscombat.client.FistAnimator").getMethod("isStriking", AbstractClientPlayer.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    striking = null;
                }
            }
        }
        if (striking == null) {
            return false;
        }
        try {
            return (Boolean) striking.invoke(null, player);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }
}
