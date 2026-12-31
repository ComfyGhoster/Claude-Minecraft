package com.comfyghoster.comfysterrain.worldgen;

import javax.annotation.Nullable;

import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.Fluids;

// Llena de agua los ríos y lagos que van POR ENCIMA del nivel del mar (los de montaña). Los que van al nivel del mar ya los llena
// Minecraft solo (el "acuífero" pone agua en todo hueco bajo y=63). Se ejecuta una vez por chunk, en el paso "lakes" (antes de los
// árboles y la hierba), y solo en mundos Comfy's Terrain.
// Para que el agua no se escape del cauce: en cada altura solo se pone agua si los 4 vecinos son sólidos o también son cauce con
// el agua igual de alta o más. Donde el nivel baja de un cauce al siguiente queda un pequeño rápido (el agua cae un bloque).
public class RiverWaterFeature extends Feature<NoneFeatureConfiguration> {
    public RiverWaterFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        if (!(ctx.chunkGenerator() instanceof ComfysChunkGenerator)) {
            return false;
        }
        WorldGenLevel level = ctx.level();
        TerrainEngine engine = engineOf(level);
        if (engine == null) {
            return false;
        }
        int x0 = (ctx.origin().getX() >> 4) << 4;
        int z0 = (ctx.origin().getZ() >> 4) << 4;
        // Niveles de agua del chunk y un borde de 1 (vecinos): entero = primer bloque SIN agua; MIN = sin cauce
        int[] lv = new int[18 * 18];
        boolean any = false;
        for (int a = 0; a < 18; a++) {
            for (int b = 0; b < 18; b++) {
                TerrainEngine.Column c = engine.column(x0 + a - 1, z0 + b - 1);
                int l = Integer.MIN_VALUE;
                if (!Double.isNaN(c.waterLevel)) {
                    l = (int) Math.floor(c.waterLevel);
                    if (l > TerrainEngine.SEA && a >= 1 && a <= 16 && b >= 1 && b <= 16) {
                        any = true;
                    }
                }
                lv[a * 18 + b] = l;
            }
        }
        if (!any) {
            return false;
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos np = new BlockPos.MutableBlockPos();
        BlockState water = Blocks.WATER.defaultBlockState();
        boolean placed = false;
        for (int a = 1; a <= 16; a++) {
            for (int b = 1; b <= 16; b++) {
                int l = lv[a * 18 + b];
                if (l <= TerrainEngine.SEA) {
                    continue;
                }
                int x = x0 + a - 1;
                int z = z0 + b - 1;
                int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z);
                for (int y = floor; y < l; y++) {
                    pos.set(x, y, z);
                    BlockState here = level.getBlockState(pos);
                    if (!here.isAir() && !here.is(Blocks.WATER)) {
                        // (algo sólido en medio, por ejemplo una roca: se sigue por encima)
                        continue;
                    }
                    if (!contained(level, lv, a, b, x, y, z, np)) {
                        break;
                    }
                    level.setBlock(pos, water, 2);
                    placed = true;
                    if (y == l - 1) {
                        level.scheduleTick(pos, Fluids.WATER, 0);
                    }
                }
            }
        }
        return placed;
    }

    // ¿El agua en (x, y, z) se quedaría quieta? Mira los 4 vecinos
    private static boolean contained(WorldGenLevel level, int[] lv, int a, int b, int x, int y, int z, BlockPos.MutableBlockPos np) {
        int[][] dirs = { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } };
        for (int[] d : dirs) {
            int nl = lv[(a + d[0]) * 18 + (b + d[1])];
            if (nl > y) {
                continue;
            }
            np.set(x + d[0], y, z + d[1]);
            BlockState s = level.getBlockState(np);
            boolean ok = s.is(Blocks.WATER) || (!s.isAir() && !s.canBeReplaced() && s.getFluidState().isEmpty());
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    // El motor del mundo: está dentro del router del generador (lo preparó Minecraft con la semilla)
    @Nullable
    static TerrainEngine engineOf(WorldGenLevel level) {
        return TerrainEngine.fromRouter(level.getLevel().getChunkSource().randomState().router());
    }
}
