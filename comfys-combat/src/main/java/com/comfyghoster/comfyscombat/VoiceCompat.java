package com.comfyghoster.comfyscombat;

import java.lang.reflect.Method;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;

// Compatibilidad opcional con Comfy's Voice (el mod de voces de la serie). No dependemos de Voice al compilar: si está
// instalado, buscamos su clase VoiceApi por el nombre (reflexión) y le avisamos; si no está, no pasa nada
final class VoiceCompat {
    private static boolean resolved;
    private static Method spinAttack;

    private VoiceCompat() {
    }

    // Que suene el grito del giro (great = el del gran giro)
    static void spinAttack(ServerPlayer player, boolean great) {
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded("comfysvoice")) {
                try {
                    spinAttack = Class.forName("com.comfyghoster.comfysvoice.VoiceApi").getMethod("spinAttack", ServerPlayer.class, boolean.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    ComfysCombat.LOGGER.warn("Comfy's Voice is installed but its VoiceApi could not be found (old version?); the spin attack will be silent", e);
                }
            }
        }
        if (spinAttack == null) {
            return;
        }
        try {
            spinAttack.invoke(null, player, great);
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysCombat.LOGGER.warn("Calling Comfy's Voice failed; disabling the spin voice", e);
            spinAttack = null;
        }
    }
}
