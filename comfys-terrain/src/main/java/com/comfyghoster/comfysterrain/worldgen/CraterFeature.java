package com.comfyghoster.comfysterrain.worldgen;

import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

// Viste la SUPERFICIE de los cráteres (la forma ya la hizo el motor de terreno): piedra fracturada en el borde, fondo de grava,
// tierra quemada alrededor de los recientes y, a veces, un núcleo de magma/basalto con algo de mineral en el centro.
// Va una vez por chunk y solo toca las columnas de su propio chunk
public class CraterFeature extends Feature<NoneFeatureConfiguration> {
    private static final Block[] RIM_ROCKS = { Blocks.STONE, Blocks.ANDESITE, Blocks.COBBLESTONE, Blocks.TUFF, Blocks.STONE, Blocks.GRAVEL };
    private static final Block[] OLD_ROCKS = { Blocks.MOSSY_COBBLESTONE, Blocks.STONE, Blocks.ANDESITE, Blocks.MOSS_BLOCK };
    private static final Block[] FLOOR_RECENT = { Blocks.COARSE_DIRT, Blocks.GRAVEL, Blocks.COBBLESTONE, Blocks.STONE, Blocks.COARSE_DIRT, Blocks.TUFF };
    private static final Block[] ORES = { Blocks.IRON_ORE, Blocks.COPPER_ORE, Blocks.COAL_ORE, Blocks.RAW_IRON_BLOCK };

    public CraterFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        if (!(ctx.chunkGenerator() instanceof ComfysChunkGenerator)) {
            return false;
        }
        WorldGenLevel level = ctx.level();
        TerrainEngine engine = RiverWaterFeature.engineOf(level);
        if (engine == null) {
            return false;
        }
        int x0 = ctx.origin().getX() & ~15;
        int z0 = ctx.origin().getZ() & ~15;
        RandomSource rnd = ctx.random();
        boolean any = false;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int x = x0 + dx;
                int z = z0 + dz;
                TerrainEngine.Column col = engine.column(x, z);
                if (Double.isNaN(col.crater)) {
                    continue;
                }
                double d = col.crater;
                int y = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
                p.set(x, y, z);
                BlockState top = level.getBlockState(p);
                if (!isGround(top)) {
                    continue;
                }
                boolean underwater = !level.getFluidState(p.above()).isEmpty();
                any = true;
                switch (col.craterType) {
                    case 0 -> {
                        // Viejo: hierba, con alguna roca musgosa asomando en el borde
                        if (d > 0.75 && d < 1.15 && rnd.nextFloat() < 0.22) {
                            set(level, p, pick(OLD_ROCKS, rnd));
                        }
                    }
                    case 1 -> {
                        if (d < 0.8) {
                            set(level, p, rnd.nextFloat() < 0.1 ? Blocks.COBBLESTONE : Blocks.GRAVEL);
                            set(level, p.move(0, -1, 0), Blocks.GRAVEL);
                        } else if (d < 1.15 && rnd.nextFloat() < 0.5) {
                            set(level, p, pick(RIM_ROCKS, rnd));
                        }
                    }
                    case 2 -> {
                        if (underwater) {
                            float f = rnd.nextFloat();
                            set(level, p, f < 0.45 ? Blocks.GRAVEL : f < 0.7 ? Blocks.CLAY : f < 0.85 ? Blocks.SAND : Blocks.MUD);
                        } else if (d > 0.8 && d < 1.15 && rnd.nextFloat() < 0.35) {
                            set(level, p, pick(RIM_ROCKS, rnd));
                        }
                    }
                    default -> {
                        // Reciente: tierra quemada alrededor, fondo fracturado y un núcleo raro en el centro
                        if (d < 0.14) {
                            Block core = rnd.nextFloat() < 0.5 ? Blocks.MAGMA_BLOCK : (rnd.nextFloat() < 0.5 ? Blocks.BASALT : Blocks.BLACKSTONE);
                            set(level, p, core);
                            set(level, p.move(0, -1, 0), rnd.nextFloat() < 0.35 ? pick(ORES, rnd) : Blocks.BASALT);
                        } else if (d < 0.85) {
                            set(level, p, d < 0.3 && rnd.nextFloat() < 0.08 ? pick(ORES, rnd) : pick(FLOOR_RECENT, rnd));
                        } else if (d < 1.1 && rnd.nextFloat() < 0.6) {
                            set(level, p, pick(RIM_ROCKS, rnd));
                        } else if (rnd.nextFloat() < (1.25 - d) * 3.0) {
                            set(level, p, Blocks.COARSE_DIRT);
                        }
                    }
                }
            }
        }
        return any;
    }

    private static boolean isGround(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(Blocks.GRASS_BLOCK) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.SAND)
                || s.is(Blocks.GRAVEL) || s.is(Blocks.SNOW_BLOCK);
    }

    private static Block pick(Block[] arr, RandomSource rnd) {
        return arr[rnd.nextInt(arr.length)];
    }

    private static void set(WorldGenLevel level, BlockPos p, Block b) {
        level.setBlock(p, b.defaultBlockState(), 2);
    }
}
