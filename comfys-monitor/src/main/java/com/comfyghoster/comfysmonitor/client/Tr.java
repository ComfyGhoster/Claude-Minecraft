package com.comfyghoster.comfysmonitor.client;

import java.util.HashMap;

import net.minecraft.locale.Language;

// Textos traducidos, guardados en un caché. I18n.get() de Minecraft rehace el texto cada vez (con String.format, que crea basura); aquí
// cada clave se busca una sola vez por idioma. Para los textos con huecos (%s) se usa fmt(), y solo cuando cambian los datos
public final class Tr {
    private static Language language;
    private static final HashMap<String, String> CACHE = new HashMap<>();

    private Tr() {
    }

    public static String get(String key) {
        Language now = Language.getInstance();
        if (now != language) {
            language = now;
            CACHE.clear();
        }
        String value = CACHE.get(key);
        if (value == null) {
            value = now.getOrDefault(key);
            CACHE.put(key, value);
        }
        return value;
    }

    public static String fmt(String key, Object... args) {
        try {
            return String.format(get(key), args);
        } catch (RuntimeException e) {
            return get(key);
        }
    }
}
