package com.comfyghoster.comfyscompat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.dimension.LevelStem;

// QUÉ BIOMAS SE PARECEN. Lo usan el arreglo automático (AutoBiomes) y el informe (StructureReport).
//  - "posibles": los biomas que este mundo puede generar de verdad (los de la fuente de biomas de cada dimensión, más los que están en
//    las etiquetas de dimensión: TerraBlender mete los suyos en la fuente un poco más tarde, al crear el mundo)
//  - "equivalentes" de un grupo de biomas: los de otros mods que comparten sus etiquetas comunes (c:is_forest, c:is_desert...), del mismo
//    TIPO (tierra, océano, río, playa, cueva) y de la misma DIMENSIÓN, y con una temperatura no muy distinta. Si el grupo no tiene
//    etiquetas que lo describan, se compara solo el clima (temperatura y lluvia)
public final class BiomeMatch {
    // Etiquetas que DESCRIBEN un bioma (las de temperatura o humedad sueltas son demasiado generales para decidir)
    private static final String[] DESCRIPTIVE = { "c:is_forest", "c:is_birch_forest", "c:is_dark_forest", "c:is_flower_forest",
            "c:is_coniferous_tree", "c:is_taiga", "c:is_jungle", "c:is_savanna", "c:is_desert", "c:is_badlands", "c:is_plains",
            "c:is_snowy_plains", "c:is_snowy", "c:is_icy", "c:is_mountain", "c:is_mountain_peak", "c:is_mountain_slope", "c:is_hill",
            "c:is_plateau", "c:is_swamp", "c:is_mushroom", "c:is_dead", "c:is_spooky", "c:is_lush", "c:is_magical", "c:is_wasteland",
            "c:is_floral", "c:is_stony_shores", "c:is_aquatic_icy", "minecraft:is_forest", "minecraft:is_taiga", "minecraft:is_jungle",
            "minecraft:is_savanna", "minecraft:is_badlands", "minecraft:is_mountain", "minecraft:is_hill" };

    public enum Kind {
        LAND, OCEAN, RIVER, BEACH, CAVE
    }

    public enum Dim {
        OVERWORLD, NETHER, END, OTHER
    }

    private final Registry<Biome> registry;
    private final Map<Holder<Biome>, Dim> possible;

    BiomeMatch(Registry<Biome> registry, Map<Holder<Biome>, Dim> possible) {
        this.registry = registry;
        this.possible = possible;
    }

    public Map<Holder<Biome>, Dim> possible() {
        return possible;
    }

    // Los biomas que este mundo puede generar, con su dimensión
    public static Map<Holder<Biome>, Dim> possibleBiomes(MinecraftServer server) {
        Map<Holder<Biome>, Dim> out = new HashMap<>();
        Registry<LevelStem> stems = server.registryAccess().registryOrThrow(Registries.LEVEL_STEM);
        for (var entry : stems.entrySet()) {
            Dim dim = dimOf(entry.getKey().location());
            for (Holder<Biome> b : entry.getValue().generator().getBiomeSource().possibleBiomes()) {
                out.putIfAbsent(b, dim);
            }
        }
        Registry<Biome> biomes = server.registryAccess().registryOrThrow(Registries.BIOME);
        biomes.holders().forEach(h -> {
            if (!out.containsKey(h)) {
                if (has(h, "c:is_overworld") || has(h, "minecraft:is_overworld")) {
                    out.put(h, Dim.OVERWORLD);
                } else if (has(h, "c:is_nether") || has(h, "minecraft:is_nether")) {
                    out.put(h, Dim.NETHER);
                } else if (has(h, "c:is_end") || has(h, "minecraft:is_end")) {
                    out.put(h, Dim.END);
                }
            }
        });
        return out;
    }

    private static Dim dimOf(ResourceLocation stem) {
        return switch (stem.toString()) {
            case "minecraft:overworld" -> Dim.OVERWORLD;
            case "minecraft:the_nether" -> Dim.NETHER;
            case "minecraft:the_end" -> Dim.END;
            default -> Dim.OTHER;
        };
    }

    public int countPossible(List<Holder<Biome>> own) {
        int n = 0;
        for (Holder<Biome> b : own) {
            if (possible.containsKey(b)) {
                n++;
            }
        }
        return n;
    }

    static boolean has(Holder<Biome> biome, String tag) {
        return biome.is(TagKey.create(Registries.BIOME, ResourceLocation.parse(tag)));
    }

