package com.comfyghoster.comfysfirstperson.client;

import java.lang.reflect.Method;

import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.fml.ModList;

// Comfy's Atlas, por reflexión (no es obligatorio): por dónde va la animación de sacar el libro y abrirlo
final class AtlasBridge {
    private static boolean tried;
    private static Method opening;
    private static boolean ownHands;

    private AtlasBridge() {
    }

    private static void look() {
        if (!tried) {
            tried = true;
            if (ModList.get().isLoaded("comfysatlas")) {
                try {
                    Class<?> hold = Class.forName("com.comfyghoster.comfysatlas.client.BookHold");
                    opening = hold.getMethod("opening", AbstractClientPlayer.class, float.class);
                    ownHands = (Boolean) hold.getMethod("ownHands").invoke(null);
                } catch (ReflectiveOperationException | LinkageError e) {
                    opening = null;
                }
            }
        }
    }

    // ¿Dibuja el Atlas el libro y los brazos por su cuenta, clavados en la vista? (los Atlas viejos no: el libro iba en las manos del cuerpo)
    static boolean ownHands() {
        look();
        return ownHands;
    }

    // ¿Lo tiene contra el pecho (agachado)? Entonces lo sujetan las manos del cuerpo, como en tercera persona: mirando abajo se ve ahí
    static boolean onChest(AbstractClientPlayer player) {
        float[] o = opening(player, 1.0f);
        return o != null && o.length > 3 && o[3] >= ON_CHEST;
    }

    // (el mismo que en AtlasItemRenderer y HandBook)
    private static final float ON_CHEST = 0.5f;

    // ¿Está pegando con el libro cerrado? Entonces los brazos son los del cuerpo, los del golpe
    static boolean striking(AbstractClientPlayer player) {
        float[] o = opening(player, 1.0f);
        return o != null && o.length > 5 && o[5] > 0.3f;
    }

    // { cuánto está abierto (0 a 1), cuánto ha llegado la otra mano a la tapa, cuánto ha salido del bolsillo }, o null sin Atlas (o con uno viejo)
    static float[] opening(AbstractClientPlayer player, float tickDelta) {
        look();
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
