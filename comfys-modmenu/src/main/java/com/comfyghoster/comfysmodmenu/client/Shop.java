package com.comfyghoster.comfysmodmenu.client;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.comfyghoster.comfysmodmenu.ComfysModMenu;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.SharedConstants;

// LO QUE ENSEÑA LA TIENDA: busca en Modrinth (API pública, sin clave) con los filtros elegidos (ver Filters). Los resultados llegan de 20 en 20 (al bajar por la lista se pide la página siguiente). Por cada página son dos preguntas:
//  1) GET /search           → qué mods salen, con su autor
//  2) GET /projects?ids=... → sus páginas (descripción larga, fotos y el icono ORIGINAL: el de la búsqueda es WEBP, que Minecraft no lee)
// Todo en hilos aparte. La pantalla lee "view", que se cambia entera de una vez (así nunca ve una lista a medias)
final class Shop {
    private static final int PAGE = 20;

    enum Sort {
        RELEVANCE, DOWNLOADS, NEWEST, UPDATED
    }

    // "fits" = tiene versión para este juego (se puede instalar); lo demás solo se puede mirar
    record Entry(String id, String title, String author, String description, long downloads, long followers, Modrinth.Project project,
            Filters.Kind kind, boolean fits) {
    }

    // Lo que se ve ahora: los mods que han llegado, cuántos hay en total, si se está pidiendo algo y si falló
    record View(List<Entry> entries, int total, boolean loading, boolean error) {
    }

    private volatile View view = new View(List.of(), 0, true, false);
    private String query = "";
    private Sort sort = Sort.RELEVANCE;
    private Filters.Kind kind = Filters.Kind.MOD;
    private String facets = "";
    private int offset;
    // Cada búsqueda nueva lleva un número: si llega la respuesta de una vieja, se ignora
    private int generation;

    View view() {
        return view;
    }

    synchronized void search(String query, Sort sort, Filters filters) {
        this.query = query;
        this.sort = sort;
        this.kind = filters.kind();
        this.facets = filters.facets();
        generation++;
        offset = 0;
        view = new View(List.of(), 0, true, false);
        fetch();
    }

    // Una lista ya hecha (una fila de Explorar)
    synchronized void show(List<Entry> entries) {
        generation++;
        offset = entries.size();
        view = new View(entries, entries.size(), false, false);
    }

    // La página siguiente (o reintentar la que falló)
    synchronized void more(boolean retry) {
        View now = view;
        if (now.loading() || now.error() && !retry || !now.error() && offset >= now.total()) {
            return;
        }
        view = new View(now.entries(), now.total(), true, false);
        fetch();
    }

    private void fetch() {
        int id = generation;
        int from = offset;
        Filters.Kind type = kind;
        String url = Modrinth.API + "/search?limit=" + PAGE + "&offset=" + from + "&index=" + sort.name().toLowerCase(java.util.Locale.ROOT)
                + "&query=" + encode(query) + "&facets=" + encode(facets);
        Modrinth.pool().execute(() -> {
            try {
                JsonObject answer = Modrinth.getJson(url).getAsJsonObject();
                JsonArray hits = answer.getAsJsonArray("hits");
                arrived(id, entries(hits, type), hits.size(), answer.get("total_hits").getAsInt());
            } catch (Exception e) {
                ComfysModMenu.LOGGER.info("Comfy's Mod Menu: the shop could not reach Modrinth ({})", e.toString());
                failed(id);
            }
        });
    }

    // Los resultados de una búsqueda, con la página de cada uno
    static List<Entry> entries(JsonArray hits, Filters.Kind type) throws Exception {
        Map<String, Modrinth.Project> projects = projects(hits);
        List<Entry> page = new ArrayList<>();
        for (JsonElement e : hits) {
            JsonObject hit = e.getAsJsonObject();
            Modrinth.Project project = projects.get(Modrinth.str(hit, "project_id"));
            String title = Modrinth.str(hit, "title");
            if (project != null && title != null) {
                page.add(new Entry(project.id(), title, text(hit, "author"), text(hit, "description"), project.downloads(), project.followers(),
                        project, type, fits(type, hit)));
            }
        }
        return page;
    }

    // ¿Se puede instalar en este juego? (los modpacks no: son una instancia entera, los instala el launcher)
    private static boolean fits(Filters.Kind kind, JsonObject hit) {
        if (!Installer.has(hit, "versions", gameVersion())) {
            return false;
        }
        return switch (kind) {
            case MOD -> Installer.has(hit, "categories", "neoforge");
            case SHADER -> Installer.has(hit, "categories", "iris") || Installer.has(hit, "categories", "optifine");
            case DATAPACK, RESOURCEPACK -> true;
            case MODPACK -> false;
        };
    }

    private static Map<String, Modrinth.Project> projects(JsonArray hits) throws Exception {
        Map<String, Modrinth.Project> out = new HashMap<>();
        if (hits.isEmpty()) {
            return out;
        }
        JsonArray ids = new JsonArray();
        hits.forEach(h -> ids.add(h.getAsJsonObject().get("project_id")));
        for (JsonElement p : Modrinth.getJson(Modrinth.API + "/projects?ids=" + encode(ids.toString())).getAsJsonArray()) {
            Modrinth.Project project = Modrinth.parse(p.getAsJsonObject());
            out.put(project.id(), project);
        }
        return out;
    }

    private synchronized void arrived(int id, List<Entry> page, int count, int total) {
        if (id != generation) {
            return;
        }
        offset += count;
        // (si la lista de Modrinth cambia entre página y página, un mod podría venir dos veces)
        List<Entry> all = new ArrayList<>(view.entries());
        Set<String> seen = new HashSet<>();
        all.forEach(e -> seen.add(e.id()));
        page.stream().filter(e -> seen.add(e.id())).forEach(all::add);
        view = new View(List.copyOf(all), count == 0 ? offset : total, false, false);
    }

    private synchronized void failed(int id) {
        if (id == generation) {
            view = new View(view.entries(), view.total(), false, true);
        }
    }

    static String gameVersion() {
        return SharedConstants.getCurrentVersion().getName();
    }

    static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }

    private static String text(JsonObject o, String key) {
        String value = Modrinth.str(o, key);
        return value == null ? "" : value;
    }
}
