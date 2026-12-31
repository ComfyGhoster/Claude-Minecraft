package com.comfyghoster.comfysmonitor.core;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

// La "BASE DE CONOCIMIENTO" de los consejos: archivos JSON dentro del mod (assets/comfysmonitor/consejos/*.json): mods que hacen lo
// mismo, mods de rendimiento, combinaciones que se llevan mal y los números de memoria y Java. Se pueden ampliar sin tocar el código,
// e incluso desde un paquete de recursos (cualquier "<espacio>:consejos/<nombre>.json": las listas se SUMAN a las del mod).
// Se lee fuera del hilo de dibujo, cuando se piden los consejos
final class Knowledge {
    final JsonArray categories = new JsonArray();
    final JsonArray performance = new JsonArray();
    final JsonArray combos = new JsonArray();
    JsonObject memory = new JsonObject();
    JsonObject java = new JsonObject();
    int files;

    private static final String[] FILES = { "duplicados.json", "rendimiento.json", "combinaciones.json", "general.json" };

    static Knowledge load() {
        Knowledge k = new Knowledge();
        boolean any = false;
        try {
            // Desde los recursos del juego (el mod + paquetes de recursos)
            Map<ResourceLocation, List<Resource>> stacks = Minecraft.getInstance().getResourceManager()
                    .listResourceStacks("consejos", rl -> rl.getPath().endsWith(".json"));
            for (Map.Entry<ResourceLocation, List<Resource>> e : stacks.entrySet()) {
                for (Resource resource : e.getValue()) {
                    try (Reader reader = resource.openAsReader()) {
                        k.merge(JsonParser.parseReader(reader).getAsJsonObject());
                        any = true;
                    } catch (Throwable t) {
                        Monitor.LOG.warn("[Comfy's Monitor] No se pudo leer {}: {}", e.getKey(), t.toString());
                    }
                }
            }
        } catch (Throwable t) {
            Monitor.LOG.warn("[Comfy's Monitor] No se pudieron listar los consejos: {}", t.toString());
        }
        if (!any) {
            // (si los recursos aún no están listos, directamente del archivo del mod)
            for (String name : FILES) {
                try (InputStream in = Knowledge.class.getResourceAsStream("/assets/comfysmonitor/consejos/" + name)) {
                    if (in != null) {
                        k.merge(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
                    }
                } catch (Throwable t) {
                    Monitor.LOG.warn("[Comfy's Monitor] No se pudo leer {}: {}", name, t.toString());
                }
            }
        }
        return k;
    }

    private void merge(JsonObject o) {
        files++;
        addAll(categories, o.get("categorias"));
        addAll(performance, o.get("mods"));
        addAll(combos, o.get("combinaciones"));
        if (o.has("memoria") && o.get("memoria").isJsonObject()) {
            memory = o.getAsJsonObject("memoria");
        }
        if (o.has("java") && o.get("java").isJsonObject()) {
            java = o.getAsJsonObject("java");
        }
    }

    private static void addAll(JsonArray into, JsonElement from) {
        if (from != null && from.isJsonArray()) {
            into.addAll(from.getAsJsonArray());
        }
    }

    double number(JsonObject o, String key, double def) {
        try {
            return o != null && o.has(key) ? o.get(key).getAsDouble() : def;
        } catch (Throwable t) {
            return def;
        }
    }

    String text(JsonObject o, String key, String def) {
        try {
            return o != null && o.has(key) ? o.get(key).getAsString() : def;
        } catch (Throwable t) {
            return def;
        }
    }
}