    static Kind kindOf(Holder<Biome> b) {
        if (has(b, "c:is_underground") || has(b, "c:is_cave") || has(b, "minecraft:is_deep_dark")) {
            return Kind.CAVE;
        }
        if (has(b, "minecraft:is_ocean") || has(b, "c:is_ocean") || has(b, "minecraft:is_deep_ocean") || has(b, "c:is_deep_ocean")) {
            return Kind.OCEAN;
        }
        if (has(b, "minecraft:is_river") || has(b, "c:is_river")) {
            return Kind.RIVER;
        }
        if (has(b, "minecraft:is_beach") || has(b, "c:is_beach")) {
            return Kind.BEACH;
        }
        return Kind.LAND;
    }

    private Dim dimOfBiome(Holder<Biome> b) {
        Dim d = possible.get(b);
        if (d != null) {
            return d;
        }
        if (has(b, "minecraft:is_nether") || has(b, "c:is_nether")) {
            return Dim.NETHER;
        }
        if (has(b, "minecraft:is_end") || has(b, "c:is_end")) {
            return Dim.END;
        }
        return Dim.OVERWORLD;
    }

    private static <T> T majority(List<T> values) {
        Map<T, Integer> count = new HashMap<>();
        T best = null;
        int bestN = 0;
        for (T v : values) {
            int n = count.merge(v, 1, Integer::sum);
            if (n > bestN) {
                bestN = n;
                best = v;
            }
        }
        return best;
    }

    // Las etiquetas que describen al grupo: las que tiene al menos el 40 % de sus biomas
    public static List<String> signature(List<Holder<Biome>> own) {
        List<String> out = new ArrayList<>();
        for (String tag : DESCRIPTIVE) {
            int n = 0;
            for (Holder<Biome> b : own) {
                if (has(b, tag)) {
                    n++;
                }
            }
            if (n > 0 && n >= Math.ceil(own.size() * 0.4)) {
                out.add(tag);
            }
        }
        return out;
    }

    private static float downfall(Holder<Biome> b) {
        try {
            return b.value().getModifiedClimateSettings().downfall();
        } catch (RuntimeException e) {
            return 0.5f;
        }
    }

    // Los biomas equivalentes que este mundo puede generar y que el grupo aún no tiene
    public List<Holder<Biome>> equivalents(List<Holder<Biome>> own, boolean onlyModded) {
        Kind kind = majority(own.stream().map(BiomeMatch::kindOf).toList());
        Dim dim = majority(own.stream().map(this::dimOfBiome).toList());
        List<String> sig = signature(own);
        float temp = 0.0f;
        float rain = 0.0f;
        for (Holder<Biome> b : own) {
            temp += b.value().getBaseTemperature();
            rain += downfall(b);
        }
        temp /= own.size();
        rain /= own.size();
        // (las de cueva no se tocan: sus biomas son muy concretos, como la Oscuridad Profunda de la ciudad antigua)
        if (kind == Kind.CAVE) {
            return List.of();
        }
        Set<Holder<Biome>> mine = new LinkedHashSet<>(own);
        List<Holder<Biome>> out = new ArrayList<>();
        // Con etiquetas: valen los biomas que comparten MÁS etiquetas del grupo (un "bosque de abedules" pide abedules, no cualquier
        // bosque). Primero se buscan todos con su puntuación y luego se quedan los de la puntuación más alta
        Map<Holder<Biome>, Integer> scored = new java.util.LinkedHashMap<>();
        for (var entry : possible.entrySet()) {
            Holder<Biome> cand = entry.getKey();
            if (mine.contains(cand) || entry.getValue() != dim || kindOf(cand) != kind) {
                continue;
            }
            String ns = cand.unwrapKey().map(k -> k.location().getNamespace()).orElse("minecraft");
            if (onlyModded && "minecraft".equals(ns)) {
                continue;
            }
            float ct = cand.value().getBaseTemperature();
            boolean ok;
            if (!sig.isEmpty()) {
                int score = 0;
                for (String tag : sig) {
                    if (has(cand, tag)) {
                        score++;
                    }
                }
                // (y que no sea de un clima distinto: un "bosque" nevado no vale para una estructura de bosque templado)
                if (score > 0 && Math.abs(ct - temp) <= 0.5f) {
                    scored.put(cand, score);
                }
                continue;
            } else {
                // Sin etiquetas que lo describan: solo por clima, y solo con biomas que tampoco tengan esas etiquetas (si un bioma dice
                // que es un desierto, no es el sitio de una estructura que no pide desiertos)
                ok = Math.abs(ct - temp) <= 0.35f && Math.abs(downfall(cand) - rain) <= 0.35f && signature(List.of(cand)).isEmpty();
            }
            if (ok) {
                out.add(cand);
            }
        }
        int best = 0;
        for (int s : scored.values()) {
            best = Math.max(best, s);
        }
        for (var e : scored.entrySet()) {
            // (y que comparta al menos la mitad de las etiquetas: con una sola de tres, un bosque oscuro acabaría en la tundra)
            if (e.getValue() == best && best >= Math.ceil(sig.size() / 2.0)) {
                out.add(e.getKey());
            }
        }
        out.sort((a, b) -> name(a).compareTo(name(b)));
        return out;
    }

