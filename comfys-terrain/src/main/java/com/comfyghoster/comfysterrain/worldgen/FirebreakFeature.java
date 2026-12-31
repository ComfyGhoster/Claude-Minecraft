package com.comfyghoster.comfysterrain.worldgen;

import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

// CORTAFUEGOS: va al final de la generación (después de árboles y plantas). Donde hay lava del motor de terreno cerca (a 5
// bloques o menos), en el interior de los valles de lava, en los conos de los volcanes y en lo alto de las islas volcánicas,
// quita troncos, hojas y plantas. Así la lava nunca prende un bosque al cargar el mundo
public class FirebreakFeature extends Feature<NoneFeatureConfiguration> {
    public FirebreakFeature(Codec<NoneFeatureConfiguration> codec) {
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
        boolean any = false;
        for (int a = -5; a <= 20 && !any; a += 5) {
            for (int b = -5; b <= 20 && !any; b += 5) {
                any = engine.column(x0 + a, z0 + b).volc != 0;
            }
        }
        if (!any) {
            return false;
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int x = x0 + dx;
                int z = z0 + dz;
                if (!needsClearing(engine, x, z)) {
                    continue;
                }
                int ground = Gen.groundY(level, x, z);
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
                for (int y = ground + 1; y <= top; y++) {
                    if (Gen.isFlammableDeco(level.getBlockState(p.set(x, y, z)))) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
        }
        return true;
    }

    private static boolean needsClearing(TerrainEngine engine, int x, int z) {
        TerrainEngine.Column c = engine.column(x, z);
        switch (c.volc) {
            case Volcanics.VALLEY -> {
                if (c.volcD < 1.0) {
                    return true;
                }
            }
            case Volcanics.VOLCANO -> {
                if (c.volcD < 0.9) {
                    return true;
                }
            }
            case Volcanics.SINKHOLE -> {
                if (c.volcD < 1.3) {
                    return true;
                }
            }
            case Volcanics.ISLAND -> {
                if (c.height > TerrainEngine.SEA + c.volcH * 0.45 || c.volcFlow > 0.0) {
                    return true;
                }
            }
            default -> {
                return false;
            }
        }
        for (int i = -5; i <= 5; i += 5) {
            for (int j = -5; j <= 5; j += 5) {
                if (!Double.isNaN(engine.column(x + i, z + j).lavaLevel)) {
                    return true;
                }
            }
        }
        return false;
    }
}
