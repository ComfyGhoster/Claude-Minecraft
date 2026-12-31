package com.comfyghoster.comfysterrain.worldgen;

import java.util.ArrayList;
import java.util.List;

import com.comfyghoster.comfysterrain.worldgen.TerrainSettings.Param;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

// CHARCOS y ESTANQUES. Desde pozas de 3-5 bloques y 1 de hondo hasta estanques de 10-20 bloques con 2-4 de hondo en el centro
// (orillas en pendiente suave). Alrededor: rocas variadas, musgo, hierba y helechos; dentro, algas y nenúfares. En los fríos el
// agua sale helada. Los medianos y grandes pueden llevar árboles grandes propios (PondTrees) en la orilla o en una isleta.
// Sirve con biomas de cualquier mod: no mira nombres de biomas sino su clima (lluvia y frío) y el suelo que hay
public class PondFeature extends Feature<NoneFeatureConfiguration> {
    // Estilos (plantillas) para que no salgan todos iguales
    private static final int MOSSY = 0;
    private static final int ROCKY = 1;
    private static final int GRASSY = 2;
    private static final int MUDDY = 3;

    private static final Block[] ROCKS = { Blocks.STONE, Blocks.ANDESITE, Blocks.TUFF, Blocks.MOSSY_COBBLESTONE, Blocks.COBBLESTONE,
            Blocks.GRAVEL, Blocks.MOSSY_COBBLESTONE, Blocks.ANDESITE };

