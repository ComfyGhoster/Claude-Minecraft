package com.comfyghoster.comfyshud.client;

import java.lang.reflect.Method;

import com.comfyghoster.comfyshud.ComfysHud;

import net.neoforged.fml.loading.FMLEnvironment;

// De dónde sacan las barras de FRÍO y CALOR del retrato cuánto frío o calor tienes: de 0 (nada) a 1 (al límite).
// Lo da Comfy's Climate: la clase com.comfyghoster.comfysclimate.client.ClimateHud, con cold() y heat() (de 0 a 1), warmth() y
// warmthPoints() (el abrigo de la ropa) y available() (se buscan por su nombre, sin depender de ese mod al compilar). Sin él, ni las
// barras ni el orbe del abrigo salen
public final class HudClimate {
    // Solo para las pruebas desde el proyecto (DevOrbTest): valores fijos (negativo = no)
    public static float devCold = -1.0f;
    public static float devHeat = -1.0f;
    public static int devWarmth = -1;

    private static boolean resolved;
    private static Method cold;
    private static Method heat;
    private static Method warmth;
    private static Method warmthPoints;
    private static Method available;

    private HudClimate() {
    }

    // ¿Hay sistema de temperatura? (si no, el retrato no enseña las barras de frío y calor)
    public static boolean present() {
        return !FMLEnvironment.production && devCold >= 0.0f || available();
    }

    public static float cold() {
        if (!FMLEnvironment.production && devCold >= 0.0f) {
            return devCold;
        }
        resolve();
        return call(cold);
    }

    public static float heat() {
        if (!FMLEnvironment.production && devHeat >= 0.0f) {
            return devHeat;
        }
        resolve();
        return call(heat);
    }

    // El ABRIGO de lo que llevas puesto (para su orbe junto al retrato): de 0 a 1 y en puntos; available = si hay sistema de temperatura
    public static boolean available() {
        if (!FMLEnvironment.production && devWarmth >= 0) {
            return true;
        }
        resolve();
        try {
            return available != null && (boolean) available.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException e) {
            available = null;
            return false;
        }
    }

    public static float warmth() {
        if (!FMLEnvironment.production && devWarmth >= 0) {
            return Math.min(1.0f, devWarmth / 12.0f);
        }
        resolve();
        return call(warmth);
    }

    public static int warmthPoints() {
        if (!FMLEnvironment.production && devWarmth >= 0) {
            return devWarmth;
        }
        resolve();
        try {
            return warmthPoints != null ? ((Number) warmthPoints.invoke(null)).intValue() : 0;
        } catch (ReflectiveOperationException | RuntimeException e) {
            warmthPoints = null;
            return 0;
        }
    }

    private static float call(Method method) {
        if (method == null) {
            return 0.0f;
        }
        try {
            return Math.max(0.0f, Math.min(1.0f, ((Number) method.invoke(null)).floatValue()));
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysHud.LOGGER.warn("Reading the temperature for the HUD failed; the cold and heat orbs stay empty", e);
            cold = null;
            heat = null;
            warmth = null;
            return 0.0f;
        }
    }

    private static void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        try {
            Class<?> hud = Class.forName("com.comfyghoster.comfysclimate.client.ClimateHud");
            cold = hud.getMethod("cold");
            heat = hud.getMethod("heat");
            warmth = hud.getMethod("warmth");
            warmthPoints = hud.getMethod("warmthPoints");
            available = hud.getMethod("available");
        } catch (ClassNotFoundException e) {
            // Aún no hay sistema de temperatura: los orbes se quedan vacíos
        } catch (ReflectiveOperationException | LinkageError e) {
            ComfysHud.LOGGER.warn("The temperature mod is installed but the HUD cannot read it", e);
        }
    }
}
