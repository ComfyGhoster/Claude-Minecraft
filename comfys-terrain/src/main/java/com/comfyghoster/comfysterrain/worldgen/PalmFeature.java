package com.comfyghoster.comfysterrain.worldgen;

import com.comfyghoster.comfysterrain.Config;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

// PALMERAS en playas y costas de arena de biomas cálidos o templados (de cualquier mod: va por la etiqueta de playa) y, con más
// densidad, en las faldas bajas de las islas volcánicas. Cerca del agua, sueltas o en grupitos, inclinadas hacia el mar.
// En mundos que no son Comfy's Terrain también salen si la opción "palmsEverywhere" está activada (lo está de serie)
public class PalmFeature extends Feature<NoneFeatureConfiguration> {
    public PalmFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        if (!(ctx.chunkGenerator() instanceof ComfysChunkGenerator) && !Config.PALMS_EVERYWHERE.get()) {
            return false;
        }
        WorldGenLevel level = ctx.level();
        BlockPos o = ctx.origin();
        RandomSource rnd = ctx.random();
        int x0 = o.getX() & ~15;
        int z0 = o.getZ() & ~15;
        int gy = Gen.groundY(level, o.getX(), o.getZ());
        BlockPos g = new BlockPos(o.getX(), gy, o.getZ());
        Holder<Biome> biome = level.getBiome(g);
        boolean island = biome.is(ComfysChunkGenerator.VOLCANIC_ISLAND);
        if (biome.value().getBaseTemperature() < 0.5f && !island) {
            return false; // playas frías: no
        }
        BlockState ground = level.getBlockState(g);
        if (!(ground.is(BlockTags.SAND) || island && (ground.is(BlockTags.DIRT) || ground.is(net.minecraft.world.level.block.Blocks.GRAVEL)))) {
            return false;
        }
        if (gy < TerrainEngine.SEA || gy > TerrainEngine.SEA + (island ? 14 : 6) || !level.getFluidState(g.above()).isEmpty()) {
            return false;
        }
        // Dirección hacia el agua más cercana (para inclinarse hacia el mar); sin agua a 12 bloques, no hay palmera
        double[] lean = null;
        double best = Double.MAX_VALUE;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8;
            for (int r = 3; r <= 12; r += 3) {
                int x = o.getX() + (int) Math.round(Math.cos(a) * r);
                int z = o.getZ() + (int) Math.round(Math.sin(a) * r);
                if (!Gen.inBox(x0, z0, x, z)) {
                    break;
                }
                if (!level.getFluidState(p.set(x, TerrainEngine.SEA - 1, z)).isEmpty() && level.getBlockState(p.set(x, TerrainEngine.SEA, z)).isAir()) {
                    if (r < best) {
                        best = r;
                        lean = new double[] { Math.cos(a), Math.sin(a) };
                    }
                    break;
                }
            }
        }
        if (lean == null && !island) {
            return false;
        }
        if (Gen.nearSurfaceStructure(level, x0, z0, 0)) {
            return false;
        }
        boolean ok = PalmTrees.grow(level, x0, z0, g, rnd, lean);
        if (ok) {
            Gen.record(island ? "palmera-isla" : "palmera", g.getX(), g.getY(), g.getZ());
        }
        return ok;
    }
}
