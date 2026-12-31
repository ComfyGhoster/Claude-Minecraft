package com.comfyghoster.comfyscompat;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.Set;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.MobSpawnSettingsBuilder;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

// EL ARREGLO AUTOMÁTICO DE APARICIONES DE MOBS (lo mismo que AutoBiomes hace con las estructuras, pero con los mobs).
//
// El problema: muchos mods de mobs (Alex's Mobs, Naturalist, Hyrule Terrors...) dicen "mi elefante sale en las sabanas" usando los biomas
// de Minecraft o etiquetas (#minecraft:is_savanna) que muchos biomas de mods (Terralith, Wythers, Regions Unexplored...) no tienen. Así
// esos biomas se quedan vacíos de mobs de mods.
//
// Qué hace: es un "modificador de biomas" oficial de NeoForge (lo activa data/comfyscompat/neoforge/biome_modifier/auto_spawns.json). Al
// arrancar el servidor, NeoForge pasa cada bioma por todos los modificadores; este va en la última fase (AFTER_EVERYTHING) y, para cada
// bioma de tierra que genera el mundo, mira sus biomas EQUIVALENTES (BiomeMatch.spawnSources: las mismas etiquetas o un clima parecido) y
// le copia los mobs de mods que esos tienen y él no.
//
// Un detalle importante de NeoForge: aplica TODAS las fases de todos los modificadores a un bioma antes de pasar al siguiente. Así que
// cuando se arregla un bioma, sus equivalentes puede que aún no tengan las apariciones que les ponen los otros mods (y getOriginalBiomeInfo
// solo tiene las del archivo del bioma, sin las de los mods). Por eso aquí se SIMULAN los modificadores de los otros mods sobre una copia
// de cada bioma equivalente (finalSpawns): así se ve lo que tendrá al final, sin tocarlo, y sin copiar lo que este mismo arreglo añade
// (nada de copias en cadena).
//
// Para no llenar el mundo de mobs: no cambia el límite de mobs (mob cap) de Minecraft, solo QUÉ mobs pueden salir; como mucho
// maxAddedMobsPerCategory mobs nuevos por categoría y bioma, y el peso añadido se recorta para no pasar de maxAddedWeightRatio veces el que
// ya había. También aplica los multiplicadores de peso de spawnWeightBoosts (los bokoblins de Hyrule Terrors, por defecto).
public final class AutoSpawns implements BiomeModifier {
    public static final AutoSpawns INSTANCE = new AutoSpawns();
    public static final MapCodec<AutoSpawns> CODEC = MapCodec.unit(INSTANCE);

    // Las categorías que se copian en los biomas de tierra (las de agua y cuevas tienen sus propios biomas)
    static final MobCategory[] CATEGORIES = { MobCategory.MONSTER, MobCategory.CREATURE, MobCategory.AMBIENT };

    // Lo que se añadió a un bioma (para el informe)
    public record Added(MobCategory category, String entity, int weight, int min, int max, int sources, int ofSources) {
    }

    // Lo que se hizo con cada bioma en este arranque (para el informe MobReport)
    public static final class BiomeLog {
        public final String id;
        public final List<String> sources = new ArrayList<>();
        public final List<Added> added = new ArrayList<>();
        public final List<String> boosted = new ArrayList<>();
        // Por categoría: {entradas, entradas de mods, peso total} ANTES del arreglo
        public final Map<MobCategory, int[]> before = new EnumMap<>(MobCategory.class);

        BiomeLog(String id) {
            this.id = id;
        }
    }

    public static final Map<String, BiomeLog> LOG = new LinkedHashMap<>();

    // Datos de este arranque (el primer bioma los prepara)
    private static MinecraftServer preparedFor;
    private static BiomeMatch match;
    private static List<BiomeModifier> others;
    private static final Map<Holder<Biome>, MobSpawnSettings> SIMULATED = new HashMap<>();
    private static final Set<String> FAILED = new HashSet<>();

    private AutoSpawns() {
    }

