package com.comfyghoster.comfysterrain.worldgen;

import com.comfyghoster.comfysterrain.Config;
import com.comfyghoster.comfysterrain.worldgen.TerrainSettings.Param;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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

// CHARCO DE LAVA de superficie (pequeño o mediano): un hoyo de forma irregular con lava, borde de basalto, piedra negra, magma y
// toba (obsidiana si al lado hay agua), alrededor tierra gruesa quemada, arbustos secos, una fumarola humeante y a veces un
// árbol muerto. Va al FINAL de la generación (después de los árboles) para poder:
//   - no ponerse en bosques (si hay troncos cerca, no se pone: así no hay incendios),
//   - quitar hierba alta, flores y hojas sueltas alrededor (cortafuegos de tierra y piedra).
// Tampoco se pone en el agua, en la nieve, en pendientes ni cerca de aldeas
public class LavaPoolFeature extends Feature<NoneFeatureConfiguration> {
    private static final Block[] RIM = { Blocks.BASALT, Blocks.BLACKSTONE, Blocks.MAGMA_BLOCK, Blocks.TUFF, Blocks.BASALT, Blocks.BLACKSTONE,
            Blocks.SMOOTH_BASALT };
    private static final Block[] AROUND = { Blocks.COARSE_DIRT, Blocks.COARSE_DIRT, Blocks.GRAVEL, Blocks.ROOTED_DIRT, Blocks.TUFF };