    // LOS BIOMAS "FUENTE" DE APARICIONES DE MOBS (los usa AutoSpawns): los que más se parecen a este bioma, buscados en TODO el registro
    // (no solo en los que genera el mundo: los biomas de Minecraft son justo donde los mods de mobs ponen sus apariciones, aunque un mod
    // de biomas los haya sustituido). Mismas reglas: mismo tipo (tierra, océano...), misma dimensión y temperatura parecida.
    //  - con etiquetas que lo describen: los que comparten más etiquetas (al menos la mitad)
    //  - sin etiquetas: los de clima más parecido (como mucho "maxByClimate", para no copiar de cualquier sitio)
    public List<Holder<Biome>> spawnSources(Holder<Biome> target, int maxByClimate) {
        Kind kind = kindOf(target);
        Dim dim = possible.get(target);
        if (dim == null || kind == Kind.CAVE) {
            return List.of();
        }
        List<String> sig = signature(List.of(target));
        float temp = target.value().getBaseTemperature();
        float rain = downfall(target);
        Map<Holder<Biome>, Integer> scored = new java.util.LinkedHashMap<>();
        Map<Holder<Biome>, Float> byClimate = new java.util.LinkedHashMap<>();
        registry.holders().forEach(cand -> {
            if (cand.equals(target) || kindOf(cand) != kind || explicitDim(cand) != dim) {
                return;
            }
            float ct = cand.value().getBaseTemperature();
            if (!sig.isEmpty()) {
                int score = 0;
                for (String tag : sig) {
                    if (has(cand, tag)) {
                        score++;
                    }
                }
                if (score > 0 && Math.abs(ct - temp) <= 0.5f) {
                    scored.put(cand, score);
                }
            } else {
                float dt = Math.abs(ct - temp);
                float dr = Math.abs(downfall(cand) - rain);
                if (dt <= 0.25f && dr <= 0.25f) {
                    byClimate.put(cand, dt + dr);
                }
            }
        });
        List<Holder<Biome>> out = new ArrayList<>();
        if (!sig.isEmpty()) {
            int best = 0;
            for (int s : scored.values()) {
                best = Math.max(best, s);
            }
            // (aquí se aceptan también los de una etiqueta menos que el mejor: para copiar mobs hacen falta varios equivalentes, y
            // una "ladera de sabana" sigue siendo una sabana aunque las sabanas normales no sean laderas)
            int need = Math.max((int) Math.ceil(sig.size() / 2.0), best - 1);
            for (var e : scored.entrySet()) {
                if (e.getValue() >= need && need > 0) {
                    out.add(e.getKey());
                }
            }
        } else {
            byClimate.entrySet().stream().sorted(Map.Entry.comparingByValue()).limit(maxByClimate).forEach(e -> out.add(e.getKey()));
        }
        out.sort((a, b) -> name(a).compareTo(name(b)));
        return out;
    }

    // La dimensión de un bioma, solo si se sabe con seguridad: porque el mundo lo genera, o por sus etiquetas de dimensión. Si no se
    // sabe, devuelve null (y ese bioma no sirve de fuente: podría ser de otra dimensión de un mod, como el Aether)
    private Dim explicitDim(Holder<Biome> b) {
        Dim d = possible.get(b);
        if (d != null) {
            return d;
        }
        if (has(b, "minecraft:is_overworld") || has(b, "c:is_overworld")) {
            return Dim.OVERWORLD;
        }
        if (has(b, "minecraft:is_nether") || has(b, "c:is_nether")) {
            return Dim.NETHER;
        }
        if (has(b, "minecraft:is_end") || has(b, "c:is_end")) {
            return Dim.END;
        }
        return null;
    }

    public static String name(Holder<Biome> b) {
        return b.unwrapKey().map(k -> k.location().toString()).orElse("?");
    }

    Registry<Biome> registry() {
        return registry;
    }
}