    public PondFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        if (!(ctx.chunkGenerator() instanceof ComfysChunkGenerator gen)) {
            return false;
        }
        TerrainSettings ts = gen.terrain();
        RandomSource rnd = ctx.random();
        double amount = ts.get(Param.PONDS);
        if (amount <= 0.0 || rnd.nextDouble() > amount * 0.5) {
            return false;
        }
        WorldGenLevel level = ctx.level();
        // Tamaño: más pequeños que grandes
        double big = ts.get(Param.BIG_PONDS);
        double roll = rnd.nextDouble();
        int size; // 0 poza, 1 charca, 2 estanque
        if (roll < 0.22 * big) {
            size = 2;
        } else if (roll < 0.22 * big + 0.30) {
            size = 1;
        } else {
            size = 0;
        }
        BlockPos origin = ctx.origin();
        if (size > 0) {
            // (los grandes se centran en el chunk para no salirse de la zona donde se puede escribir)
            int cx = (origin.getX() & ~15) + 8;
            int cz = (origin.getZ() & ~15) + 8;
            origin = new BlockPos(cx, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, cx, cz), cz);
        }
        Holder<Biome> biome = level.getBiome(origin);
        float rain = biome.value().getModifiedClimateSettings().downfall();
        float temp = biome.value().getBaseTemperature();
        // Desiertos y secos: casi nunca (algún oasis raro)
        if (rain < 0.15f && rnd.nextFloat() > 0.04f) {
            return false;
        }
        int s0 = origin.getY() - 1;
        if (s0 <= level.getSeaLevel()) {
            return false;
        }
        BlockState ground = level.getBlockState(new BlockPos(origin.getX(), s0, origin.getZ()));
        if (!isSoil(ground)) {
            return false;
        }
        boolean frozen = biome.value().coldEnoughToSnow(origin);
        int style;
        if (rain > 0.85f && temp > 0.5f) {
            style = rnd.nextFloat() < 0.6f ? MUDDY : MOSSY;
        } else if (rain < 0.35f) {
            style = rnd.nextFloat() < 0.7f ? ROCKY : GRASSY;
        } else {
            style = rnd.nextInt(3);
        }

        // ---- Forma: unión de varias manchas, con hondura que crece hacia el centro
        double radius;
        int maxDepth;
        if (size == 0) {
            radius = 1.5 + rnd.nextDouble() * 1.2;
            maxDepth = 1;
        } else if (size == 1) {
            radius = 3.0 + rnd.nextDouble() * 2.2;
            maxDepth = 2;
        } else {
            radius = 5.5 + rnd.nextDouble() * 4.0;
            maxDepth = 3 + rnd.nextInt(2);
        }
        int R = (int) Math.ceil(radius * 1.6) + 1;
        int W = 2 * R + 1;
        int blobs = 2 + rnd.nextInt(3);
        double[][] blob = new double[blobs][3];
        for (int b = 0; b < blobs; b++) {
            double a = rnd.nextDouble() * Math.PI * 2.0;
            double off = b == 0 ? 0.0 : radius * (0.3 + 0.4 * rnd.nextDouble());
            blob[b][0] = Math.cos(a) * off;
            blob[b][1] = Math.sin(a) * off;
            blob[b][2] = radius * (b == 0 ? 1.0 : 0.55 + 0.35 * rnd.nextDouble());
        }
        double[] score = new double[W * W];
        for (int i = 0; i < W; i++) {
            for (int j = 0; j < W; j++) {
                double best = -1.0;
                for (double[] bl : blob) {
                    double dx = i - R - bl[0];
                    double dz = j - R - bl[1];
                    best = Math.max(best, 1.0 - Math.sqrt(dx * dx + dz * dz) / bl[2]);
                }
                score[i * W + j] = best + (rnd.nextDouble() - 0.5) * 0.12;
            }
        }
        // Isleta en algunos estanques grandes
        boolean island = size == 2 && rnd.nextFloat() < 0.4f;
        double ix = 0.0;
        double iz = 0.0;
        double ir = 0.0;
        if (island) {
            double a = rnd.nextDouble() * Math.PI * 2.0;
            ix = Math.cos(a) * radius * 0.25;
            iz = Math.sin(a) * radius * 0.25;
            ir = 1.6 + rnd.nextDouble() * 1.2;
        }
        int[] depth = new int[W * W];
        int tolerance = size == 2 ? 4 : size == 1 ? 2 : 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int ox = origin.getX() - R;
        int oz = origin.getZ() - R;
        for (int i = 0; i < W; i++) {
            for (int j = 0; j < W; j++) {
                double sc = score[i * W + j];
                if (sc <= 0.0) {
                    continue;
                }
                boolean isl = island && Math.hypot(i - R - ix, j - R - iz) < ir;
                int d = isl ? 0 : Math.max(1, (int) Math.ceil(maxDepth * smooth(0.0, 0.65, sc)));
                depth[i * W + j] = isl ? -1 : d;
            }
        }
        // ---- Comprobar que el terreno lo admite: dentro, suelo entre s0 y s0+tolerancia; en la orilla, suelo a s0 o más alto
        for (int i = 0; i < W; i++) {
            for (int j = 0; j < W; j++) {
                int k = i * W + j;
                int x = ox + i;
                int z = oz + j;
                int top = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
                if (depth[k] != 0) {
                    if (top < s0 || top > s0 + tolerance) {
                        return false;
                    }
                    p.set(x, top, z);
                    if (!level.getFluidState(p.above()).isEmpty()) {
                        return false;
                    }
                } else if (touchesWater(depth, W, i, j)) {
                    if (top < s0) {
                        return false;
                    }
                    p.set(x, s0, z);
                    if (!level.getBlockState(p).isSolid()) {
                        return false;
                    }
                }
            }
        }
        // ---- Excavar y llenar
        Block bottom = style == MUDDY ? Blocks.MUD : null;
        List<BlockPos> water = new ArrayList<>();
        for (int i = 0; i < W; i++) {
            for (int j = 0; j < W; j++) {
                int k = i * W + j;
                int d = depth[k];
                if (d == 0) {
                    continue;
                }
                int x = ox + i;
                int z = oz + j;
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
                // Despejar lo que haya por encima del agua
                for (int y = s0 + 1; y <= top + 1; y++) {
                    p.set(x, y, z);
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                }
                if (d < 0) {
                    // Isleta: tierra con hierba un bloque por encima del agua
                    p.set(x, s0, z);
                    level.setBlock(p, Blocks.DIRT.defaultBlockState(), 2);
                    p.set(x, s0 + 1, z);
                    level.setBlock(p, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                    continue;
                }
                for (int y = s0; y > s0 - d; y--) {
                    p.set(x, y, z);
                    BlockState w;
                    if (frozen && y == s0) {
                        w = Blocks.ICE.defaultBlockState();
                    } else if (!frozen && y == s0 - d + 1 && d >= 1 && rnd.nextFloat() < (style == MUDDY ? 0.35f : 0.18f) && (d > 1 || y < s0)) {
                        w = Blocks.SEAGRASS.defaultBlockState();
                    } else {
                        w = Blocks.WATER.defaultBlockState();
                    }
                    level.setBlock(p, w, 2);
                    water.add(p.immutable());
                }
                p.set(x, s0 - d, z);
                BlockState under = level.getBlockState(p);
                if (bottom != null) {
                    level.setBlock(p, bottom.defaultBlockState(), 2);
                } else if (!under.isSolid() || under.is(Blocks.GRASS_BLOCK) || rnd.nextFloat() < 0.3f) {
                    float f = rnd.nextFloat();
                    level.setBlock(p, (f < 0.45f ? Blocks.DIRT : f < 0.75f ? Blocks.GRAVEL : f < 0.9f ? Blocks.CLAY : Blocks.SAND).defaultBlockState(), 2);
                }
                // Nenúfares sobre el agua quieta
                if (!frozen && d >= 1 && rnd.nextFloat() < (style == GRASSY || style == MUDDY ? 0.08f : 0.03f)) {
                    p.set(x, s0 + 1, z);
                    level.setBlock(p, Blocks.LILY_PAD.defaultBlockState(), 2);
                }
            }
        }
        // ---- Sellar: que el agua no se escape por cuevas o huecos
        for (BlockPos w : water) {
            for (BlockPos n : new BlockPos[] { w.below(), w.north(), w.south(), w.east(), w.west() }) {
                BlockState ns = level.getBlockState(n);
                if (ns.isAir() || (!ns.isSolid() && ns.getFluidState().isEmpty() && !ns.is(Blocks.SEAGRASS))) {
                    if (n.getY() <= s0) {
                        level.setBlock(n, Blocks.DIRT.defaultBlockState(), 2);
                    }
                }
            }
        }
        // ---- Decorar la orilla: rocas, musgo, hierba y helechos
        float rockChance = style == ROCKY ? 0.32f : 0.10f;
        float boulderChance = style == ROCKY ? 0.14f : 0.04f;
        float mossChance = style == MOSSY ? 0.5f : style == MUDDY ? 0.25f : 0.12f;
        for (int i = 0; i < W; i++) {
            for (int j = 0; j < W; j++) {
                int k = i * W + j;
                if (depth[k] != 0) {
                    continue;
                }
                int near = nearWater(depth, W, i, j);
                if (near == 0) {
                    continue;
                }
                int x = ox + i;
                int z = oz + j;
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
                if (top > s0 + 3) {
                    continue;
                }
                p.set(x, top, z);
                BlockState t = level.getBlockState(p);
                if (!isSoil(t) && !t.is(BlockTags.BASE_STONE_OVERWORLD)) {
                    continue;
                }
                float fall = near == 1 ? 1.0f : 0.45f;
                float r = rnd.nextFloat();
                BlockPos up = p.above();
                if (r < rockChance * fall) {
                    level.setBlock(p, ROCKS[rnd.nextInt(ROCKS.length)].defaultBlockState(), 2);
                    if (rnd.nextFloat() < boulderChance * 2.5f && level.getBlockState(up).isAir()) {
                        level.setBlock(up, ROCKS[rnd.nextInt(5)].defaultBlockState(), 2);
                    }
                } else if (r < (rockChance + mossChance) * fall) {
                    level.setBlock(p, Blocks.MOSS_BLOCK.defaultBlockState(), 2);
                    if (rnd.nextFloat() < 0.5f && level.getBlockState(up).isAir()) {
                        level.setBlock(up, Blocks.MOSS_CARPET.defaultBlockState(), 2);
                    }
                } else if (!frozen && rnd.nextFloat() < 0.35f * fall && level.getBlockState(up).isAir() && t.is(Blocks.GRASS_BLOCK)) {
                    level.setBlock(up, (rnd.nextFloat() < 0.4f ? Blocks.FERN : Blocks.SHORT_GRASS).defaultBlockState(), 2);
                }
            }
        }
        // ---- Árboles grandes propios
        double treeK = ts.get(Param.POND_TREES);
        double treeChance = size == 0 ? 0.04 * treeK : size == 1 ? 0.5 * treeK : 1.4 * treeK;
        if (!frozen && rnd.nextDouble() < treeChance) {
            int count = size == 2 ? 1 + rnd.nextInt(3) : 1;
            PondTrees trees = new PondTrees(level, ctx.origin(), rnd, temp, rain);
            for (int n = 0; n < count; n++) {
                if (island && n == 0) {
                    BlockPos base = new BlockPos(ox + R + (int) Math.round(ix), s0 + 2, oz + R + (int) Math.round(iz));
                    trees.grow(base, origin.getX(), origin.getZ(), true);
                    continue;
                }
                // En la orilla: un punto de la orilla al azar
                for (int tries = 0; tries < 30; tries++) {
                    int i = rnd.nextInt(W);
                    int j = rnd.nextInt(W);
                    if (depth[i * W + j] != 0 || nearWater(depth, W, i, j) != 1) {
                        continue;
                    }
                    int x = ox + i;
                    int z = oz + j;
                    int top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
                    if (top > s0 + 3) {
                        continue;
                    }
                    trees.grow(new BlockPos(x, top, z), origin.getX(), origin.getZ(), false);
                    break;
                }
            }
        }
        return true;
    }

    static boolean isSoil(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.GRAVEL) || s.is(BlockTags.SAND);
    }

    private static boolean touchesWater(int[] depth, int W, int i, int j) {
        return nearWater(depth, W, i, j) == 1;
    }

    // 1 si hay agua pegada (8 vecinos), 2 si hay agua a dos bloques, 0 si no
    private static int nearWater(int[] depth, int W, int i, int j) {
        int found = 0;
        for (int a = -2; a <= 2; a++) {
            for (int b = -2; b <= 2; b++) {
                int ii = i + a;
                int jj = j + b;
                if (ii < 0 || jj < 0 || ii >= W || jj >= W || depth[ii * W + jj] <= 0) {
                    continue;
                }
                if (Math.abs(a) <= 1 && Math.abs(b) <= 1) {
                    return 1;
                }
                found = 2;
            }
        }
        return found;
    }

    private static double smooth(double a, double b, double x) {
        double t = Math.max(0.0, Math.min(1.0, (x - a) / (b - a)));
        return t * t * (3.0 - 2.0 * t);
    }
}
