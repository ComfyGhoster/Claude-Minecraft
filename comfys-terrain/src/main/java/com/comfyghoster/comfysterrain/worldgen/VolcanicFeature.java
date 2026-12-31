package com.comfyghoster.comfysterrain.worldgen;

import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.Fluids;

// Viste las FORMACIONES VOLCÁNICAS del motor de terreno (la forma ya está hecha): pone la lava (cráteres, coladas, ríos y lagos
// del valle, fondo de los hundimientos), la sella con basalto/piedra negra para que no se derrame, obsidiana donde toca agua,
// y cambia el material de la superficie según la zona: roca volcánica, tierra quemada, playas oscuras... También pone
// columnas de basalto, fumarolas con humo y palmeras en las faldas de las islas.
// Va una vez por chunk y solo toca su chunk (más los sellos al lado, dentro de la región permitida)
public class VolcanicFeature extends Feature<NoneFeatureConfiguration> {
    private static final Block[] RIM = { Blocks.MAGMA_BLOCK, Blocks.OBSIDIAN, Blocks.BLACKSTONE, Blocks.BASALT, Blocks.BLACKSTONE, Blocks.BASALT,
            Blocks.MAGMA_BLOCK };
    private static final Block[] SLOPE = { Blocks.BASALT, Blocks.BASALT, Blocks.TUFF, Blocks.BLACKSTONE, Blocks.SMOOTH_BASALT, Blocks.STONE, Blocks.GRAVEL,
            Blocks.ANDESITE, Blocks.COARSE_DIRT };
    private static final Block[] FLOW = { Blocks.BASALT, Blocks.BASALT, Blocks.BLACKSTONE, Blocks.POLISHED_BASALT, Blocks.SMOOTH_BASALT };
    private static final Block[] BURNT = { Blocks.COARSE_DIRT, Blocks.COARSE_DIRT, Blocks.GRAVEL, Blocks.ROOTED_DIRT, Blocks.COARSE_DIRT, Blocks.TUFF };
    private static final Block[] FLOOR = { Blocks.BASALT, Blocks.BLACKSTONE, Blocks.BASALT, Blocks.COARSE_DIRT, Blocks.SMOOTH_BASALT, Blocks.GRAVEL,
            Blocks.BLACKSTONE, Blocks.TUFF, Blocks.MAGMA_BLOCK };
    private static final Block[] ASH = { Blocks.TUFF, Blocks.GRAVEL, Blocks.COARSE_DIRT, Blocks.COARSE_DIRT, Blocks.TUFF, Blocks.ANDESITE };
    private static final Block[] BEACH = { Blocks.GRAVEL, Blocks.GRAVEL, Blocks.GRAVEL, Blocks.SAND, Blocks.SAND, Blocks.BLACKSTONE, Blocks.BASALT,
            Blocks.TUFF };
    private static final Block[] MID = { Blocks.COARSE_DIRT, Blocks.TUFF, Blocks.BASALT, Blocks.ANDESITE, Blocks.GRAVEL };
    private static final Block[] PEAK = { Blocks.BASALT, Blocks.BASALT, Blocks.BLACKSTONE, Blocks.BLACKSTONE, Blocks.TUFF, Blocks.SMOOTH_BASALT,
            Blocks.GRAVEL, Blocks.MAGMA_BLOCK };

