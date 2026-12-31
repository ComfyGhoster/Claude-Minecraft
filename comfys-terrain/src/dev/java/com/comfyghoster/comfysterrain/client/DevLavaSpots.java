package com.comfyghoster.comfysterrain.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.comfyghoster.comfysterrain.ComfysTerrain;
import com.comfyghoster.comfysterrain.worldgen.Gen;
import com.comfyghoster.comfysterrain.worldgen.TerrainEngine;
import com.mojang.datafixers.util.Pair;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;

// (solo pruebas) Busca formaciones volcánicas con el motor y, generando chunks, charcos de lava, rocas y palmeras; y prepara
// las capturas de cada una desde el suelo y desde lejos/arriba
final class DevLavaSpots {
    interface Sink {
        void shot(String name, double x, double y, double z, float yaw, float pitch);
    }

    private DevLavaSpots() {
    }

    static void find(ServerLevel level, TerrainEngine engine, int sx, int sz, Sink out) {
        String[] names = { "", "volcan", "isla", "valle", "hundimiento", "pico" };
        int[] island = null;
        for (int k = 1; k <= 5; k++) {
            int R = k == 2 || k == 5 ? 60000 : 12000;
            List<int[]> l = engine.volcanicCenters(k, sx - R, sz - R, sx + R, sz + R);
            l.sort((a, b) -> Double.compare(Math.hypot(a[0] - sx, a[1] - sz), Math.hypot(b[0] - sx, b[1] - sz)));
            int[] c = null;
            for (int[] cc : l) {
                TerrainEngine.Column col = engine.columnForMap(cc[0], cc[1], 0.0);
                if (k == 5) {
                    // (la temperatura del clima de Minecraft: fría por debajo de -0.45)
                    float temp = net.minecraft.world.level.biome.Climate.unquantizeCoord(level.getChunkSource().randomState().sampler().sample(cc[0] >> 2, 16, cc[1] >> 2).temperature());
                    if (temp > -0.45f) {
                        continue;
                    }
                }
                if (col.volc == k) {
                    c = cc;
                    break;
                }
            }
            ComfysTerrain.LOGGER.info("[DevTerrainTest] {}: {} encontrados, elegido {}", names[k], l.size(), c == null ? "-" : c[0] + "," + c[1] + " r=" + c[2] + " h=" + c[3]);
            if (c == null) {
                continue;
            }
            int x = c[0], z = c[1], r = c[2], h = c[3];
            double g = engine.columnForMap(x, z, 0.0).height;
            switch (k) {
                case 1 -> {
                    double base = engine.columnForMap(x, z + (int) (r * 1.6), 0.0).height;
                    out.shot("volcan-suelo", x + 0.5, base + 6 + h * 0.25, z + r * 1.6, 180f, 12f);
                    out.shot("volcan-arriba", x + 0.5, g + r * 1.6 + 20, z + 0.5, 180f, 90f);
                }
                case 2 -> {
                    island = c;
                    double coastR = coast(engine, x, z, r);
                    out.shot("isla-aire", x + 0.5, TerrainEngine.SEA + h + 70, z + Math.min(coastR * 1.5, 215), 180f, 24f);
                    out.shot("isla-arriba", x + 0.5, Math.min(330, TerrainEngine.SEA + h + 150), z + 0.5, 180f, 90f);
                    out.shot("isla-playa", x + 0.5 + 8, TerrainEngine.SEA + 3.5, z + coastR + 10, 160f, 6f);
                    out.shot("isla-cima", x + 0.5, TerrainEngine.SEA + h + 12, z + r * 0.22, 180f, 30f);
                }
                case 3 -> {
                    double inside = engine.columnForMap(x, z + (int) (r * 0.55), 0.0).height;
                    out.shot("valle-suelo", x + 0.5, inside + 2.6, z + r * 0.55, 180f, 4f);
                    out.shot("valle-borde", x + 0.5, c[3] + g + 14, z + r * 1.25, 180f, 22f);
                    out.shot("valle-arriba", x + 0.5, g + r * 2.0 + 25, z + 0.5, 180f, 90f);
                }
                case 5 -> {
                    double la = 0;
                    for (int i = 0; i < 32; i++) {
                        double a = i * Math.PI / 16;
                        if (!Double.isNaN(engine.columnForMap(x + (int) (Math.cos(a) * r * 1.02), z + (int) (Math.sin(a) * r * 1.02), 0.0).waterLevel)) {
                            la = a;
                            break;
                        }
                    }
                    double cxp = x + Math.cos(la) * r * 1.4, czp = z + Math.sin(la) * r * 1.4;
                    float yaw = (float) Math.toDegrees(Math.atan2(-(x - cxp), z - czp));
                    double base = engine.columnForMap((int) cxp, (int) czp, 0.0).height;
                    out.shot("pico-lago", cxp, Math.max(base, c[4]) + h * 0.5, czp, yaw, 6f);
                    out.shot("pico-arriba", x + 0.5, g + 60, z + r * 1.2, 180f, 50f);
                }
                default -> {
                    double top = engine.columnForMap(x, z + (int) (r * 1.7), 0.0).height;
                    out.shot("hundimiento-suelo", x + 0.5, top + 5, z + r * 1.7, 180f, 38f);
                    out.shot("hundimiento-arriba", x + 0.5, top + r * 3 + 12, z + 0.5, 180f, 90f);
                }
            }
        }
        // Formaciones por "feature": se generan chunks alrededor del spawn y de algún desierto, badlands y playa
        Gen.SPOTS.clear();
        generate(level, sx, sz, 9);
        BlockPos center = new BlockPos(sx, 80, sz);
        for (Object o : new Object[] { BiomeTags.IS_BADLANDS, Biomes.DESERT, BiomeTags.IS_BEACH }) {
            Pair<BlockPos, Holder<Biome>> found = level.findClosestBiome3d(h -> o instanceof ResourceKey<?> key ? h.is((ResourceKey<Biome>) key)
                    : h.is((net.minecraft.tags.TagKey<Biome>) o), center, 6400, 32, 64);
            if (found != null) {
                ComfysTerrain.LOGGER.info("[DevTerrainTest] bioma {} en {}", o, found.getFirst());
                generate(level, found.getFirst().getX(), found.getFirst().getZ(), 6);
            }
        }
        Pair<BlockPos, Holder<Biome>> sav = level.findClosestBiome3d(h -> h.is(BiomeTags.IS_BADLANDS), center, 6400, 32, 64);
        if (sav != null) {
            int x = sav.getFirst().getX(), z = sav.getFirst().getZ();
            generate(level, x, z, 5);
            int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
            ComfysTerrain.LOGGER.info("[DevTerrainTest] meseta de sabana en {},{},{}", x, y, z);
            out.shot("sabana-aire", x + 0.5, y + 45, z + 70.5, 180f, 28f);
            out.shot("sabana-suelo", x + 0.5, y + 2.5, z + 22.5, 180f, 2f);
            out.shot("sabana-arriba", x + 0.5, y + 90, z + 0.5, 180f, 90f);
        }
        if (island != null) {
            double coastR = coast(engine, island[0], island[1], island[2]);
            generate(level, island[0], island[1] + (int) coastR, 4);
        }
        Map<String, Object[]> first = new HashMap<>();
        Map<String, Integer> counts = new HashMap<>();
        for (Object[] s : Gen.SPOTS) {
            String t = (String) s[0];
            counts.merge(t, 1, Integer::sum);
            Object[] prev = first.get(t);
            // el más cercano al spawn de cada tipo
            if (prev == null || Math.hypot((int) s[1] - sx, (int) s[3] - sz) < Math.hypot((int) prev[1] - sx, (int) prev[3] - sz)) {
                first.put(t, s);
            }
        }
        ComfysTerrain.LOGGER.info("[DevTerrainTest] formaciones por feature: {}", counts);
        for (Map.Entry<String, Object[]> e : first.entrySet()) {
            String t = e.getKey();
            int x = (int) e.getValue()[1], y = (int) e.getValue()[2], z = (int) e.getValue()[3];
            int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
            ComfysTerrain.LOGGER.info("[DevTerrainTest] {} en {},{},{}", t, x, y, z);
            switch (t) {
                case "palmera", "palmera-isla" -> {
                    out.shot(t + "-cerca", x + 0.5, y + 4, z + 11.5, 180f, 4f);
                    out.shot(t + "-lejos", x + 0.5, y + 14, z + 36.5, 180f, 14f);
                }
                case "charco-lava" -> {
                    out.shot(t + "-suelo", x + 0.5, y + 3.5, z + 14.5, 180f, 12f);
                    out.shot(t + "-arriba", x + 0.5, y + 32, z + 0.5, 180f, 90f);
                }
                case "bosque-piedra", "arco-tierra", "arco-costa", "pilar-mar" -> {
                    out.shot(t + "-suelo", x + 0.5, Math.max(y, TerrainEngine.SEA) + 4, z + 34.5, 180f, -6f);
                    out.shot(t + "-lejos", x + 0.5, Math.max(top, y + 30) + 10, z + 70.5, 180f, 18f);
                }
                default -> {
                    out.shot(t + "-suelo", x + 0.5, y + 3, z + 16.5, 180f, 0f);
                    out.shot(t + "-lejos", x + 0.5, Math.max(top, y + 10) + 14, z + 44.5, 180f, 18f);
                }
            }
        }
    }

    private static double coast(TerrainEngine engine, int x, int z, int r) {
        for (int d = 0; d < r * 1.3; d += 4) {
            if (engine.columnForMap(x, z + d, 0.0).height < TerrainEngine.SEA) {
                return d;
            }
        }
        return r * 0.5;
    }

    private static void generate(ServerLevel level, int x, int z, int R) {
        int cx = x >> 4, cz = z >> 4;
        for (int a = -R; a <= R; a++) {
            for (int b = -R; b <= R; b++) {
                level.getChunk(cx + a, cz + b);
            }
        }
    }
}
