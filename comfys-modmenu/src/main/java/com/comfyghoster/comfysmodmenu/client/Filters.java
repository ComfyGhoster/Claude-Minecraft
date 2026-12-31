package com.comfyghoster.comfysmodmenu.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.comfyghoster.comfysmodmenu.ComfysModMenu;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.client.resources.language.I18n;

// LOS FILTROS DE LA TIENDA, los mismos que tiene Modrinth: tipo de contenido, cargador, versión del juego, categorías, lado (cliente o
// servidor) y código abierto. Un clic pide esa etiqueta; con el botón derecho, la excluye.
// Cargadores y versiones se suman ("NeoForge o Forge"); las categorías se exigen todas ("magia y criaturas"), como en su web
final class Filters {
    enum Kind {
        MOD, DATAPACK, RESOURCEPACK, SHADER, MODPACK;

        String api() {
            return name().toLowerCase(Locale.ROOT);
        }

        String text() {
            return I18n.get("comfysmodmenu.kind." + api());
        }
    }

    // Un grupo de etiquetas. "exclude" = se puede excluir con el botón derecho
    record Group(String id, List<String> values, boolean exclude) {
    }

    private static final List<String> MOD_LOADERS = List.of("neoforge", "forge", "fabric", "quilt", "babric", "legacy-fabric", "liteloader",
            "modloader", "ornithe", "rift");
    private static final List<String> PACK_LOADERS = List.of("neoforge", "forge", "fabric", "quilt");
    private static final List<String> SHADER_LOADERS = List.of("iris", "optifine", "vanilla", "canvas");
    private static final List<String> MOD_CATEGORIES = List.of("adventure", "worldgen", "mobs", "equipment", "decoration", "magic", "technology",
            "food", "storage", "transportation", "game-mechanics", "optimization", "utility", "library", "cursed", "economy", "management",
            "minigame", "social");

    // Todas las versiones de Minecraft, de la más nueva a la más vieja: las normales, y también con las de prueba
    private static volatile List<String> releases = List.of();
    private static volatile List<String> everyVersion = List.of();
    private static volatile boolean asked;

    private Kind kind = Kind.MOD;
    // "grupo:etiqueta" -> true = se pide, false = se excluye
    private final Map<String, Boolean> picks = new LinkedHashMap<>();
    boolean snapshots;

    Filters() {
        reset();
    }

    Kind kind() {
        return kind;
    }

    // Como al abrir la tienda: lo que funciona en este juego
    void reset() {
        picks.clear();
        snapshots = false;
        picks.put("version:" + Shop.gameVersion(), true);
        defaultLoader();
    }

    // Cada tipo tiene sus propias etiquetas; la versión y el código abierto se conservan
    void kind(Kind next) {
        if (next != kind) {
            kind = next;
            picks.keySet().removeIf(k -> !k.startsWith("version:") && !k.startsWith("license:"));
            defaultLoader();
        }
    }

    private void defaultLoader() {
        if (kind == Kind.MOD || kind == Kind.MODPACK) {
            picks.put("loader:neoforge", true);
        }
    }

    Boolean pick(String key) {
        return picks.get(key);
    }

    void toggle(String key, boolean include) {
        if (Boolean.valueOf(include).equals(picks.get(key))) {
            picks.remove(key);
        } else {
            picks.put(key, include);
        }
    }

    List<Group> groups() {
        List<Group> out = new ArrayList<>();
        switch (kind) {
            case MOD -> out.add(new Group("loader", MOD_LOADERS, true));
            case MODPACK -> out.add(new Group("loader", PACK_LOADERS, true));
            case SHADER -> out.add(new Group("loader", SHADER_LOADERS, true));
            default -> {
            }
        }
        out.add(new Group("version", versions(), false));
        switch (kind) {
            case MOD, DATAPACK -> out.add(new Group("category", MOD_CATEGORIES, true));
            case MODPACK -> out.add(new Group("category", List.of("adventure", "challenging", "combat", "kitchen-sink", "lightweight", "magic",
                    "multiplayer", "optimization", "quests", "technology"), true));
            case RESOURCEPACK -> {
                out.add(new Group("category", List.of("combat", "cursed", "decoration", "modded", "realistic", "simplistic", "themed", "tweaks",
                        "utility", "vanilla-like"), true));
                out.add(new Group("feature", List.of("audio", "blocks", "core-shaders", "entities", "environment", "equipment", "fonts", "gui",
                        "items", "locale", "models"), true));
                out.add(new Group("resolution", List.of("8x-", "16x", "32x", "48x", "64x", "128x", "256x", "512x+"), true));
            }
            case SHADER -> {
                out.add(new Group("category", List.of("cartoon", "cursed", "fantasy", "realistic", "semi-realistic", "vanilla-like"), true));
                out.add(new Group("feature", List.of("atmosphere", "bloom", "colored-lighting", "foliage", "path-tracing", "pbr", "reflections",
                        "shadows"), true));
                out.add(new Group("performance", List.of("potato", "low", "medium", "high", "screenshot"), true));
            }
        }
        if (kind == Kind.MOD || kind == Kind.MODPACK) {
            out.add(new Group("side", List.of("client", "server"), false));
        }
        out.add(new Group("license", List.of("open_source"), false));
        return out;
    }

