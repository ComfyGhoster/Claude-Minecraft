package com.comfyghoster.comfysterrain.worldgen;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import com.mojang.serialization.Codec;

// Todo lo que el jugador puede elegir del terreno, como una lista de números (uno por deslizador). Es INMUTABLE (un "record" de
// solo lectura): para cambiar algo se crea uno nuevo con with(...). Así se puede compartir entre hilos sin miedo.
// Se guarda dentro del mundo (en level.dat, junto al generador) como un mapa "nombre": valor; si falta un valor (por ejemplo,
// en mundos creados con una versión anterior del mod) se usa el de por defecto, y los nombres desconocidos se ignoran.
public final class TerrainSettings {
    // Las pestañas del editor
    public enum Tab {
        CONTINENTS, MOUNTAINS, RIVERS, BIOMES, CAVES, FORMATIONS
    }

    // Cada deslizador: su nombre interno (el que se guarda), la pestaña, mínimo, máximo, valor por defecto y cómo se muestra
    public enum Param {
        // --- Continentes y océanos ---
        CONTINENT_SIZE("continent_size", Tab.CONTINENTS, 0.3, 3.0, 1.0, Format.TIMES),
        OCEAN_PERCENT("ocean_percent", Tab.CONTINENTS, 0.10, 0.85, 0.45, Format.PERCENT),
        ISLANDS("islands", Tab.CONTINENTS, 0.0, 1.0, 0.35, Format.PERCENT),
        COAST_ROUGHNESS("coast_roughness", Tab.CONTINENTS, 0.0, 1.0, 0.5, Format.PERCENT),
        SHELF_WIDTH("shelf_width", Tab.CONTINENTS, 0.0, 1.0, 0.5, Format.PERCENT),
        OCEAN_DEPTH("ocean_depth", Tab.CONTINENTS, 0.3, 1.6, 1.0, Format.TIMES),
        BEACH_WIDTH("beach_width", Tab.CONTINENTS, 0.0, 1.0, 0.5, Format.PERCENT),
        CLIFFS("cliffs", Tab.CONTINENTS, 0.0, 1.0, 0.35, Format.PERCENT),
        // --- Montañas y relieve ---
        MOUNTAIN_HEIGHT("mountain_height", Tab.MOUNTAINS, 60.0, 235.0, 165.0, Format.BLOCKS),
        RANGE_FREQUENCY("range_frequency", Tab.MOUNTAINS, 0.0, 1.0, 0.5, Format.PERCENT),
        RANGE_SIZE("range_size", Tab.MOUNTAINS, 0.5, 2.0, 1.0, Format.TIMES),
        RUGGEDNESS("ruggedness", Tab.MOUNTAINS, 0.0, 1.0, 0.6, Format.PERCENT),
        EROSION("erosion", Tab.MOUNTAINS, 0.0, 1.0, 0.6, Format.PERCENT),
        PLATEAUS("plateaus", Tab.MOUNTAINS, 0.0, 1.0, 0.35, Format.PERCENT),
        TERRACES("terraces", Tab.MOUNTAINS, 0.0, 1.0, 0.35, Format.PERCENT),
        HILLS("hills", Tab.MOUNTAINS, 0.0, 1.0, 0.5, Format.PERCENT),
        INLAND_HEIGHT("inland_height", Tab.MOUNTAINS, 0.0, 60.0, 20.0, Format.BLOCKS),
        ROUGHNESS("roughness", Tab.MOUNTAINS, 0.0, 2.0, 1.0, Format.TIMES),
        // --- Ríos y lagos ---
        RIVER_AMOUNT("river_amount", Tab.RIVERS, 0.0, 1.0, 0.5, Format.PERCENT),
        RIVER_WIDTH("river_width", Tab.RIVERS, 0.5, 2.5, 1.0, Format.TIMES),
        RIVER_DEPTH("river_depth", Tab.RIVERS, 0.5, 2.0, 1.0, Format.TIMES),
        RIVER_SLOPE("river_slope", Tab.RIVERS, 0.0, 1.0, 0.35, Format.PERCENT),
        VALLEY_WIDTH("valley_width", Tab.RIVERS, 0.4, 2.0, 1.0, Format.TIMES),
        MEANDERS("meanders", Tab.RIVERS, 0.0, 1.0, 0.5, Format.PERCENT),
        LAKES("lakes", Tab.RIVERS, 0.0, 1.0, 0.5, Format.PERCENT),
        // --- Biomas ---
        BIOME_SIZE("biome_size", Tab.BIOMES, 0.25, 4.0, 1.0, Format.TIMES),
        TEMPERATURE("temperature", Tab.BIOMES, -0.5, 0.5, 0.0, Format.SIGNED),
        HUMIDITY("humidity", Tab.BIOMES, -0.5, 0.5, 0.0, Format.SIGNED),
        SWAMPS("swamps", Tab.BIOMES, 0.0, 1.0, 0.5, Format.PERCENT),
        // --- Cuevas ---
        CAVES("caves", Tab.CAVES, 0.0, 2.0, 1.0, Format.TIMES),
        CHEESE("cheese", Tab.CAVES, 0.0, 2.0, 1.0, Format.TIMES),
        SPAGHETTI("spaghetti", Tab.CAVES, 0.0, 2.0, 1.0, Format.TIMES),
        NOODLES("noodles", Tab.CAVES, 0.0, 2.0, 1.0, Format.TIMES),
        CAVERNS("caverns", Tab.CAVES, 0.0, 2.0, 1.0, Format.TIMES),
        ENTRANCES("entrances", Tab.CAVES, 0.0, 2.0, 1.0, Format.TIMES),

