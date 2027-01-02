package com.comfyghoster.comfyscombat;

import java.lang.reflect.Method;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;

// Compatibilidad opcional con Comfy's Movements (por reflexión): un bloqueo perfecto provoca su efecto de esquive perfecto (zona lenta)
// sin mover al jugador. Sin Movements, o con una versión sin ese método, no pasa nada
final class MovementsServerCompat {
    private static boolean resolved;
    private static Method perfectBlock;

    private MovementsServerCompat() {
    }

    // text = con el aviso "¡Esquivado!" de Movements (parando un filo con los puños no: ya sale "Bloqueado")
    static void perfectBlock(ServerPlayer player, boolean text) {
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded("comfysmovements")) {
                try {
                    perfectBlock = Class.forName("com.comfyghoster.comfysmovements.MovementsApi").getMethod("perfectBlock", ServerPlayer.class, boolean.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    ComfysCombat.LOGGER.info("This Comfy's Movements version has no perfect block effect");
                }
            }
        }
        if (perfectBlock == null) {
            return;
        }
        try {
            perfectBlock.invoke(null, player, text);
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysCombat.LOGGER.warn("Calling Comfy's Movements failed; disabling the perfect block effect", e);
            perfectBlock = null;
        }
    }
}
