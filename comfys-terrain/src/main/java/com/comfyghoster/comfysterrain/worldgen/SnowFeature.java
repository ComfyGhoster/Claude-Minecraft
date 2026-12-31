package com.comfyghoster.comfysterrain.worldgen;

import com.comfyghoster.comfysterrain.worldgen.noise.Noise2;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

// NIEVE NATURAL en los biomas fríos (de cualquier mod: se decide por la temperatura del bioma en ese punto, no por el nombre).
// Va al final de la generación (después de que Minecraft congele el agua y ponga la nieve):
//   - laderas: en las pendientes fuertes asoma la roca (piedra, andesita, grava, toba); en las medias, franjas de roca y nieve
//     según la altura; en las suaves, nieve;
//   - capas de nieve de distinta altura (más gruesas en las hondonadas) para suavizar el relieve;
//   - lagos helados: borde de hielo compacto (con algo de hielo azul) y, en el centro, hielo con algún claro de agua;
//   - de vez en cuando un abeto esbelto y oscuro, suelto.
// Solo toca su propio chunk
public class SnowFeature extends Feature<NoneFeatureConfiguration> {
    private static final Noise2 N = new Noise2(0x5110_0A1L);
    private static final Noise2 N2 = new Noise2(0x5110_0A2L);
    private static final Block[] ROCK = { Blocks.STONE, Blocks.STONE, Blocks.ANDESITE, Blocks.GRAVEL, Blocks.STONE, Blocks.TUFF, Blocks.COBBLESTONE };

