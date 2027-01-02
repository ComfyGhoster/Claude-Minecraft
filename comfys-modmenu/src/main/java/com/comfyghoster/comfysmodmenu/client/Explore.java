package com.comfyghoster.comfysmodmenu.client;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import com.comfyghoster.comfysmodmenu.ComfysModMenu;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

// EXPLORAR: la portada de la tienda, para descubrir mods que no salen en los primeros puestos. Son varias filas, y cada una pide a Modrinth
// un trozo al azar de una lista distinta:
//  GEMS    joyas ocultas: pocas descargas, pero muchos seguidores para las que tienen (a quien lo prueba, le gusta)
//  STYLE   de la categoría que más se repite entre los mods que ya tienes
//  RISING  creados en los últimos tres meses y con más seguidores
//  THEME   una categoría al azar (en las dos de categoría, sin los de más de un millón de descargas: esos ya los conoce todo el mundo)
//  RESOURCEPACK, SHADER, DATAPACK   paquetes de recursos, shaders y paquetes de datos: cada uno con su fila, siempre
// Cambian cada vez que se abre el juego y con el botón de barajar. Los elegidos para STYLE se calculan aquí: a Modrinth no se le cuenta nada nuevo
final class Explore {
    enum Id {
        GEMS, STYLE, RISING, THEME, RESOURCEPACK, SHADER, DATAPACK
    }

    // "tag" = la categoría o el tipo del que va la fila ("" si no tiene)
    record Row(Id id, String tag, List<Shop.Entry> entries, boolean loading, boolean error) {
    }

    private static final int SAMPLE = 60;
    private static final int KEEP = 20;
    // Las categorías que dan contenido (una fila de "librerías" no le descubre nada a nadie)
    private static final List<String> THEMES = List.of("adventure", "worldgen", "mobs", "equipment", "decoration", "magic", "technology", "food",
            "storage", "transportation", "game-mechanics");
    private static final long THREE_MONTHS = 90L * 24 * 3600;

    private static final Random RANDOM = new Random();
    private static final Row[] ROWS = new Row[Id.values().length];
    // Lo que ya ha salido en esta partida: al barajar, van primero los que no se han visto
    private static final Set<String> SEEN = new HashSet<>();
    private static boolean started;
    private static int generation;

    private Explore() {
    }

    static synchronized List<Row> rows() {
        List<Row> out = new ArrayList<>();
        for (Row row : ROWS) {
            if (row != null) {
                out.add(row);
            }
        }
        return out;
    }

    // Al abrir la tienda: la primera vez, o si la vez anterior no hubo conexión
    static synchronized void open() {
        if (!started || rows().stream().allMatch(Row::error)) {
            shuffle();
        }
    }

    static synchronized void shuffle() {
        started = true;
        int turn = ++generation;
        String theme = THEMES.get(RANDOM.nextInt(THEMES.size()));
        for (Id id : Id.values()) {
            ROWS[id.ordinal()] = new Row(id, "", List.of(), true, false);
        }
        load(turn, Id.GEMS, Filters.Kind.MOD, "", 500);
        load(turn, Id.RISING, Filters.Kind.MOD, "", 0);
        load(turn, Id.THEME, Filters.Kind.MOD, theme, 120);
        load(turn, Id.RESOURCEPACK, Filters.Kind.RESOURCEPACK, Filters.Kind.RESOURCEPACK.api(), 150);
        load(turn, Id.SHADER, Filters.Kind.SHADER, Filters.Kind.SHADER.api(), 60);
        load(turn, Id.DATAPACK, Filters.Kind.DATAPACK, Filters.Kind.DATAPACK.api(), 150);
        // (para saber tu estilo, antes hay que reconocer los mods instalados)
        Installer.scan(() -> Modrinth.pool().execute(() -> {
            String style = style(theme);
            synchronized (Explore.class) {
                if (turn == generation) {
                    load(turn, Id.STYLE, Filters.Kind.MOD, style, 120);
                }
            }
        }));
    }

    // Una de las cuatro categorías que más tienes (las que más, salen más a menudo); sin datos, una al azar
    private static String style(String theme) {
        Map<String, Integer> count = new HashMap<>();
        try {
            List<String> ids = new ArrayList<>(Installer.present());
            Collections.shuffle(ids, RANDOM);
            JsonArray some = new JsonArray();
            ids.stream().limit(150).forEach(some::add);
            if (!some.isEmpty()) {
                for (JsonElement e : Modrinth.getJson(Modrinth.API + "/projects?ids=" + Shop.encode(some.toString())).getAsJsonArray()) {
                    Modrinth.parse(e.getAsJsonObject()).categories().stream().filter(c -> THEMES.contains(c) && !c.equals(theme))
                            .forEach(c -> count.merge(c, 1, Integer::sum));
                }
            }
        } catch (Exception e) {
            ComfysModMenu.LOGGER.debug("Comfy's Mod Menu: could not read the categories of the installed mods", e);
        }
        List<String> best = count.keySet().stream().sorted(Comparator.comparing((String c) -> count.get(c)).reversed()).limit(4).toList();
        int pick = RANDOM.nextInt(Math.max(1, best.stream().mapToInt(count::get).sum()));
        for (String c : best) {
            pick -= count.get(c);
            if (pick < 0) {
                return c;
            }
        }
        List<String> rest = THEMES.stream().filter(c -> !c.equals(theme)).toList();
        return rest.get(RANDOM.nextInt(rest.size()));
    }