    @Override
    public MapCodec<? extends BiomeModifier> codec() {
        return CODEC;
    }

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase != Phase.AFTER_EVERYTHING) {
            return;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        if (preparedFor != server) {
            prepare(server);
        }
        if (!match.possible().containsKey(biome)) {
            return; // (un bioma que este mundo no genera: da igual qué mobs tenga)
        }
        String id = BiomeMatch.name(biome);
        MobSpawnSettingsBuilder spawns = builder.getMobSpawnSettings();
        BiomeLog log = new BiomeLog(id);
        for (MobCategory cat : CATEGORIES) {
            log.before.put(cat, stats(spawns.getSpawner(cat), cat));
        }
        LOG.put(id, log);
        try {
            if (Config.AUTO_SPAWNS.get() && BiomeMatch.kindOf(biome) == BiomeMatch.Kind.LAND
                    && match.possible().get(biome) != BiomeMatch.Dim.OTHER) {
                addFromEquivalents(biome, spawns, log);
            }
            applyBoosts(spawns, log);
        } catch (RuntimeException e) {
            ComfysCompat.LOGGER.error("Comfy's Compat: fallo al revisar los mobs de {}", id, e);
        }
    }

    private static void prepare(MinecraftServer server) {
        preparedFor = server;
        LOG.clear();
        SIMULATED.clear();
        FAILED.clear();
        match = new BiomeMatch(server.registryAccess().registryOrThrow(Registries.BIOME), BiomeMatch.possibleBiomes(server));
        // Los modificadores de los demás (en el mismo orden en que NeoForge los aplica), sin este
        others = server.registryAccess().registryOrThrow(NeoForgeRegistries.Keys.BIOME_MODIFIERS).holders().map(Holder::value)
                .filter(m -> !(m instanceof AutoSpawns)).map(m -> (BiomeModifier) m).toList();
        ComfysCompat.LOGGER.info("Comfy's Compat: revisando los mobs de los biomas ({} biomas posibles, {} modificadores de otros mods)",
                match.possible().size(), others.size());
    }

    // Las apariciones que tendrá ese bioma cuando los otros mods acaben con él (simulando sus modificadores sobre una copia)
    private static MobSpawnSettings finalSpawns(Holder<Biome> biome) {
        MobSpawnSettings cached = SIMULATED.get(biome);
        if (cached != null) {
            return cached;
        }
        ModifiableBiomeInfo.BiomeInfo.Builder copy = ModifiableBiomeInfo.BiomeInfo.Builder
                .copyOf(biome.value().modifiableBiomeInfo().getOriginalBiomeInfo());
        for (Phase phase : Phase.values()) {
            for (BiomeModifier m : others) {
                try {
                    m.modify(biome, phase, copy);
                } catch (Throwable t) {
                    // (si el modificador de algún mod falla en la simulación, se ignora: solo afecta a lo que se copia)
                    if (FAILED.add(m.getClass().getName())) {
                        ComfysCompat.LOGGER.warn("Comfy's Compat: el modificador {} falló al simularlo ({}); se ignora",
                                m.getClass().getName(), t.toString());
                    }
                }
            }
        }
        MobSpawnSettings result = copy.getMobSpawnSettings().build();
        SIMULATED.put(biome, result);
        return result;
    }

    // Un mob candidato a copiarse: en cuántos biomas fuente está y con qué peso medio
    private static final class Candidate {
        final EntityType<?> type;
        int count;
        int weightSum;
        int min = Integer.MAX_VALUE;
        int max;
        MobSpawnSettings.MobSpawnCost cost;

        Candidate(EntityType<?> type) {
            this.type = type;
        }
    }

    private static void addFromEquivalents(Holder<Biome> biome, MobSpawnSettingsBuilder spawns, BiomeLog log) {
        // Los biomas de champiñones son especiales (sin monstruos, solo champiñacas): no se tocan
        if (BiomeMatch.has(biome, "c:is_mushroom") || BiomeMatch.has(biome, "minecraft:mushroom_fields")
                || "minecraft:mushroom_fields".equals(BiomeMatch.name(biome))) {
            return;
        }
        List<Holder<Biome>> sources = match.spawnSources(biome, 4);
        if (sources.isEmpty()) {
            return;
        }
        // ¿Es un bioma "sin monstruos" a propósito? (la etiqueta c:no_default_monsters, o que no tenga ningún monstruo de Minecraft):
        // entonces no se le añaden monstruos, solo animales y ambiente
        boolean vanillaMonsters = false;
        for (MobSpawnSettings.SpawnerData d : spawns.getSpawner(MobCategory.MONSTER)) {
            if ("minecraft".equals(BuiltInRegistries.ENTITY_TYPE.getKey(d.type).getNamespace())) {
                vanillaMonsters = true;
                break;
            }
        }
        boolean noMonsters = BiomeMatch.has(biome, "c:no_default_monsters") || !vanillaMonsters;
        for (Holder<Biome> s : sources) {
            log.sources.add(BiomeMatch.name(s));
        }
        // Los mobs que el bioma ya tiene (en cualquier categoría): nunca se duplican
        Set<EntityType<?>> present = new HashSet<>();
        for (MobCategory cat : MobCategory.values()) {
            for (MobSpawnSettings.SpawnerData d : spawns.getSpawner(cat)) {
                present.add(d.type);
            }
        }
        boolean onlyModded = Config.ONLY_MODDED_MOBS.get();
        int maxAdd = Config.MAX_ADDED_PER_CATEGORY.get();
        double minShare = Config.MIN_SOURCE_SHARE.get();
        double ratio = Config.MAX_ADDED_WEIGHT_RATIO.get();
        for (MobCategory cat : CATEGORIES) {
            if (cat == MobCategory.MONSTER && noMonsters) {
                continue;
            }
            Map<EntityType<?>, Candidate> found = new LinkedHashMap<>();
            for (Holder<Biome> src : sources) {
                MobSpawnSettings ss = finalSpawns(src);
                Set<EntityType<?>> seenHere = new HashSet<>();
                for (MobSpawnSettings.SpawnerData d : ss.getMobs(cat).unwrap()) {
                    int w = d.getWeight().asInt();
                    // (las entradas mal puestas, de otra categoría que la del mob, se ignoran; igual que las de peso 0)
                    if (w <= 0 || d.type.getCategory() != cat || present.contains(d.type) || !seenHere.add(d.type)) {
                        continue;
                    }
                    String eid = BuiltInRegistries.ENTITY_TYPE.getKey(d.type).toString();
                    if ((onlyModded && eid.startsWith("minecraft:")) || Config.spawnBlacklisted(eid) || modBlacklisted(biome, eid)) {
                        continue;
                    }
                    Candidate c = found.computeIfAbsent(d.type, Candidate::new);
                    c.count++;
                    c.weightSum += w;
                    c.min = Math.min(c.min, d.minCount);
                    c.max = Math.max(c.max, d.maxCount);
                    if (c.cost == null && ss.getMobSpawnCost(d.type) != null) {
                        c.cost = ss.getMobSpawnCost(d.type);
                    }
                }
            }
            // Los que salen en suficientes biomas equivalentes, primero los más comunes
            List<Candidate> chosen = new ArrayList<>();
            for (Candidate c : found.values()) {
                // (y siempre en al menos 2: lo que solo tiene un bioma puede ser una rareza de ese bioma)
                if (c.count >= Math.max(2, Math.ceil(sources.size() * minShare - 1e-6))) {
                    chosen.add(c);
                }
            }
            chosen.sort((a, b) -> a.count != b.count ? b.count - a.count : (b.weightSum / b.count) - (a.weightSum / a.count));
            if (chosen.size() > maxAdd) {
                chosen = chosen.subList(0, maxAdd);
            }
            if (chosen.isEmpty()) {
                continue;
            }
            // El peso de cada uno: su peso medio en los equivalentes. Si en total pasan del límite, se recortan todos por igual
            int existing = 0;
            for (MobSpawnSettings.SpawnerData d : spawns.getSpawner(cat)) {
                existing += d.getWeight().asInt();
            }
            int addedSum = 0;
            for (Candidate c : chosen) {
                addedSum += Math.max(1, Math.round((float) c.weightSum / c.count));
            }
            double scale = 1.0;
            if (existing > 0 && addedSum > existing * ratio) {
                scale = existing * ratio / addedSum;
            }
            for (Candidate c : chosen) {
                int weight = Math.max(1, (int) Math.round(Math.max(1, Math.round((float) c.weightSum / c.count)) * scale));
                int min = Math.max(1, c.min);
                int max = Math.max(min, c.max);
                spawns.addSpawn(cat, new MobSpawnSettings.SpawnerData(c.type, weight, min, max));
                present.add(c.type);
                if (c.cost != null && spawns.getCost(c.type) == null) {
                    spawns.addMobCharge(c.type, c.cost.charge(), c.cost.energyBudget());
                }
                log.added.add(new Added(cat, BuiltInRegistries.ENTITY_TYPE.getKey(c.type).toString(), weight, min, max, c.count,
                        sources.size()));
            }
        }
    }

    // Algunos mods tienen su propia lista negra de biomas por mob como etiqueta (Naturalist: naturalist:blacklist/blacklist_deer): si el
    // bioma está en ella, ese mob no se le añade
    private static boolean modBlacklisted(Holder<Biome> biome, String entityId) {
        int c = entityId.indexOf(':');
        return BiomeMatch.has(biome, entityId.substring(0, c) + ":blacklist/blacklist_" + entityId.substring(c + 1));
    }

    // Los multiplicadores de peso (spawnWeightBoosts): se aplican a las entradas que ya tiene el bioma (también las recién copiadas)
    private static void applyBoosts(MobSpawnSettingsBuilder spawns, BiomeLog log) {
        if (Config.SPAWN_WEIGHT_BOOSTS.get().isEmpty()) {
            return;
        }
        for (MobCategory cat : MobCategory.values()) {
            ListIterator<MobSpawnSettings.SpawnerData> it = spawns.getSpawner(cat).listIterator();
            while (it.hasNext()) {
                MobSpawnSettings.SpawnerData d = it.next();
                String eid = BuiltInRegistries.ENTITY_TYPE.getKey(d.type).toString();
                double f = Config.spawnBoost(eid);
                if (f == 1.0) {
                    continue;
                }
                int w = d.getWeight().asInt();
                int nw = Math.max(1, (int) Math.round(w * f));
                if (nw != w) {
                    it.set(new MobSpawnSettings.SpawnerData(d.type, nw, d.minCount, d.maxCount));
                    log.boosted.add(eid + " " + w + "→" + nw);
                }
            }
        }
    }

    // {entradas, entradas de mods, peso total} de una lista de apariciones
    static int[] stats(Iterable<MobSpawnSettings.SpawnerData> list, MobCategory cat) {
        int[] out = new int[3];
        for (MobSpawnSettings.SpawnerData d : list) {
            out[0]++;
            if (!"minecraft".equals(BuiltInRegistries.ENTITY_TYPE.getKey(d.type).getNamespace())) {
                out[1]++;
            }
            out[2] += d.getWeight().asInt();
        }
        return out;
    }
}
