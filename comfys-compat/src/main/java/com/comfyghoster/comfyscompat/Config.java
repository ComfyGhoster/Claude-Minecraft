package com.comfyghoster.comfyscompat;

import java.util.List;

import net.neoforged.neoforge.common.ModConfigSpec;

// Opciones de Comfy's Compat (config/comfyscompat-common.toml). Se leen al arrancar el mundo: los cambios se notan en el siguiente
public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue AUTO_BIOME_COMPAT = BUILDER
            .comment("Structures limited to vanilla biomes (or to biomes that this world cannot generate) can also spawn in equivalent",
                    "modded biomes (sharing tags like c:is_forest, c:is_desert, or a similar climate). Applies to new chunks")
            .define("autoBiomeCompat", true);

    public static final ModConfigSpec.IntValue MIN_POSSIBLE_BIOMES = BUILDER
            .comment("A structure gets extra biomes when fewer than this many of its biomes can generate in the world")
            .defineInRange("minPossibleBiomes", 4, 1, 64);

    // Generar el informe de estructuras solo al iniciar el mundo (y enseñar el resumen en el chat)
    public static final ModConfigSpec.BooleanValue AUTO_REPORT = BUILDER
            .comment("Write the structure report automatically when the world starts and show its summary in chat")
            .define("autoReport", true);

    public static final ModConfigSpec.BooleanValue ONLY_MODDED_BIOMES = BUILDER
            .comment("Only add biomes from mods (never extra vanilla biomes), so vanilla design is kept")
            .define("onlyModdedBiomes", true);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> BLACKLIST = BUILDER
            .comment("Structures that must not be touched: a structure id (\"modid:structure\") or a whole mod (\"modid\")")
            .defineListAllowEmpty("blacklist", List.of(), () -> "", o -> o instanceof String);

    // ---- APARICIONES DE MOBS (AutoSpawns) ----
    public static final ModConfigSpec.BooleanValue AUTO_SPAWNS = BUILDER
            .comment("Modded biomes get the mob spawns (from mob mods) that their equivalent biomes have (same tags like c:is_savanna, or a",
                    "similar climate). Fixes mob mods that only spawn in vanilla biomes. Never mixes land/ocean/river/cave or dimensions")
            .define("autoSpawns", true);

    public static final ModConfigSpec.BooleanValue ONLY_MODDED_MOBS = BUILDER
            .comment("Only copy spawns of mobs from mods (never extra vanilla mobs), so vanilla biome design is kept")
            .define("onlyModdedMobs", true);

    public static final ModConfigSpec.IntValue MAX_ADDED_PER_CATEGORY = BUILDER
            .comment("At most this many new mobs are added to each biome per category (monsters, creatures, ambient)")
            .defineInRange("maxAddedMobsPerCategory", 6, 0, 32);

    public static final ModConfigSpec.DoubleValue MAX_ADDED_WEIGHT_RATIO = BUILDER
            .comment("The added spawn weight of a category is at most this fraction of the weight the biome already had there",
                    "(1.0 = the added mobs are at most half of what spawns; they never raise the mob cap, only change which mobs appear)")
            .defineInRange("maxAddedWeightRatio", 1.0, 0.0, 10.0);

    public static final ModConfigSpec.DoubleValue MIN_SOURCE_SHARE = BUILDER
            .comment("A mob is copied only if at least this fraction of the equivalent biomes have it (0.34 = one of every three)")
            .defineInRange("minSourceShare", 0.34, 0.0, 1.0);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> SPAWN_BLACKLIST = BUILDER
            .comment("Mobs that are never copied: an entity id (\"modid:mob\") or a whole mod (\"modid\")")
            .defineListAllowEmpty("spawnBlacklist", List.of(), () -> "", o -> o instanceof String);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> SPAWN_WEIGHT_BOOSTS = BUILDER
            .comment("Multiply the spawn weight of some mobs in every biome: \"modid:mob=factor\" (or \"modid=factor\" for a whole mod).",
                    "By default the Hyrule Terrors bokoblins and red/fire mobs, whose weight (3-5) is tiny next to zombies or skeletons (100)")
            .defineListAllowEmpty("spawnWeightBoosts", List.of("hyrule_terrors:bokoblin=3", "hyrule_terrors:chuchu_red=3",
                    "hyrule_terrors:fire_keese=2"), () -> "", o -> o instanceof String);

    // Hojas de dentro de los árboles en "modo rápido" (opacas) y sin las caras que nunca se ven (client/InnerLeaves). Solo con Sodium
    public static final ModConfigSpec.BooleanValue FAST_INNER_LEAVES = BUILDER
            .comment("Leaves completely surrounded by other leaves are drawn opaque (like 'fast' leaves) and the faces hidden behind them",
                    "are skipped. Outer leaves keep their fancy look, so trees look the same but cost much less to draw. Needs Sodium")
            .define("fastInnerLeaves", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {
    }

    // ¿Está ese mob en la lista negra de apariciones?
    static boolean spawnBlacklisted(String entityId) {
        String mod = entityId.contains(":") ? entityId.substring(0, entityId.indexOf(':')) : entityId;
        for (String entry : SPAWN_BLACKLIST.get()) {
            String e = entry.trim();
            if (e.equals(entityId) || e.equals(mod) || e.equals(mod + ":*")) {
                return true;
            }
        }
        return false;
    }

    // El multiplicador de peso de un mob (1 si no tiene). Si hay uno para el mob y otro para su mod, gana el del mob
    static double spawnBoost(String entityId) {
        String mod = entityId.contains(":") ? entityId.substring(0, entityId.indexOf(':')) : entityId;
        double modFactor = 1.0;
        for (String entry : SPAWN_WEIGHT_BOOSTS.get()) {
            int eq = entry.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String key = entry.substring(0, eq).trim();
            double factor;
            try {
                factor = Double.parseDouble(entry.substring(eq + 1).trim());
            } catch (NumberFormatException ex) {
                continue;
            }
            if (factor <= 0) {
                continue;
            }
            if (key.equals(entityId)) {
                return factor;
            }
            if (key.equals(mod) || key.equals(mod + ":*")) {
                modFactor = factor;
            }
        }
        return modFactor;
    }

    // ¿Está esa estructura en la lista negra?
    static boolean blacklisted(String structureId) {
        String mod = structureId.contains(":") ? structureId.substring(0, structureId.indexOf(':')) : structureId;
        for (String entry : BLACKLIST.get()) {
            String e = entry.trim();
            if (e.equals(structureId) || e.equals(mod) || e.equals(mod + ":*")) {
                return true;
            }
        }
        return false;
    }
}
