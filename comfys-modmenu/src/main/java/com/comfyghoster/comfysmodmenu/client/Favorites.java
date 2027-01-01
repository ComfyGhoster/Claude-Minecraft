package com.comfyghoster.comfysmodmenu.client;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.comfyghoster.comfysmodmenu.ComfysModMenu;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.neoforged.fml.loading.FMLPaths;

// LOS FAVORITOS de la tienda: lo que guardas con el corazón para decidir después. Se apuntan en config/comfysmodmenu-favoritos.json con lo justo
// para enseñarlos al momento, también sin conexión (nombre, autor, icono...); su página se pide a Modrinth al abrir la lista
final class Favorites {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    // Por orden de llegada (en la lista, el último guardado va primero)
    private static Map<String, Shop.Entry> saved;

    private Favorites() {
    }

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("comfysmodmenu-favoritos.json");
    }

    private static synchronized Map<String, Shop.Entry> saved() {
        if (saved == null) {
            saved = new LinkedHashMap<>();
            try {
                if (Files.exists(file())) {
                    for (JsonElement e : JsonParser.parseString(Files.readString(file(), StandardCharsets.UTF_8)).getAsJsonArray()) {
                        Shop.Entry entry = read(e.getAsJsonObject());
                        saved.put(entry.id(), entry);
                    }
                }
            } catch (Exception e) {
                ComfysModMenu.LOGGER.warn("Comfy's Mod Menu: could not read the favorites", e);
                // (estropeado: se aparta en vez de pisarlo)
                try {
                    Files.move(file(), file().resolveSibling("comfysmodmenu-favoritos.json.bak"), StandardCopyOption.REPLACE_EXISTING);
                } catch (java.io.IOException ignored) {
                    // (no se pudo apartar)
                }
            }
        }
        return saved;
    }

    static synchronized boolean has(String id) {
        return saved().containsKey(id);
    }

    static synchronized int count() {
        return saved().size();
    }

    static synchronized List<Shop.Entry> all() {
        return new ArrayList<>(saved().values()).reversed();
    }

    // Lo guarda o lo quita. Devuelve si ahora está guardado
    static synchronized boolean toggle(Shop.Entry entry) {
        boolean added = saved().remove(entry.id()) == null;
        if (added) {
            saved().put(entry.id(), entry);
        }
        save();
        return added;
    }

    private static void save() {
        JsonArray out = new JsonArray();
        saved.values().forEach(e -> out.add(write(e)));
        try {
            // (primero en un archivo aparte: si el juego se cierra a medias, no se pierde la lista)
            Path temp = file().resolveSibling("comfysmodmenu-favoritos.json.tmp");
            Files.writeString(temp, GSON.toJson(out), StandardCharsets.UTF_8);
            Files.move(temp, file(), StandardCopyOption.REPLACE_EXISTING);
        } catch (java.io.IOException e) {
            ComfysModMenu.LOGGER.warn("Comfy's Mod Menu: could not save the favorites", e);
        }
    }

    private static JsonObject write(Shop.Entry e) {
        JsonObject o = new JsonObject();
        o.addProperty("id", e.id());
        o.addProperty("slug", e.project().slug());
        o.addProperty("title", e.title());
        o.addProperty("author", e.author());
        o.addProperty("description", e.description());
        o.addProperty("icon_url", e.project().iconUrl());
        o.addProperty("downloads", e.downloads());
        o.addProperty("followers", e.followers());
        o.addProperty("kind", e.kind().name());
        o.addProperty("fits", e.fits());
        return o;
    }

    // (la página, sin texto ni fotos hasta que llegue de Modrinth)
    private static Shop.Entry read(JsonObject o) {
        Modrinth.Project project = Modrinth.parse(o);
        return new Shop.Entry(project.id(), project.title(), Shop.text(o, "author"), Shop.text(o, "description"), project.downloads(), project.followers(),
                project, Filters.Kind.valueOf(Modrinth.str(o, "kind")), o.get("fits").getAsBoolean());
    }
}
