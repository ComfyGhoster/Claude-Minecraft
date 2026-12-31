package com.comfyghoster.comfysterrain.client;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import com.comfyghoster.comfysterrain.ComfysTerrain;
import com.comfyghoster.comfysterrain.worldgen.ComfysChunkGenerator;
import com.comfyghoster.comfysterrain.worldgen.TerrainEngine;

import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;

// La VISTA PREVIA del mapa: dibuja el mundo desde arriba (altura con sombreado de relieve, agua, ríos y el color aproximado de cada
// bioma) con la semilla y los ajustes actuales. Se calcula en un hilo aparte para no congelar la pantalla: primero una versión
// pequeña (rápida) y luego la buena. Si cambias algo mientras calcula, el cálculo viejo se abandona.
public final class MapPreview {
    // El último motor de terreno usado por la vista previa (para las pruebas automáticas: así buscan las formaciones con la
    // misma semilla que el mapa)
    public static volatile TerrainEngine lastEngine;
    // Resultado: una imagen (colores ARGB) y, para el ratón, la altura y el bioma de cada píxel
    public record Result(int id, int size, int[] argb, float[] heights, Holder<Biome>[] biomes, double centerX, double centerZ, double bpp,
            boolean full) {
    }

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Comfy's Terrain preview");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });
    private static final ForkJoinPool POOL = new ForkJoinPool(Math.max(1, Runtime.getRuntime().availableProcessors() - 1));

    private final AtomicInteger generation = new AtomicInteger();
    private volatile Result latest;
    private volatile boolean busy;

    public Result latest() {
        return latest;
    }

    public boolean busy() {
        return busy;
    }

    // Pide un mapa nuevo centrado en (cx, cz), de "size" píxeles de lado y "bpp" bloques por píxel
    public void request(ComfysChunkGenerator gen, long seed, double cx, double cz, double bpp, int size) {
        int id = generation.incrementAndGet();
        busy = true;
        WORKER.execute(() -> {
            if (generation.get() != id) {
                return;
            }
            try {
                RandomState rs = RandomState.create(gen.generatorSettings().value(), gen.noises(), seed);
                TerrainEngine engine = TerrainEngine.fromRouter(rs.router());
                if (engine == null) {
                    return;
                }
                lastEngine = engine;
                int small = Math.max(48, size / 4);
                Result low = render(id, engine, rs, gen, gen.getBiomeSource(), cx, cz, bpp * size / small, small, false);
                if (low != null && generation.get() == id) {
                    latest = low;
                }
                Result full = render(id, engine, rs, gen, gen.getBiomeSource(), cx, cz, bpp, size, true);
                if (full != null && generation.get() == id) {
                    latest = full;
                }
            } catch (Throwable t) {
                ComfysTerrain.LOGGER.warn("Comfy's Terrain: error en la vista previa", t);
            } finally {
                if (generation.get() == id) {
                    busy = false;
                }
            }
        });
    }