    public LavaPoolFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        double amount;
        if (ctx.chunkGenerator() instanceof ComfysChunkGenerator) {
            TerrainEngine engine = RiverWaterFeature.engineOf(level);
            amount = engine != null ? engine.settings.get(Param.LAVA_POOLS) : 1.0;
        } else {
            if (!Config.LAVA_POOLS_EVERYWHERE.get()) {
                return false;
            }
            amount = 1.0;
        }
        RandomSource rnd = ctx.random();
        if (rnd.nextDouble() >= amount * 0.5) {
            return false;
        }
        int x0 = ctx.origin().getX() & ~15;
        int z0 = ctx.origin().getZ() & ~15;
        int cx = x0 + 8;
        int cz = z0 + 8;
        if (level.getBiome(new BlockPos(cx, 64, cz)).value().getBaseTemperature() < 0.3f || Gen.nearSurfaceStructure(level, x0, z0, 1)) {
            return false;
        }
        boolean medium = rnd.nextFloat() < 0.4f;
        double radius = medium ? 4.0 + rnd.nextDouble() * 2.0 : 2.0 + rnd.nextDouble() * 1.6;
        int R = Math.min(23, (int) Math.ceil(radius * 1.32 * 2.6));
        int y0 = Gen.groundY(level, cx, cz);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        if (y0 <= TerrainEngine.SEA || !level.getFluidState(p.set(cx, y0 + 1, cz)).isEmpty()) {
            return false;
        }
        // Forma: un círculo deformado con dos "ondas" al azar
        double ph1 = rnd.nextDouble() * 6.28, ph2 = rnd.nextDouble() * 6.28;
        double k1 = 0.18 + rnd.nextDouble() * 0.12, k2 = 0.08 + rnd.nextDouble() * 0.08;
        // Comprobaciones: terreno casi llano, suelo natural, sin agua ni troncos cerca
        for (int dx = -R; dx <= R; dx++) {
            for (int dz = -R; dz <= R; dz++) {
                double d = dist(dx, dz, radius, ph1, ph2, k1, k2);
                if (d > 2.6) {
                    continue;
                }
                int x = cx + dx, z = cz + dz;
                int g = Gen.groundY(level, x, z);
                if (d < 1.4 && (Math.abs(g - y0) > 2 || !Gen.isGround(level.getBlockState(p.set(x, g, z))))) {
                    return false;
                }
                if (!level.getFluidState(p.set(x, g + 1, z)).isEmpty()) {
                    return false;
                }
                int topY = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
                for (int y = g + 1; y <= Math.min(topY, g + 12); y++) {
                    if (level.getBlockState(p.set(x, y, z)).is(BlockTags.LOGS)) {
                        return false; // bosque: aquí no
                    }
                }
            }
        }
        // Hoyo con lava
        for (int dx = -R; dx <= R; dx++) {
            for (int dz = -R; dz <= R; dz++) {
                double d = dist(dx, dz, radius, ph1, ph2, k1, k2);
                if (d > 2.6) {
                    continue;
                }
                int x = cx + dx, z = cz + dz;
                int g = Gen.groundY(level, x, z);
                double r = rnd.nextDouble();
                // Primero, cortafuegos: fuera hojas y plantas en todo el entorno
                int topY = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
                for (int y = g + 1; y <= topY; y++) {
                    if (Gen.isFlammableDeco(level.getBlockState(p.set(x, y, z)))) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
                if (d < 1.0) {
                    int depth = 1 + (int) Math.round((1.0 - d * d) * (medium ? 2.4 : 1.3));
                    int surf = y0 - 1; // la lava queda un bloque por debajo del suelo de alrededor
                    for (int y = g; y > surf; y--) {
                        level.setBlock(p.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                    }
                    for (int y = surf; y > surf - depth; y--) {
                        level.setBlock(p.set(x, y, z), Blocks.LAVA.defaultBlockState(), 2);
                    }
                    level.setBlock(p.set(x, surf - depth, z), (r < 0.4 ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE).defaultBlockState(), 2);
                    // Sello alrededor de la lava (por si el borde está más bajo)
                    for (int y = surf; y > surf - depth; y--) {
                        for (Direction dir : Direction.Plane.HORIZONTAL) {
                            p.set(x + dir.getStepX(), y, z + dir.getStepZ());
                            BlockState s = level.getBlockState(p);
                            if (s.is(Blocks.LAVA)) {
                                continue;
                            }
                            if (!s.getFluidState().isEmpty()) {
                                level.setBlock(p, Blocks.OBSIDIAN.defaultBlockState(), 2);
                            } else if (s.isAir() || s.canBeReplaced()) {
                                level.setBlock(p, Gen.pick(RIM, rnd).defaultBlockState(), 2);
                            }
                        }
                    }
                } else if (d < 1.45) {
                    // Borde: roca volcánica, rebajada al nivel de la lava en algunos puntos
                    Block b = Gen.pick(RIM, rnd);
                    if (r < 0.15 && hasWaterNear(level, x, g, z)) {
                        b = Blocks.OBSIDIAN;
                    }
                    level.setBlock(p.set(x, g, z), b.defaultBlockState(), 2);
                    if (r < 0.25) {
                        level.setBlock(p.set(x, g - 1, z), Blocks.MAGMA_BLOCK.defaultBlockState(), 2);
                    }
                } else if (r < 1.0 - Gen.smooth(1.45, 2.6, d)) {
                    // Alrededor: tierra quemada, arbustos secos y alguna piedra
                    BlockState top = level.getBlockState(p.set(x, g, z));
                    if (top.is(BlockTags.DIRT) || top.is(BlockTags.SAND) || top.is(Blocks.GRAVEL)) {
                        Block b = Gen.pick(AROUND, rnd);
                        level.setBlock(p, b.defaultBlockState(), 2);
                        if (rnd.nextFloat() < 0.08f && b != Blocks.TUFF && b != Blocks.GRAVEL) {
                            level.setBlock(p.set(x, g + 1, z), Blocks.DEAD_BUSH.defaultBlockState(), 2);
                        }
                    }
                }
            }
        }
        // Fumarola en el borde (humo sin trucos) y, a veces, un árbol muerto algo apartado
        for (int i = 0; i < (medium ? 2 : 1); i++) {
            double a = rnd.nextDouble() * 6.28;
            int x = cx + (int) Math.round(Math.cos(a) * radius * 1.2);
            int z = cz + (int) Math.round(Math.sin(a) * radius * 1.2);
            int g = Gen.groundY(level, x, z);
            if (level.getBlockState(p.set(x, g + 1, z)).isAir() && Gen.isGround(level.getBlockState(p.set(x, g, z)))) {
                level.setBlock(p.set(x, g, z), ComfysWorldgen.FUMAROLE.get().defaultBlockState(), 2);
            }
        }
        Gen.record("charco-lava", cx, y0, cz);
        if (rnd.nextFloat() < 0.5f) {
            double a = rnd.nextDouble() * 6.28;
            double dd = radius + 4.0 + rnd.nextDouble() * 2.0;
            int x = cx + (int) Math.round(Math.cos(a) * dd);
            int z = cz + (int) Math.round(Math.sin(a) * dd);
            int g = Gen.groundY(level, x, z);
            if (Gen.isGround(level.getBlockState(p.set(x, g, z)))) {
                level.setBlock(p, Blocks.COARSE_DIRT.defaultBlockState(), 2);
                PalmTrees.deadTree(level, x0, z0, new BlockPos(x, g + 1, z), rnd);
            }
        }
        return true;
    }

    private static double dist(int dx, int dz, double radius, double ph1, double ph2, double k1, double k2) {
        double a = Math.atan2(dz, dx);
        double w = 1.0 + k1 * Math.sin(2 * a + ph1) + k2 * Math.sin(3 * a + ph2);
        return Math.sqrt(dx * dx + dz * dz) / (radius * w);
    }

    private static boolean hasWaterNear(WorldGenLevel level, int x, int y, int z) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (!level.getFluidState(new BlockPos(x + d.getStepX(), y, z + d.getStepZ())).isEmpty()) {
                return true;
            }
        }
        return false;
    }
}
