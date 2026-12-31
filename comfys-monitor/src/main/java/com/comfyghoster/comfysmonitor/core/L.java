package com.comfyghoster.comfysmonitor.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;

// Textos traducidos que se pueden pedir desde CUALQUIER hilo (el de los consejos, el del muestreador...). El "Tr" del panel guarda
// un caché que solo puede tocar el hilo de dibujo; este no guarda nada: lee el idioma de Minecraft (que no cambia mientras se lee)
public final class L {
    private L() {
    }

    public static String get(String key) {
        try {
            return Language.getInstance().getOrDefault(key);
        } catch (Throwable t) {
            return key;
        }
    }

    public static String f(String key, Object... args) {
        String text = get(key);
        try {
            return String.format(text, args);
        } catch (RuntimeException e) {
            return text;
        }
    }

    // ¿El juego está en español? (para los textos de los archivos de consejos, que traen "es" y "en")
    public static boolean spanish() {
        try {
            return Minecraft.getInstance().getLanguageManager().getSelected().startsWith("es");
        } catch (Throwable t) {
            return true;
        }
    }

    // De un objeto {"es": "...", "en": "..."} (o de un texto suelto), el del idioma del juego
    public static String pick(JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return "";
        }
        if (element.isJsonPrimitive()) {
            return element.getAsString();
        }
        if (element.isJsonObject()) {
            JsonObject o = element.getAsJsonObject();
            String lang = spanish() ? "es" : "en";
            if (o.has(lang)) {
                return o.get(lang).getAsString();
            }
            if (o.has("en")) {
                return o.get("en").getAsString();
            }
            if (o.has("es")) {
                return o.get("es").getAsString();
            }
        }
        return "";
    }
}
