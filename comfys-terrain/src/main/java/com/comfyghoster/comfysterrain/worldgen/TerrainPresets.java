package com.comfyghoster.comfysterrain.worldgen;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import com.comfyghoster.comfysterrain.ComfysTerrain;
import com.comfyghoster.comfysterrain.worldgen.TerrainSettings.Param;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;

// Los preajustes: los que trae el mod y los que guarda el jugador (archivos JSON en <instancia>/comfysterrain/presets/).
// Un preajuste guardado es así: {"name": "Mi mundo", "settings": {"continent_size": 1.4, ...}}
public final class TerrainPresets {
    public record Preset(String name, boolean builtIn, TerrainSettings settings) {
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private TerrainPresets() {
    }

    // Los de serie (el nombre es una clave de traducción)
    public static List<Preset> builtIn() {
        List<Preset> list = new ArrayList<>();
        list.add(new Preset("comfysterrain.preset.standard", true, TerrainSettings.DEFAULT));
        list.add(new Preset("comfysterrain.preset.large_continents", true, TerrainSettings.of(
                Param.CONTINENT_SIZE, 2.2, Param.OCEAN_PERCENT, 0.35, Param.ISLANDS, 0.15, Param.RANGE_SIZE, 1.5,
                Param.INLAND_HEIGHT, 28, Param.RIVER_AMOUNT, 0.6, Param.BIOME_SIZE, 1.6)));
        list.add(new Preset("comfysterrain.preset.archipelago", true, TerrainSettings.of(
                Param.CONTINENT_SIZE, 0.45, Param.OCEAN_PERCENT, 0.74, Param.ISLANDS, 0.95, Param.COAST_ROUGHNESS, 0.8,
                Param.SHELF_WIDTH, 0.8, Param.MOUNTAIN_HEIGHT, 120, Param.RANGE_FREQUENCY, 0.35, Param.INLAND_HEIGHT, 12,
                Param.BEACH_WIDTH, 0.8, Param.RIVER_AMOUNT, 0.35)));
        list.add(new Preset("comfysterrain.preset.extreme_mountains", true, TerrainSettings.of(
                Param.MOUNTAIN_HEIGHT, 232, Param.RANGE_FREQUENCY, 0.88, Param.RUGGEDNESS, 0.9, Param.EROSION, 0.75,
                Param.PLATEAUS, 0.55, Param.HILLS, 0.85, Param.INLAND_HEIGHT, 38, Param.CLIFFS, 0.7, Param.OCEAN_PERCENT, 0.35,
                Param.RIVER_SLOPE, 0.55, Param.VALLEY_WIDTH, 0.8)));
        list.add(new Preset("comfysterrain.preset.plains", true, TerrainSettings.of(
                Param.MOUNTAIN_HEIGHT, 75, Param.RANGE_FREQUENCY, 0.12, Param.HILLS, 0.22, Param.PLATEAUS, 0.08,
                Param.INLAND_HEIGHT, 8, Param.CLIFFS, 0.1, Param.RIVER_AMOUNT, 0.65, Param.RIVER_SLOPE, 0.1,
                Param.LAKES, 0.7, Param.SWAMPS, 0.7, Param.OCEAN_PERCENT, 0.38)));
        return list;
    }

    public static Path folder(Path gameDir) {
        return gameDir.resolve(ComfysTerrain.MODID).resolve("presets");
    }

    // Los del jugador, leídos de la carpeta
    public static List<Preset> user(Path gameDir) {
        List<Preset> list = new ArrayList<>();
        Path dir = folder(gameDir);
        if (!Files.isDirectory(dir)) {
            return list;
        }
        try (Stream<Path> files = Files.list(dir)) {
            files.filter(p -> p.toString().endsWith(".json")).sorted().forEach(p -> {
                try (Reader r = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
                    JsonObject o = JsonParser.parseReader(r).getAsJsonObject();
                    String name = o.has("name") ? o.get("name").getAsString() : p.getFileName().toString().replace(".json", "");
                    TerrainSettings s = TerrainSettings.CODEC.parse(JsonOps.INSTANCE, o.get("settings")).result().orElse(TerrainSettings.DEFAULT);
                    list.add(new Preset(name, false, s));
                } catch (Exception e) {
                    ComfysTerrain.LOGGER.warn("Comfy's Terrain: no se pudo leer el preajuste {}: {}", p, e.toString());
                }
            });
        } catch (IOException e) {
            ComfysTerrain.LOGGER.warn("Comfy's Terrain: no se pudo leer la carpeta de preajustes: {}", e.toString());
        }
        return list;
    }

    // Guarda (o sobrescribe) un preajuste del jugador; devuelve el archivo
    public static Path save(Path gameDir, String name, TerrainSettings s) throws IOException {
        Path dir = folder(gameDir);
        Files.createDirectories(dir);
        String file = name.trim().replaceAll("[^\\p{L}\\p{N} _-]", "").replace(' ', '_');
        if (file.isEmpty()) {
            file = "preajuste";
        }
        Path p = dir.resolve(file + ".json");
        JsonObject o = new JsonObject();
        o.addProperty("name", name.trim());
        JsonElement settings = TerrainSettings.CODEC.encodeStart(JsonOps.INSTANCE, s).getOrThrow();
        o.add("settings", settings);
        try (Writer w = Files.newBufferedWriter(p, StandardCharsets.UTF_8)) {
            GSON.toJson(o, w);
        }
        return p;
    }
}
