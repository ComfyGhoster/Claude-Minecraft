package com.comfyghoster.comfysterrain.worldgen;

import com.comfyghoster.comfysterrain.worldgen.noise.Noise2;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

// MESETA DE SABANA (sustituye a las badlands en Comfy's Terrain): al terreno le da TERRAZAS naturales (escalones de 3 a 7
// bloques que siguen las curvas de nivel, solo en algunas zonas; en otras quedan lomas suaves) y lo viste:
//   - arriba: manchas de hierba dorada (el tinte del bioma), tierra roja (arena roja, terracota naranja), tierra gruesa y
//     barro seco, nunca un solo color plano;
//   - en las caras de los escalones y farallones: terracota a bandas de colores cálidos (naranja, rojo, ocre, marrón y alguna
//     blanca), con algo de arenisca roja.
// Solo baja el terreno (quita bloques), nunca lo sube: así nada flota. Trabaja en su chunk
public class SavannaMesaFeature extends Feature<NoneFeatureConfiguration> {
    private static final Noise2 AREA = new Noise2(0x5AFA_A11L);
    private static final Noise2 STEP = new Noise2(0x5AFA_A12L);
    private static final Noise2 SOIL = new Noise2(0x5AFA_A13L);
    private static final Noise2 SOIL2 = new Noise2(0x5AFA_A14L);
    private static final Block[] BANDS = { Blocks.ORANGE_TERRACOTTA, Blocks.TERRACOTTA, Blocks.RED_TERRACOTTA, Blocks.ORANGE_TERRACOTTA,
            Blocks.YELLOW_TERRACOTTA, Blocks.BROWN_TERRACOTTA, Blocks.TERRACOTTA, Blocks.RED_SANDSTONE, Blocks.ORANGE_TERRACOTTA, Blocks.WHITE_TERRACOTTA,
            Blocks.RED_TERRACOTTA, Blocks.SMOOTH_RED_SANDSTONE };

    public SavannaMesaFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    // Altura de la terraza para un suelo a altura y (función fija: la misma en todos los chunks)
    static int terrace(int x, int z, int y) {
        double area = Gen.smooth(-0.05, 0.3, AREA.fbm(x / 260.0, z / 260.0, 2));
        if (area <= 0.0 || y <= TerrainEngine.SEA + 1) {
            return y;
        }
        double step = 3.0 + 4.0 * (0.5 + 0.5 * STEP.sample(x / 140.0, z / 140.0));
        double q = Math.floor(y / step) * step;
        double f = (y - q) / step;
        double ty = q + step * f * f * f;
        return (int) Math.floor(y - area * (y - ty));
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        if (!(ctx.chunkGenerator() instanceof ComfysChunkGenerator)) {
            return false;
        }
        WorldGenLevel level = ctx.level();
        int x0 = ctx.origin().getX() & ~15;
        int z0 = ctx.origin().getZ() & ~15;
        boolean here = false;
        for (int a = 0; a <= 16 && !here; a += 8) {
            for (int b = 0; b <= 16 && !here; b += 8) {
                int xx = x0 + Math.min(a, 15), zz = z0 + Math.min(b, 15);
                here = level.getBiome(new BlockPos(xx, Gen.groundY(level, xx, zz), zz)).is(ComfysChunkGenerator.SAVANNA_MESA);
            }
        }
        if (!here) {
            return false;
        }
        long seed = level.getSeed();
        // Alturas originales (con un borde de 1) y las nuevas
        int[] orig = new int[18 * 18];
        int[] neu = new int[18 * 18];
        boolean[] wet = new boolean[18 * 18];
        boolean[] natural = new boolean[18 * 18];
        java.util.Arrays.fill(natural, true);
        TerrainEngine engine = RiverWaterFeature.engineOf(level);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 18; i++) {
            for (int j = 0; j < 18; j++) {
                int x = x0 + i - 1, z = z0 + j - 1;
                int g = Gen.groundY(level, x, z);
                orig[i * 18 + j] = g;
                if (engine != null && g > engine.column(x, z).height + 4) {
                    natural[i * 18 + j] = false; // (un pilar o un arco: no es terreno, no se toca)
                }
                wet[i * 18 + j] = !level.getFluidState(p.set(x, g + 1, z)).isEmpty();
                neu[i * 18 + j] = wet[i * 18 + j] || !natural[i * 18 + j] ? g : terrace(x, z, g);
            }
        }
        boolean any = false;
        for (int i = 1; i < 17; i++) {
            for (int j = 1; j < 17; j++) {
                int k = i * 18 + j;
                int x = x0 + i - 1, z = z0 + j - 1;
                if (!level.getBiome(p.set(x, orig[k], z)).is(ComfysChunkGenerator.SAVANNA_MESA)) {
                    continue;
                }
                int g = orig[k];
                int top = neu[k];
                BlockState ts = level.getBlockState(p.set(x, g, z));
                if (!Gen.isGround(ts) || wet[k] || !natural[k]) {
                    continue;
                }
                any = true;
                // Rebajar (terrazas)
                for (int y = g; y > top; y--) {
                    level.setBlock(p.set(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                }
                BlockState above = level.getBlockState(p.set(x, g + 1, z));
                if (top < g && !above.isAir() && above.canBeReplaced()) {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                }
                // Caída hasta el vecino más bajo: esa parte es "cara" de escalón o farallón
                int low = Math.min(Math.min(neu[k - 18], neu[k + 18]), Math.min(neu[k - 1], neu[k + 1]));
                int face = top - low;
                if (face >= 2) {
                    for (int y = top - 1; y > low - 1 && y > top - 40; y--) {
                        BlockState s = level.getBlockState(p.set(x, y, z));
                        if (Gen.isGround(s)) {
                            double wob = SOIL.sample(x / 30.0, z / 30.0) * 1.5;
                            level.setBlock(p, BANDS[Math.floorMod((int) Math.floor((y + wob) / 1.6), BANDS.length)].defaultBlockState(), 2);
                        }
                    }
                }
                // Superficie en manchas
                double n = SOIL.fbm(x / 22.0, z / 22.0, 2) + 0.35 * SOIL2.sample(x / 7.0, z / 7.0);
                double r = Gen.rand01(seed, x, 3, z);
                Block b;
                if (face >= 3 && r < 0.5) {
                    b = BANDS[Math.floorMod((int) Math.floor(top / 1.6), BANDS.length)];
                } else if (n > 0.38) {
                    b = Blocks.RED_SAND;
                } else if (n > 0.24) {
                    b = r < 0.5 ? Blocks.ORANGE_TERRACOTTA : Blocks.COARSE_DIRT;
                } else if (n < -0.45) {
                    b = r < 0.6 ? Blocks.COARSE_DIRT : Blocks.PACKED_MUD;
                } else {
                    b = Blocks.GRASS_BLOCK;
                }
                level.setBlock(p.set(x, top, z), b.defaultBlockState(), 2);
                if (b != Blocks.GRASS_BLOCK) {
                    BlockState under = level.getBlockState(p.set(x, top - 1, z));
                    if (under.is(BlockTags.DIRT) && !under.is(Blocks.COARSE_DIRT)) {
                        level.setBlock(p, (b == Blocks.RED_SAND ? Blocks.RED_SANDSTONE : Blocks.COARSE_DIRT).defaultBlockState(), 2);
                    }
                } else {
                    BlockState under = level.getBlockState(p.set(x, top - 1, z));
                    if (!under.is(BlockTags.DIRT) && Gen.isGround(under)) {
                        level.setBlock(p, Blocks.DIRT.defaultBlockState(), 2);
                    }
                }
            }
        }
        return any;
    }
}