    public SnowFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        if (!(ctx.chunkGenerator() instanceof ComfysChunkGenerator)) {
            return false;
        }
        WorldGenLevel level = ctx.level();
        int x0 = ctx.origin().getX() & ~15;
        int z0 = ctx.origin().getZ() & ~15;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        // ¿Hace frío aquí? (mirar 4 esquinas y el centro)
        boolean cold = false;
        for (int a = 0; a <= 16 && !cold; a += 8) {
            for (int b = 0; b <= 16 && !cold; b += 8) {
                int x = x0 + Math.min(a, 15), z = z0 + Math.min(b, 15);
                p.set(x, Gen.groundY(level, x, z) + 1, z);
                cold = level.getBiome(p).value().coldEnoughToSnow(p);
            }
        }
        if (!cold) {
            return false;
        }
        long seed = level.getSeed();
        RandomSource rnd = ctx.random();
        int[] g = new int[18 * 18];
        for (int i = 0; i < 18; i++) {
            for (int j = 0; j < 18; j++) {
                g[i * 18 + j] = Gen.groundY(level, x0 + i - 1, z0 + j - 1);
            }
        }
        boolean treeDone = rnd.nextFloat() > 0.3f;
        for (int i = 1; i < 17; i++) {
            for (int j = 1; j < 17; j++) {
                int k = i * 18 + j;
                int x = x0 + i - 1, z = z0 + j - 1;
                int y = g[k];
                p.set(x, y + 1, z);
                Biome biome = level.getBiome(p).value();
                if (!biome.coldEnoughToSnow(p)) {
                    continue;
                }
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
                BlockState surf = level.getBlockState(p.set(x, top, z));
                if (surf.is(Blocks.ICE) || surf.is(Blocks.WATER)) {
                    frozenLake(level, x0, z0, x, top, z, seed);
                    continue;
                }
                BlockState ts = level.getBlockState(p.set(x, y, z));
                if (!Gen.isGround(ts) || !level.getFluidState(p.set(x, y + 1, z)).isEmpty()) {
                    continue;
                }
                int slope = Math.max(Math.max(Math.abs(y - g[k - 18]), Math.abs(y - g[k + 18])), Math.max(Math.abs(y - g[k - 1]), Math.abs(y - g[k + 1])));
                double avg = (g[k - 18] + g[k + 18] + g[k - 1] + g[k + 1]) / 4.0;
                double n = N.fbm(x / 18.0, z / 18.0, 2);
                boolean rock;
                if (slope >= 3) {
                    rock = n > -0.55;
                } else if (slope == 2) {
                    // franjas de roca según la altura (estratos), torcidas por el ruido
                    rock = Math.sin(y * 0.55 + n * 3.0) > 0.25;
                } else {
                    rock = n > 0.62;
                }
                BlockState above = level.getBlockState(p.set(x, y + 1, z));
                if (rock) {
                    Block b = ROCK[(int) (Gen.rand01(seed, x, y, z) * ROCK.length)];
                    for (int d = 0; d < 2; d++) {
                        BlockState s = level.getBlockState(p.set(x, y - d, z));
                        if (s.is(Blocks.SNOW_BLOCK) || s.is(BlockTags.DIRT) || s.is(Blocks.POWDER_SNOW) || d == 0 && Gen.isGround(s)) {
                            level.setBlock(p, b.defaultBlockState(), 2);
                        }
                    }
                    if (above.is(Blocks.SNOW)) {
                        // un poco de nieve en polvo sobre la roca en algunos sitios, el resto al aire
                        if (slope >= 3 || Gen.rand01(seed, x, 1, z) < 0.5) {
                            level.setBlock(p.set(x, y + 1, z), Blocks.AIR.defaultBlockState(), 2);
                        }
                    }
                } else if (above.isAir() || above.is(Blocks.SNOW)) {
                    // capas de nieve: más en las hondonadas y donde el ruido lo dice
                    double depth = 1.0 + 1.6 * (0.5 + 0.5 * N2.sample(x / 26.0, z / 26.0)) + Math.max(0.0, avg - y) * 1.2;
                    int layers = Math.max(1, Math.min(5, (int) Math.round(depth)));
                    if (level.getBlockState(p.set(x, y, z)).is(BlockTags.DIRT) || ts.is(Blocks.SNOW_BLOCK) || Gen.isGround(ts)) {
                        level.setBlock(p.set(x, y + 1, z), Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, layers), 2);
                        if (ts.hasProperty(net.minecraft.world.level.block.SnowyDirtBlock.SNOWY)) {
                            level.setBlock(p.set(x, y, z), ts.setValue(net.minecraft.world.level.block.SnowyDirtBlock.SNOWY, true), 2);
                        }
                    }
                    if (!treeDone && slope <= 1 && rnd.nextFloat() < 0.012f) {
                        treeDone = fir(level, x0, z0, x, y + 1, z, rnd);
                    }
                }
            }
        }
        return true;
    }

    // Lago helado: hielo compacto (y algo de hielo azul) junto a la orilla; en el centro, hielo con claros de agua
    private static void frozenLake(WorldGenLevel level, int x0, int z0, int x, int y, int z, long seed) {
        int shore = 99;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -3; dx <= 3 && shore > 1; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                if (!Gen.inBox(x0, z0, x + dx, z + dz)) {
                    continue;
                }
                BlockState s = level.getBlockState(p.set(x + dx, y, z + dz));
                if (!s.is(Blocks.ICE) && !s.is(Blocks.WATER) && !s.is(Blocks.PACKED_ICE) && !s.is(Blocks.BLUE_ICE)) {
                    shore = Math.min(shore, Math.max(Math.abs(dx), Math.abs(dz)));
                }
            }
        }
        p.set(x, y, z);
        double r = Gen.rand01(seed, x, y, z);
        if (shore <= 1 || shore == 2 && r < 0.5) {
            level.setBlock(p, (r < 0.12 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE).defaultBlockState(), 2);
        } else if (shore > 3 && N.sample(x / 9.0, z / 9.0) > 0.35) {
            level.setBlock(p, Blocks.WATER.defaultBlockState(), 2);
        } else {
            level.setBlock(p, Blocks.ICE.defaultBlockState(), 2);
        }
    }

    // Abeto esbelto: tronco alto y fino de abeto con pisos de ramas cortas que se estrechan hacia la punta
    private static boolean fir(WorldGenLevel level, int x0, int z0, int x, int y, int z, RandomSource rnd) {
        if (!Gen.inBox(x0, z0, x - 3, z - 3) || !Gen.inBox(x0, z0, x + 3, z + 3)) {
            return false;
        }
        BlockState ground = level.getBlockState(new BlockPos(x, y - 1, z));
        if (!(ground.is(BlockTags.DIRT) || ground.is(Blocks.SNOW_BLOCK))) {
            return false;
        }
        int h = 8 + rnd.nextInt(7);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < h; i++) {
            BlockState s = level.getBlockState(p.set(x, y + i, z));
            if (!s.isAir() && !s.is(Blocks.SNOW)) {
                return false;
            }
        }
        BlockState log = Blocks.SPRUCE_LOG.defaultBlockState();
        BlockState leaf = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int i = 0; i < h; i++) {
            level.setBlock(p.set(x, y + i, z), log, 2);
        }
        int start = 2 + rnd.nextInt(2);
        for (int i = start; i <= h; i++) {
            double t = (i - start) / (double) (h - start);
            int r = (i % 2 == 0) ? (t < 0.45 ? 2 : 1) : (t < 0.8 ? 1 : 0);
            if (i == h) {
                r = 0;
            }
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) + Math.abs(dz) > r + (r == 2 ? 0 : 1) || dx == 0 && dz == 0 && i < h) {
                        continue;
                    }
                    p.set(x + dx, y + i, z + dz);
                    BlockState s = level.getBlockState(p);
                    if (s.isAir() || s.is(Blocks.SNOW)) {
                        level.setBlock(p, leaf, 2);
                    }
                }
            }
        }
        level.setBlock(p.set(x, y + h, z), leaf, 2);
        level.setBlock(p.set(x, y + h + 1, z), Blocks.SNOW.defaultBlockState(), 2);
        return true;
    }
}