    @SuppressWarnings("unchecked")
    private Result render(int id, TerrainEngine engine, RandomState rs, com.comfyghoster.comfysterrain.worldgen.ComfysChunkGenerator gen, BiomeSource biomes, double cx, double cz, double bpp, int size,
            boolean full) throws Exception {
        int n = size * size;
        float[] h = new float[n];
        float[] water = new float[n];
        float[] lava = new float[n];
        Holder<Biome>[] bio = new Holder[n];
        NoiseRouter router = rs.router();
        DensityFunction temp = router.temperature();
        DensityFunction veg = router.vegetation();
        BiomeSource src = biomes instanceof com.comfyghoster.comfysterrain.worldgen.ComfysBiomeSource w ? w.inner() : biomes;
        MultiNoiseBiomeSource multi = src instanceof MultiNoiseBiomeSource m ? m : null;
        Climate.Sampler sampler = rs.sampler();
        POOL.submit(() -> IntStream.range(0, size).parallel().forEach(row -> {
            if (generation.get() != id) {
                return;
            }
            for (int col = 0; col < size; col++) {
                int bx = (int) Math.floor(cx + (col - size / 2.0 + 0.5) * bpp);
                int bz = (int) Math.floor(cz + (row - size / 2.0 + 0.5) * bpp);
                TerrainEngine.Column c = engine.columnForMap(bx, bz, bpp * 0.6);
                int k = row * size + col;
                h[k] = (float) c.height;
                water[k] = Double.isNaN(c.waterLevel) ? Float.NaN : (float) c.waterLevel;
                lava[k] = Double.isNaN(c.lavaLevel) ? Float.NaN : (float) c.lavaLevel;
                Holder<Biome> b;
                int qy = Math.max(TerrainEngine.SEA, (int) c.height) >> 2;
                if (multi != null) {
                    DensityFunction.SinglePointContext ctx = new DensityFunction.SinglePointContext(bx, qy << 2, bz);
                    Climate.TargetPoint p = Climate.target((float) temp.compute(ctx), (float) veg.compute(ctx), (float) c.continentalness,
                            (float) c.erosionValue, 0.0f, (float) c.weirdness);
                    b = multi.getNoiseBiome(p);
                } else {
                    b = biomes.getNoiseBiome(bx >> 2, qy, bz >> 2, sampler);
                }
                if (c.forcedBiome != 0 && gen.forcedHolder(c.forcedBiome) != null) {
                    b = gen.forcedHolder(c.forcedBiome);
                } else if (gen.forcedHolder(4) != null && com.comfyghoster.comfysterrain.worldgen.ComfysChunkGenerator.isBadlands(b)) {
                    b = gen.forcedHolder(4);
                }
                bio[k] = b;
            }
        })).get();
        if (generation.get() != id) {
            return null;
        }
        int[] argb = new int[n];
        Map<Holder<Biome>, BiomeLook> looks = new ConcurrentHashMap<>();
        double relief = 1.6 / Math.sqrt(Math.max(1.0, bpp));
        for (int row = 0; row < size; row++) {
            for (int col = 0; col < size; col++) {
                int k = row * size + col;
                float hh = h[k];
                float hw = h[row * size + Math.max(0, col - 1)];
                float he = h[row * size + Math.min(size - 1, col + 1)];
                float hn = h[Math.max(0, row - 1) * size + col];
                float hs = h[Math.min(size - 1, row + 1) * size + col];
                // Luz desde el noroeste: las laderas que miran hacia allí se aclaran, las otras se oscurecen
                double slope = ((hw - he) + (hn - hs)) / (2.0 * bpp);
                double shade = 1.0 + Math.max(-0.45, Math.min(0.45, slope * relief * 2.2));
                int color;
                BiomeLook look = looks.computeIfAbsent(bio[k], BiomeLook::of);
                float wl = water[k];
                if (!Float.isNaN(lava[k]) && lava[k] >= hh - 0.5f) {
                    // Lava (volcanes, valles de lava, hundimientos)
                    color = scale(0xF06A1C, 0.9 + 0.2 * shade);
                } else                 if (hh < TerrainEngine.SEA) {
                    // Mar (o agua a nivel del mar): más oscuro cuanto más hondo
                    double depth = Math.min(1.0, (TerrainEngine.SEA - hh) / 42.0);
                    color = lerp(0x4C8FD6, 0x15326A, Math.pow(depth, 0.7));
                    if (depth < 0.08) {
                        color = lerp(0x74B8E8, color, depth / 0.08);
                    }
                } else if (!Float.isNaN(wl) && wl > hh) {
                    color = 0x3F86D8;
                } else {
                    color = look.land;
                    // Roca y nieve en lo alto
                    double rock = smooth(TerrainEngine.SEA + 95, TerrainEngine.SEA + 165, hh);
                    color = lerp(color, 0x8C8A84, rock * 0.75);
                    double snow = look.cold ? smooth(TerrainEngine.SEA + 60, TerrainEngine.SEA + 120, hh) : smooth(TerrainEngine.SEA + 165, TerrainEngine.SEA + 205, hh);
                    color = lerp(color, 0xF4F6F8, snow * 0.9);
                    color = scale(color, shade);
                }
                argb[k] = 0xFF000000 | color;
            }
        }
        return new Result(id, size, argb, h, bio, cx, cz, bpp, full);
    }

    // El color de un bioma en el mapa: la hierba del propio bioma (así los de otros mods también salen bien) o arena, nieve...
    record BiomeLook(int land, boolean cold) {
        static BiomeLook of(Holder<Biome> holder) {
            Biome b = holder.value();
            String path = holder.unwrapKey().map(k -> k.location().getPath()).orElse("");
            float t = b.getBaseTemperature();
            float rain = b.getModifiedClimateSettings().downfall();
            boolean cold = t < 0.2f;
            int land;
            if (path.equals("savanna_mesa")) {
                land = 0xC4A048;
            } else             if (path.equals("lava_valley")) {
                land = 0x4A3A34;
            } else if (path.equals("volcanic_peak")) {
                land = 0x55504C;
            } else             if (tagged(holder, BiomeTags.IS_BEACH) || path.contains("beach") || path.contains("shore") && !path.contains("stony")) {
                land = 0xE2D3A0;
            } else if (tagged(holder, BiomeTags.IS_BADLANDS) || path.contains("badlands") || path.contains("mesa")) {
                land = 0xC0693A;
            } else if (path.contains("desert") || path.contains("dune") || t >= 1.5f && rain < 0.1f) {
                land = 0xDCC88E;
            } else if (path.contains("stony") || path.contains("peak") && !cold) {
                land = 0x9A9890;
            } else if (cold && (path.contains("snow") || path.contains("frozen") || path.contains("ice") || t < 0.0f)) {
                land = 0xEEF2F4;
            } else {
                land = scale(b.getGrassColor(0.0, 0.0), 0.92);
                land = lerp(land, b.getFoliageColor(), 0.25);
            }
            return new BiomeLook(land, cold);
        }

        // (en la pantalla de crear mundo las etiquetas de bioma pueden no estar cargadas todavía: entonces se mira el nombre)
        private static boolean tagged(Holder<Biome> h, net.minecraft.tags.TagKey<Biome> tag) {
            try {
                return h.is(tag);
            } catch (RuntimeException e) {
                return false;
            }
        }
    }

    static double smooth(double a, double b, double x) {
        double t = Math.max(0.0, Math.min(1.0, (x - a) / (b - a)));
        return t * t * (3.0 - 2.0 * t);
    }

    static int lerp(int a, int b, double t) {
        t = Math.max(0.0, Math.min(1.0, t));
        int r = (int) Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = (int) Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return (r << 16) | (g << 8) | bl;
    }

    static int scale(int c, double f) {
        int r = Math.min(255, (int) Math.round(((c >> 16) & 255) * f));
        int g = Math.min(255, (int) Math.round(((c >> 8) & 255) * f));
        int b = Math.min(255, (int) Math.round((c & 255) * f));
        return (r << 16) | (g << 8) | b;
    }
}