    // spread = hasta qué puesto de la lista se puede empezar a mirar
    private static void load(int turn, Id id, Filters.Kind kind, String tag, int spread) {
        ROWS[id.ordinal()] = new Row(id, tag, List.of(), true, false);
        int from = spread == 0 ? 0 : RANDOM.nextInt(spread);
        Modrinth.pool().execute(() -> {
            Row row = new Row(id, tag, List.of(), false, true);
            // (si una fila falla, se vuelve a pedir un par de veces: que no desaparezca por un tropiezo de la conexión)
            for (int tries = 0; tries < 3 && row.error(); tries++) {
                try {
                    if (tries > 0) {
                        Thread.sleep(1200L * tries);
                    }
                    row = new Row(id, tag, pick(id, kind, tag, from), false, false);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    ComfysModMenu.LOGGER.info("Comfy's Mod Menu: Explore could not reach Modrinth ({})", e.toString());
                }
            }
            synchronized (Explore.class) {
                if (turn == generation) {
                    ROWS[id.ordinal()] = row;
                }
            }
        });
    }

    private static List<Shop.Entry> pick(Id id, Filters.Kind kind, String tag, int from) throws Exception {
        List<String> rules = new ArrayList<>(List.of("project_type:" + kind.api(), "versions:" + Shop.gameVersion()));
        if (kind == Filters.Kind.MOD) {
            rules.add("categories:neoforge");
            rules.add("categories!=library");
        }
        switch (id) {
            case GEMS -> rules.addAll(List.of("downloads>3000", "downloads<100000", "follows>80"));
            case RISING -> rules.addAll(List.of("created_timestamp>" + (System.currentTimeMillis() / 1000 - THREE_MONTHS), "follows>10"));
            case STYLE, THEME -> rules.addAll(List.of("categories:" + tag, "follows>60", "downloads<1000000"));
            case RESOURCEPACK, SHADER, DATAPACK -> rules.add("follows>60");
        }
        JsonArray facets = new JsonArray();
        for (String rule : rules) {
            JsonArray one = new JsonArray();
            one.add(rule);
            facets.add(one);
        }
        String url = Modrinth.API + "/search?limit=" + SAMPLE + "&index=follows&facets=" + Shop.encode(facets.toString()) + "&offset=";
        JsonArray hits = Modrinth.getJson(url + from).getAsJsonObject().getAsJsonArray("hits");
        // (si la lista es más corta que eso, desde el principio)
        if (hits.size() < KEEP && from > 0) {
            hits = Modrinth.getJson(url + 0).getAsJsonObject().getAsJsonArray("hits");
        }
        List<JsonObject> all = new ArrayList<>();
        hits.forEach(h -> all.add(h.getAsJsonObject()));
        Collections.shuffle(all, RANDOM);
        if (id == Id.GEMS) {
            // De la muestra, los que más seguidores tienen por cada descarga
            all.sort(Comparator.comparingDouble(Explore::love).reversed());
            all.subList(Math.min(all.size(), KEEP + 10), all.size()).clear();
            Collections.shuffle(all, RANDOM);
        }
        // Primero lo que no se ha visto todavía y tiene fotos
        synchronized (Explore.class) {
            all.sort(Comparator.comparingInt((JsonObject h) -> (SEEN.contains(Modrinth.str(h, "project_id")) ? 2 : 0)
                    + (h.has("gallery") && h.get("gallery").isJsonArray() && !h.getAsJsonArray("gallery").isEmpty() ? 0 : 1)));
        }
        JsonArray chosen = new JsonArray();
        all.stream().limit(KEEP).forEach(chosen::add);
        List<Shop.Entry> entries = new ArrayList<>(Shop.entries(chosen, kind));
        // (las fotos WEBP no se pueden enseñar: esos, al final)
        entries.sort(Comparator.comparingInt(e -> ShopScreen.photosOf(e).isEmpty() ? 1 : 0));
        synchronized (Explore.class) {
            entries.stream().limit(5).forEach(e -> SEEN.add(e.id()));
        }
        return List.copyOf(entries);
    }

    private static double love(JsonObject hit) {
        return hit.get("follows").getAsDouble() / Math.max(1.0, hit.get("downloads").getAsDouble());
    }
}