    // El texto de una etiqueta. Versiones y resoluciones van tal cual
    static String label(String group, String value) {
        if (group.equals("version") || group.equals("resolution")) {
            return value.equals("8x-") ? "≤ 8x" : value.equals("512x+") ? "≥ 512x" : value;
        }
        if (group.equals("loader")) {
            return switch (value) {
                case "neoforge" -> "NeoForge";
                case "liteloader" -> "LiteLoader";
                case "modloader" -> "ModLoader";
                case "optifine" -> "OptiFine";
                case "legacy-fabric" -> "Legacy Fabric";
                default -> value.substring(0, 1).toUpperCase(Locale.ROOT) + value.substring(1);
            };
        }
        return I18n.get("comfysmodmenu.tag." + value);
    }

    // Lo elegido, en una línea para el botón: "Mods · NeoForge · 1.21.1 · +2"
    String summary() {
        StringBuilder out = new StringBuilder(kind.text());
        int more = 0;
        for (Map.Entry<String, Boolean> e : picks.entrySet()) {
            String group = e.getKey().substring(0, e.getKey().indexOf(':'));
            if (e.getValue() && (group.equals("loader") || group.equals("version")) && picks.keySet().stream()
                    .filter(k -> k.startsWith(group + ":")).findFirst().orElse("").equals(e.getKey())) {
                out.append(" · ").append(label(group, e.getKey().substring(group.length() + 1)));
            } else {
                more++;
            }
        }
        return more == 0 ? out.toString() : out + " · +" + more;
    }

    // Las reglas para la búsqueda de Modrinth: lista de grupos; dentro de un grupo basta con una, y todos los grupos se cumplen a la vez
    String facets() {
        List<List<String>> all = new ArrayList<>();
        all.add(List.of("project_type:" + kind.api()));
        List<String> loaders = new ArrayList<>();
        List<String> versions = new ArrayList<>();
        picks.forEach((key, include) -> {
            String group = key.substring(0, key.indexOf(':'));
            String value = key.substring(group.length() + 1);
            switch (group) {
                case "version" -> versions.add("versions:" + value);
                case "side" -> {
                }
                case "license" -> all.add(List.of("open_source:true"));
                default -> {
                    if (!include) {
                        all.add(List.of("categories!=" + value));
                    } else if (group.equals("loader")) {
                        loaders.add("categories:" + value);
                    } else {
                        all.add(List.of("categories:" + value));
                    }
                }
            }
        });
        if (!loaders.isEmpty()) {
            all.add(loaders);
        }
        if (!versions.isEmpty()) {
            all.add(versions);
        }
        boolean client = picks.containsKey("side:client");
        boolean server = picks.containsKey("side:server");
        if (client && server) {
            all.add(List.of("client_side:required"));
            all.add(List.of("server_side:required"));
        } else if (client || server) {
            String here = client ? "client_side" : "server_side";
            String there = client ? "server_side" : "client_side";
            all.add(List.of(here + ":optional", here + ":required"));
            all.add(List.of(there + ":optional", there + ":unsupported"));
        }
        JsonArray json = new JsonArray();
        for (List<String> group : all) {
            JsonArray one = new JsonArray();
            group.forEach(one::add);
            json.add(one);
        }
        return json.toString();
    }

    // ---- Las versiones de Minecraft (se piden una vez a Modrinth; mientras, solo la de este juego)

    private List<String> versions() {
        List<String> known = snapshots ? everyVersion : releases;
        List<String> out = new ArrayList<>();
        out.add(Shop.gameVersion());
        known.stream().filter(v -> !v.equals(Shop.gameVersion())).forEach(out::add);
        return out;
    }

    static void loadVersions() {
        if (asked) {
            return;
        }
        asked = true;
        Modrinth.pool().execute(() -> {
            try {
                List<String> normal = new ArrayList<>();
                List<String> every = new ArrayList<>();
                for (JsonElement e : Modrinth.getJson(Modrinth.API + "/tag/game_version").getAsJsonArray()) {
                    JsonObject o = e.getAsJsonObject();
                    String version = Modrinth.str(o, "version");
                    if (version != null) {
                        every.add(version);
                        if ("release".equals(Modrinth.str(o, "version_type"))) {
                            normal.add(version);
                        }
                    }
                }
                releases = List.copyOf(normal);
                everyVersion = List.copyOf(every);
            } catch (Exception e) {
                // (se vuelve a intentar la próxima vez que se abran los filtros)
                asked = false;
                ComfysModMenu.LOGGER.info("Comfy's Mod Menu: could not load the list of Minecraft versions ({})", e.toString());
            }
        });
    }
}
