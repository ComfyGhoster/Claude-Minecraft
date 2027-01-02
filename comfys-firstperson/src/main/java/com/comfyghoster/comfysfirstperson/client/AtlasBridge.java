package com.comfyghoster.comfysfirstperson.client;

import java.lang.reflect.Method;

import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.fml.ModList;

// Comfy's Atlas, por reflexión (no es obligatorio): por dónde va la animación de sacar el libro y abrirlo
final class AtlasBridge {
    private static boolean tried;
    private static Method opening;

    private AtlasBridge() {
    }

    // { cuánto está abierto (0 a 1), cuánto ha llegado la otra mano a la tapa, cuánto ha salido del bolsillo }, o null sin Atlas (o con uno viejo)
    static float[] opening(AbstractClientPlayer player, float tickDelta) {
        if (!tried) {
            tried = true;
            if (ModList.get().isLoaded("comfysatlas")) {
                try {
                    opening = Class.forName("com.comfyghoster.comfysatlas.client.BookHold").getMethod("opening", AbstractClientPlayer.class, float.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    opening = null;
                }
            }
        }
        if (opening == null) {
            return null;
        }
        try {
            return (float[]) opening.invoke(null, player, tickDelta);
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }
}
