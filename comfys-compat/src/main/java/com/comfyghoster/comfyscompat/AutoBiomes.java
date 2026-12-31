package com.comfyghoster.comfyscompat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.neoforged.neoforge.common.world.ModifiableStructureInfo;
import net.neoforged.neoforge.common.world.StructureModifier;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

// EL ARREGLO AUTOMÁTICO DE BIOMAS DE LAS ESTRUCTURAS.
//
// Por qué así: NeoForge trae los "modificadores de estructuras" (el equivalente a los de biomas): al arrancar el servidor, ANTES de crear
// los mundos y de generar ningún chunk, pasa cada estructura por los modificadores y lo que devuelven es lo que usa la generación
// (Structure.biomes() lee de ahí). Es la vía oficial: no hace falta tocar las etiquetas (eso cambiaría también otras cosas que las usan,
// como mapas de exploradores o logros) ni parchear clases de Minecraft. Lo activa el JSON data/comfyscompat/neoforge/structure_modifier/
// auto_biomes.json y va en la fase AFTER_EVERYTHING, después de los modificadores de otros mods.
//
// Qué hace con cada estructura: mira cuántos de sus biomas puede generar de verdad este mundo. Si son pocos, le añade los biomas
// EQUIVALENTES de otros mods (BiomeMatch): los que comparten las etiquetas comunes (bosque, desierto, nevado...) de los suyos o, si no
// hay etiquetas, los de clima parecido. Nunca mezcla tierra con océano, ni dimensiones.
public final class AutoBiomes implements StructureModifier {
    public static final AutoBiomes INSTANCE = new AutoBiomes();
    public static final MapCodec<AutoBiomes> CODEC = MapCodec.unit(INSTANCE);

    // Lo que se hizo en este arranque (para el informe): estructura -> biomas añadidos, y cuántos biomas posibles tenía antes
    public static final Map<String, List<String>> ADDED = new LinkedHashMap<>();
    public static final Map<String, Integer> POSSIBLE_BEFORE = new LinkedHashMap<>();

    // Datos del mundo que se calculan una vez por arranque (la primera estructura los prepara)
    private static MinecraftServer preparedFor;
    private static BiomeMatch match;

    private AutoBiomes() {
    }

    @Override
    public MapCodec<? extends StructureModifier> codec() {
        return CODEC;
    }

    @Override
    public void modify(Holder<Structure> structure, Phase phase, ModifiableStructureInfo.StructureInfo.Builder builder) {
        if (phase != Phase.AFTER_EVERYTHING || !Config.AUTO_BIOME_COMPAT.get()) {
            return;
        }
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }
        if (preparedFor != server) {
            preparedFor = server;
            ADDED.clear();
            POSSIBLE_BEFORE.clear();
            Registry<Biome> biomes = server.registryAccess().registryOrThrow(Registries.BIOME);
            match = new BiomeMatch(biomes, BiomeMatch.possibleBiomes(server));
            ComfysCompat.LOGGER.info("Comfy's Compat: revisando estructuras ({} biomas posibles en este mundo)", match.possible().size());
        }
        String id = structure.unwrapKey().map(k -> k.location().toString()).orElse(null);
        if (id == null || Config.blacklisted(id)) {
            return;
        }
        HolderSet<Biome> current = builder.getStructureSettings().getBiomes();
        List<Holder<Biome>> own = new ArrayList<>();
        current.forEach(own::add);
        if (own.isEmpty()) {
            return;
        }
        int possible = match.countPossible(own);
        if (possible >= Config.MIN_POSSIBLE_BIOMES.get()) {
            return;
        }
        List<Holder<Biome>> extra = match.equivalents(own, Config.ONLY_MODDED_BIOMES.get());
        if (extra.isEmpty()) {
            return;
        }
        Set<Holder<Biome>> union = new LinkedHashSet<>(own);
        union.addAll(extra);
        builder.getStructureSettings().setBiomes(HolderSet.direct(new ArrayList<>(union)));
        List<String> names = new ArrayList<>();
        for (Holder<Biome> b : extra) {
            names.add(BiomeMatch.name(b));
        }
        ADDED.put(id, names);
        POSSIBLE_BEFORE.put(id, possible);
        ComfysCompat.LOGGER.info("Comfy's Compat: {} (tenía {} biomas posibles) ahora también sale en {}", id, possible, names);
    }
}
