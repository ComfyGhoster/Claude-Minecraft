package com.comfyghoster.comfyscompanions.client;

import java.lang.reflect.Method;

import com.comfyghoster.comfyscompanions.ComfysCompanions;

import net.neoforged.fml.ModList;

// Compatibilidad opcional con Comfy's Thoughts (el otro mod de la serie).
// - Lo que gritas con G o B lo haces tú mismo, así que tiene prioridad sobre cualquier pensamiento: Thoughts calla (yieldTo).
// - Cuando habla Asha, Thoughts solo deja de empezar pensamientos normales; nunca corta lo que tú estés diciendo ni la
//   herramienta rota ("damn") (yieldSoft).
// No dependemos de Thoughts al compilar: si está instalado, buscamos su clase ThoughtsApi por el nombre (reflexión);
// si no está, no pasa nada y Companions funciona como siempre. Mismo mecanismo que usa Comfy's Voice.
final class ThoughtsCompat {
    private static final String API = "com.comfyghoster.comfysthoughts.ThoughtsApi";

    private static boolean resolvedHard;
    private static Method yieldTo;
    private static boolean resolvedSoft;
    private static Method yieldSoft;

    private ThoughtsCompat() {
    }

    // Corta el pensamiento que suene y bloquea los nuevos durante "ticks" ticks (20 = 1 s)
    static void yieldTo(int ticks) {
        if (!resolvedHard) {
            resolvedHard = true;
            yieldTo = find("yieldTo");
        }
        if (yieldTo != null && !call(yieldTo, ticks)) {
            yieldTo = null;
        }
    }

    // Habla Asha: sin cortar nada de lo que dice el jugador. Con un Thoughts antiguo que no tiene esta función no hace
    // nada (mejor que cortar el "damn")
    static void yieldSoft(int ticks) {
        if (!resolvedSoft) {
            resolvedSoft = true;
            yieldSoft = find("yieldSoft");
        }
        if (yieldSoft != null && !call(yieldSoft, ticks)) {
            yieldSoft = null;
        }
    }

    // Un pensamiento solo de texto en el subtítulo de Thoughts. Devuelve false si Thoughts no está (o es antiguo):
    // entonces quien llama lo muestra por su cuenta
    private static boolean resolvedText;
    private static Method showText;

    static boolean showText(net.minecraft.network.chat.Component text, int ticks) {
        if (!resolvedText) {
            resolvedText = true;
            if (ModList.get().isLoaded("comfysthoughts")) {
                try {
                    showText = Class.forName(API).getMethod("showText", net.minecraft.network.chat.Component.class, int.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    ComfysCompanions.LOGGER.warn("Comfy's Thoughts is installed but has no ThoughtsApi.showText; update it", e);
                }
            }
        }
        if (showText == null) {
            return false;
        }
        try {
            showText.invoke(null, text, ticks);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysCompanions.LOGGER.warn("Calling Comfy's Thoughts failed; showing the notice without it", e);
            showText = null;
            return false;
        }
    }

    private static Method find(String name) {
        if (!ModList.get().isLoaded("comfysthoughts")) {
            return null;
        }
        try {
            return Class.forName(API).getMethod(name, int.class);
        } catch (ReflectiveOperationException | LinkageError e) {
            // Pasa si tienes una versión antigua de Thoughts que aún no tiene esta función
            ComfysCompanions.LOGGER.warn("Comfy's Thoughts is installed but has no ThoughtsApi.{}; update it to coordinate voices", name, e);
            return null;
        }
    }

    private static boolean call(Method method, int ticks) {
        try {
            method.invoke(null, ticks);
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            ComfysCompanions.LOGGER.warn("Calling Comfy's Thoughts failed; disabling the coordination", e);
            return false;
        }
    }
}