        PONDS("ponds", Tab.FORMATIONS, 0.0, 2.0, 1.0, Format.TIMES),
        BIG_PONDS("big_ponds", Tab.FORMATIONS, 0.0, 1.0, 0.4, Format.PERCENT),
        POND_TREES("pond_trees", Tab.FORMATIONS, 0.0, 1.0, 0.5, Format.PERCENT),
        CRATERS("craters", Tab.FORMATIONS, 0.0, 2.0, 1.0, Format.TIMES),
        CRATER_SIZE("crater_size", Tab.FORMATIONS, 0.5, 2.0, 1.0, Format.TIMES),
        LAVA_POOLS("lava_pools", Tab.FORMATIONS, 0.0, 2.0, 1.0, Format.TIMES),
        VOLCANOES("volcanoes", Tab.FORMATIONS, 0.0, 2.0, 1.0, Format.TIMES),
        VOLCANIC_ISLANDS("volcanic_islands", Tab.FORMATIONS, 0.0, 2.0, 1.0, Format.TIMES),
        LAVA_VALLEYS("lava_valleys", Tab.FORMATIONS, 0.0, 2.0, 1.0, Format.TIMES),
        SINKHOLES("sinkholes", Tab.FORMATIONS, 0.0, 2.0, 1.0, Format.TIMES),
        ROCKS("rocks", Tab.FORMATIONS, 0.0, 2.0, 1.0, Format.TIMES),
        LONE_PEAKS("lone_peaks", Tab.FORMATIONS, 0.0, 2.0, 1.0, Format.TIMES);

        public final String id;
        public final Tab tab;
        public final double min;
        public final double max;
        public final double def;
        public final Format format;

        Param(String id, Tab tab, double min, double max, double def, Format format) {
            this.id = id;
            this.tab = tab;
            this.min = min;
            this.max = max;
            this.def = def;
            this.format = format;
        }

        public String langKey() {
            return "comfysterrain.param." + id;
        }

        public String helpKey() {
            return "comfysterrain.param." + id + ".help";
        }
    }

    // Cómo se escribe el valor junto al deslizador
    public enum Format {
        PERCENT, TIMES, BLOCKS, SIGNED;

        public String show(double v) {
            return switch (this) {
                case PERCENT -> Math.round(v * 100.0) + "%";
                case TIMES -> String.format(java.util.Locale.ROOT, "x%.2f", v);
                case BLOCKS -> Math.round(v) + "";
                case SIGNED -> (v >= 0 ? "+" : "") + Math.round(v * 100.0) + "%";
            };
        }
    }

    private static final Param[] PARAMS = Param.values();
    public static final TerrainSettings DEFAULT = new TerrainSettings(defaults());

    // En el mundo se guarda como {"continent_size": 1.0, "ocean_percent": 0.45, ...}
    public static final Codec<TerrainSettings> CODEC = Codec.unboundedMap(Codec.STRING, Codec.DOUBLE)
            .xmap(TerrainSettings::fromMap, TerrainSettings::toMap);

    private final double[] values;
    private final int hash;

    private TerrainSettings(double[] values) {
        this.values = values;
        this.hash = Arrays.hashCode(values);
    }

    private static double[] defaults() {
        double[] v = new double[PARAMS.length];
        for (Param p : PARAMS) {
            v[p.ordinal()] = p.def;
        }
        return v;
    }

    public double get(Param p) {
        return values[p.ordinal()];
    }

    public TerrainSettings with(Param p, double value) {
        double[] v = values.clone();
        v[p.ordinal()] = Math.max(p.min, Math.min(p.max, value));
        return new TerrainSettings(v);
    }

    public static TerrainSettings fromMap(Map<String, Double> map) {
        double[] v = defaults();
        for (Param p : PARAMS) {
            Double d = map.get(p.id);
            if (d != null && !d.isNaN()) {
                v[p.ordinal()] = Math.max(p.min, Math.min(p.max, d));
            }
        }
        return new TerrainSettings(v);
    }

    public Map<String, Double> toMap() {
        Map<String, Double> map = new LinkedHashMap<>();
        for (Param p : PARAMS) {
            map.put(p.id, values[p.ordinal()]);
        }
        return map;
    }

    // Un preajuste se escribe solo con lo que cambia respecto a "Por defecto"
    public static TerrainSettings of(Object... pairs) {
        TerrainSettings s = DEFAULT;
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            s = s.with((Param) pairs[i], ((Number) pairs[i + 1]).doubleValue());
        }
        return s;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof TerrainSettings t && Arrays.equals(values, t.values);
    }

    @Override
    public int hashCode() {
        return hash;
    }

    @Override
    public String toString() {
        return toMap().toString();
    }
}
