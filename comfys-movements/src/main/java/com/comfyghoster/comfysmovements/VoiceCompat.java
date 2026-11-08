package com.comfyghoster.comfysmovements;

import java.lang.reflect.Method;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;

// Compatibilidad opcional con Comfy's Voice (el mod de voces de la serie). No dependemos de Voice al compilar: si está
// instalado, buscamos su clase VoiceApi por el nombre (reflexión) y le avisamos; si no está, no pasa nada
final class VoiceCompat {
    private static boolean resolved;
    private static Method hardLanding;

    private VoiceCompat() {
    }

    // Que suene la voz de caída fuerte (en lugar del quejido normal de caída)
    static void hardLanding(ServerPlayer player) {
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded("comfysvoice")) {
                try {
                    hardLanding = Class.forName("com.comfyghoster.comfysvoice.VoiceApi").getMethod("hardLanding", ServerPlayer.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    ComfysMovements.LOGGER.warn("Comfy's Voice is installed but its VoiceApi could not be found; hard landings will use the normal fall voice", e);
                }
            }
        }
        if (hardLanding == null) {
            return;
        }
        try {
            hardLanding.invoke(null, player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysMovements.LOGGER.warn("Calling Comfy's Voice failed; disabling the hard landing voice", e);
            hardLanding = null;
        }
    }
}
