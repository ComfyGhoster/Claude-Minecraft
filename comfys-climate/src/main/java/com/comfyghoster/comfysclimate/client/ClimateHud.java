package com.comfyghoster.comfysclimate.client;

import net.minecraft.util.Mth;

// Lo que leen los orbes de FRÍO y CALOR de la hotbar de Comfy's HUD (por reflexión, buscando esta clase por su nombre: NO cambiar el
// nombre de la clase ni de los métodos). De 0 (nada) a 1 (al límite)
public final class ClimateHud {
    private ClimateHud() {
    }

    public static float cold() {
        return Mth.clamp(-ClientClimate.shown() / 100.0f, 0.0f, 1.0f);
    }

    public static float heat() {
        return Mth.clamp(ClientClimate.shown() / 100.0f, 0.0f, 1.0f);
    }

    // Cuánto abriga lo que llevas puesto (para el orbe del abrigo): de 0 a 1 (lleno = WARMTH_FULL puntos, más o menos lo más abrigado de
    // Comfy's Tales) y sus puntos
    public static final float WARMTH_FULL = 12.0f;

    public static float warmth() {
        return Mth.clamp(ClientClimate.warmth / WARMTH_FULL, 0.0f, 1.0f);
    }

    public static int warmthPoints() {
        return Math.round(ClientClimate.warmth);
    }

    // ¿Hay datos del clima? (el servidor tiene el mod y ya ha mandado algo)
    public static boolean available() {
        return ClientClimate.received;
    }
}