    public VolcanicFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        if (!(ctx.chunkGenerator() instanceof ComfysChunkGenerator)) {
            return false;
        }
        WorldGenLevel level = ctx.level();
        TerrainEngine engine = RiverWaterFeature.engineOf(level);
        if (engine == null || !engine.volcanics.any()) {
            return false;
        }
        int x0 = ctx.origin().getX() & ~15;
        int z0 = ctx.origin().getZ() & ~15;
        // ¿Hay algo volcánico en este chunk? (mirar 9 puntos basta: las formaciones son mucho más grandes que un chunk)
        boolean any = false;
        for (int a = 0; a <= 15 && !any; a += 5) {
            for (int b = 0; b <= 15 && !any; b += 5) {
                any = engine.column(x0 + a, z0 + b).volc != 0;
            }
        }
        if (!any) {
            return false;
        }
        boolean structure = Gen.nearSurfaceStructure(level, x0, z0, 1);
        long seed = level.getSeed();
        RandomSource rnd = ctx.random();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int x = x0 + dx;
                int z = z0 + dz;
                TerrainEngine.Column col = engine.column(x, z);
                if (col.volc == 0) {
                    continue;
                }
                int top = Gen.groundY(level, x, z);
                p.set(x, top, z);
                BlockState ts = level.getBlockState(p);
                if (!Gen.isGround(ts)) {
                    continue;
                }
                boolean wet = !level.getFluidState(p.above()).isEmpty();
                double r = Gen.rand01(seed, x, 0, z);
                // Manchas grandes de material (el mismo valor en bloques vecinos): así no sale "ruido de píxeles"
                double patch = Gen.rand01(seed, x >> 2, 7, z >> 2) * 0.6 + Gen.rand01(seed, x >> 3, 9, z >> 3) * 0.4;
                boolean lava = !structure && !Double.isNaN(col.lavaLevel) && placeLava(level, x0, z0, x, z, top, col.lavaLevel, rnd, engine);
                if (lava) {
                    continue;
                }
                switch (col.volc) {
                    case Volcanics.VOLCANO -> volcano(level, p, col, r, patch, rnd);
                    case Volcanics.ISLAND -> island(level, x0, z0, p, col, r, patch, wet, rnd);
                    case Volcanics.VALLEY -> valley(level, x0, z0, p, col, r, patch, rnd);
                    case Volcanics.PEAK -> {
                        // (el pico solitario lo viste el bioma y la nieve)
                    }
                    default -> sinkhole(level, p, col, r, rnd, top);
                }
            }
        }
        return true;
    }

    // Lava desde el suelo hasta su nivel; debajo, magma y piedra negra; a los lados, sello de basalto (u obsidiana si hay agua)
    private static boolean placeLava(WorldGenLevel level, int x0, int z0, int x, int z, int top, double lavaLevel, RandomSource rnd, TerrainEngine engine) {
        int L = (int) Math.round(lavaLevel) - 1;
        if (L < top) {
            return false;
        }
        L = Math.min(L, top + 3);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        // si hay agua encima (costa), la lava se enfría: obsidiana
        if (!level.getFluidState(p.set(x, L + 1, z)).isEmpty()) {
            Gen.set(level, p.set(x, top, z), rnd.nextFloat() < 0.6f ? Blocks.OBSIDIAN : Blocks.MAGMA_BLOCK);
            return true;
        }
        for (int y = top; y <= L; y++) {
            level.setBlock(p.set(x, y, z), Blocks.LAVA.defaultBlockState(), 2);
        }
        Gen.set(level, p.set(x, top - 1, z), rnd.nextFloat() < 0.35f ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE);
        for (int y = top; y <= L; y++) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int nx = x + d.getStepX();
                int nz = z + d.getStepZ();
                if (!Gen.inBox(x0, z0, nx, nz)) {
                    continue;
                }
                p.set(nx, y, nz);
                BlockState s = level.getBlockState(p);
                if (s.is(Blocks.LAVA)) {
                    continue;
                }
                // (si el vecino también va a tener lava a esta altura, no se sella: se le taparía la suya)
                double nl = engine.column(nx, nz).lavaLevel;
                if (!Double.isNaN(nl) && (int) Math.round(nl) - 1 >= y) {
                    continue;
                }
                if (s.getFluidState().is(Fluids.WATER) || s.getFluidState().is(Fluids.FLOWING_WATER)) {
                    Gen.set(level, p, Blocks.OBSIDIAN);
                } else if (s.isAir() || s.canBeReplaced() || Gen.isFlammableDeco(s)) {
                    Gen.set(level, p, rnd.nextFloat() < 0.6f ? Blocks.BASALT : Blocks.BLACKSTONE);
                }
            }
        }
        // Encima de la lava no queda nada que arda
        for (int y = L + 1; y <= L + 4; y++) {
            BlockState s = level.getBlockState(p.set(x, y, z));
            if (Gen.isFlammableDeco(s) || s.is(Blocks.SNOW)) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
            }
        }
        return true;
    }

    private static void surface(WorldGenLevel level, BlockPos.MutableBlockPos p, Block b, int depth) {
        int y = p.getY();
        for (int i = 0; i < depth; i++) {
            p.setY(y - i);
            BlockState s = level.getBlockState(p);
            if (!Gen.isGround(s) || s.is(Blocks.OBSIDIAN)) {
                break;
            }
            BlockState n = b.defaultBlockState();
            if (b == Blocks.BASALT || b == Blocks.POLISHED_BASALT) {
                n = n.setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
            }
            level.setBlock(p, n, 2);
            if (b == Blocks.COARSE_DIRT || b == Blocks.ROOTED_DIRT || b == Blocks.GRAVEL || b == Blocks.SAND) {
                b = b == Blocks.SAND ? Blocks.SANDSTONE : Blocks.DIRT;
                if (b == Blocks.DIRT && i >= 1) {
                    break;
                }
            }
        }
        p.setY(y);
        // lo que había encima (hierba, flores) ya no pega sobre roca
        BlockPos up = p.above();
        BlockState s = level.getBlockState(up);
        if (!s.isAir() && s.canBeReplaced() && s.getFluidState().isEmpty()) {
            level.setBlock(up, Blocks.AIR.defaultBlockState(), 2);
        }
    }

    private static Block byPatch(Block[] arr, double patch, double r) {
        int i = (int) ((patch * 0.75 + r * 0.25) * arr.length);
        return arr[Math.max(0, Math.min(arr.length - 1, i))];
    }

    private static void fumarole(WorldGenLevel level, BlockPos.MutableBlockPos p) {
        if (level.getBlockState(p.above()).isAir()) {
            level.setBlock(p, ComfysWorldgen.FUMAROLE.get().defaultBlockState(), 2);
        }
    }

    private void volcano(WorldGenLevel level, BlockPos.MutableBlockPos p, TerrainEngine.Column col, double r, double patch, RandomSource rnd) {
        double d = col.volcD;
        double cr = col.volcCrater;
        if (d < cr * 1.4) {
            surface(level, p, byPatch(RIM, patch, r), 3);
            if (r < 0.02) {
                fumarole(level, p);
            }
        } else if (col.volcFlow >= 1.0) {
            surface(level, p, r < 0.45 ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE, 2);
        } else if (col.volcFlow > 0.0) {
            surface(level, p, byPatch(FLOW, patch, r), 3);
        } else if (d < 0.78) {
            surface(level, p, byPatch(SLOPE, patch, r), 3);
            if (r < 0.004) {
                fumarole(level, p);
            }
        } else if (r < 1.0 - Gen.smooth(0.8, 1.2, d)) {
            Block b = byPatch(BURNT, patch, r);
            surface(level, p, b, 2);
            if (r < 0.03 && b == Blocks.COARSE_DIRT) {
                level.setBlock(p.above(), Blocks.DEAD_BUSH.defaultBlockState(), 2);
            }
        }
    }

    private void island(WorldGenLevel level, int x0, int z0, BlockPos.MutableBlockPos p, TerrainEngine.Column col, double r, double patch, boolean wet,
            RandomSource rnd) {
        int top = p.getY();
        double rel = (top - TerrainEngine.SEA) / Math.max(1.0, col.volcH);
        double d = col.volcD;
        if (d < col.volcCrater * 1.5) {
            surface(level, p, byPatch(RIM, patch, r), 3);
            if (r < 0.015) {
                fumarole(level, p);
            }
            return;
        }
        if (col.volcFlow >= 1.0 && rel > 0.02) {
            surface(level, p, r < 0.4 ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE, 2);
            return;
        }
        if (col.volcFlow > 0.0 && rel > -0.05) {
            surface(level, p, top <= TerrainEngine.SEA + 1 && r < 0.4 ? Blocks.OBSIDIAN : byPatch(FLOW, patch, r), 3);
            return;
        }
        if (top <= TerrainEngine.SEA + 2) {
            // Playa oscura: grava, algo de arena, piedra negra y basalto
            surface(level, p, byPatch(BEACH, patch, r), 3);
            return;
        }
        if (rel > 0.58) {
            surface(level, p, byPatch(PEAK, patch, r), 3);
            if (r < 0.006) {
                fumarole(level, p);
            }
        } else if (rel > 0.34) {
            // Zona media: roca volcánica con hierba rala (las manchas de hierba se quedan)
            double rock = Gen.smooth(0.34, 0.58, rel);
            if (patch < 0.3 + 0.6 * rock) {
                surface(level, p, byPatch(MID, patch, r), 2);
            }
        } else if (rel < 0.2 && r < 0.0025 && level.getBlockState(p).is(BlockTags.DIRT)) {
            // Faldas bajas: palmeras (además de la jungla del bioma)
            PalmTrees.grow(level, x0, z0, p.immutable(), rnd, null);
        }
    }

    private void valley(WorldGenLevel level, int x0, int z0, BlockPos.MutableBlockPos p, TerrainEngine.Column col, double r, double patch,
            RandomSource rnd) {
        double d = col.volcD;
        if (d < 0.98) {
            Block b = byPatch(FLOOR, patch, r);
            surface(level, p, b, 3);
            if (d < 0.85 && r < 0.0045) {
                basaltColumn(level, x0, z0, p.immutable(), rnd);
            } else if (r > 0.996) {
                fumarole(level, p);
            } else if (d > 0.6 && r > 0.994 && r < 0.996) {
                PalmTrees.deadTree(level, x0, z0, p.immutable().above(), rnd);
            }
        } else if (r < 1.0 - Gen.smooth(0.98, 1.3, d) * 0.9) {
            // Borde de ceniza
            surface(level, p, byPatch(ASH, patch, r), 2);
            if (r < 0.02) {
                level.setBlock(p.above(), Blocks.DEAD_BUSH.defaultBlockState(), 2);
            }
        }
    }

    // Columna de basalto (como las de los deltas) con remate pulido; a veces de 2x2
    private static void basaltColumn(WorldGenLevel level, int x0, int z0, BlockPos base, RandomSource rnd) {
        int h = 3 + rnd.nextInt(8);
        boolean wide = rnd.nextFloat() < 0.35f;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        BlockState basalt = Blocks.BASALT.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
        BlockState polished = Blocks.POLISHED_BASALT.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
        for (int i = 0; i < (wide ? 2 : 1); i++) {
            for (int j = 0; j < (wide ? 2 : 1); j++) {
                int x = base.getX() + i;
                int z = base.getZ() + j;
                if (!Gen.inBox(x0, z0, x, z)) {
                    continue;
                }
                int hh = h - (i + j) * rnd.nextInt(3);
                for (int y = 1; y <= hh; y++) {
                    p.set(x, base.getY() + y, z);
                    if (!Gen.isSoft(level.getBlockState(p))) {
                        break;
                    }
                    level.setBlock(p, y == hh ? polished : basalt, 2);
                }
            }
        }
    }

    private void sinkhole(WorldGenLevel level, BlockPos.MutableBlockPos p, TerrainEngine.Column col, double r, RandomSource rnd, int top) {
        double d = col.volcD;
        if (d < 1.08) {
            // Paredes: piedra con vetas de obsidiana y piedra negra donde la roca queda al aire
            int floor = (int) Math.floor(col.volcTop - col.volcH) - 1;
            int ceiling = (int) Math.ceil(col.volcTop) + 1;
            BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
            for (int y = Math.max(floor, level.getMinBuildHeight() + 1); y <= Math.min(top, ceiling); y++) {
                q.set(p.getX(), y, p.getZ());
                BlockState s = level.getBlockState(q);
                if (!Gen.isGround(s)) {
                    continue;
                }
                boolean open = false;
                for (Direction dir : Direction.Plane.HORIZONTAL) {
                    if (level.getBlockState(q.relative(dir)).isAir()) {
                        open = true;
                        break;
                    }
                }
                if (open || y == top) {
                    double v = Gen.rand01(level.getSeed(), p.getX(), y, p.getZ());
                    Block b = v < 0.3 ? Blocks.OBSIDIAN : v < 0.45 ? Blocks.BLACKSTONE : v < 0.5 ? Blocks.MAGMA_BLOCK : v < 0.62 ? Blocks.TUFF : Blocks.STONE;
                    level.setBlock(q, b.defaultBlockState(), 2);
                }
            }
        } else if (d < 1.38 && r < 0.6) {
            // Borde agrietado
            Block b = r < 0.14 ? Blocks.MAGMA_BLOCK : r < 0.28 ? Blocks.COBBLESTONE : r < 0.4 ? Blocks.GRAVEL : Blocks.COARSE_DIRT;
            surface(level, p, b, 2);
        }
    }
}
