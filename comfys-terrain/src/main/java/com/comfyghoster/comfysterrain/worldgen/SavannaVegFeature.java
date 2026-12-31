package com.comfyghoster.comfysterrain.worldgen;

import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

// VEGETACIÓN de la meseta de sabana: acacias propias (tronco que se bifurca en 2-3 ramas y copas PLANAS en capas, unas
// doradas y otras verdes), arbustos dorados, manchas de flores rojas, arbustos secos y, junto al agua, el contraste verde:
// juncos (bambú bajo), hojas de goteo y musgo. Una vez por chunk; los árboles pueden asomar a los chunks vecinos (dentro de la
// región permitida)
public class SavannaVegFeature extends Feature<NoneFeatureConfiguration> {
    private static final BlockState GOLD_LEAF = Blocks.ACACIA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
    private static final BlockState GREEN_LEAF = Blocks.AZALEA_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);

    public SavannaVegFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource rnd = ctx.random();
        int x0 = ctx.origin().getX() & ~15;
        int z0 = ctx.origin().getZ() & ~15;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        // Junto al agua: juncos, hojas de goteo y musgo
        for (int i = 0; i < 16; i++) {
            for (int j = 0; j < 16; j++) {
                int x = x0 + i, z = z0 + j;
                int g = Gen.groundY(level, x, z);
                p.set(x, g + 1, z);
                if (!level.getBlockState(p).isAir() || !level.getFluidState(p.below()).isEmpty()) {
                    continue;
                }
                BlockState ground = level.getBlockState(p.below());
                if (!(ground.is(BlockTags.DIRT) || ground.is(BlockTags.SAND))) {
                    continue;
                }
                if (!waterNear(level, x, g, z)) {
                    continue;
                }
                float r = rnd.nextFloat();
                if (r < 0.16f) {
                    int h = 2 + rnd.nextInt(3);
                    for (int y = 0; y < h && level.getBlockState(p.set(x, g + 1 + y, z)).isAir(); y++) {
                        level.setBlock(p, Blocks.BAMBOO.defaultBlockState(), 2);
                    }
                } else if (r < 0.26f && ground.is(BlockTags.DIRT)) {
                    level.setBlock(p, Blocks.MOSS_CARPET.defaultBlockState(), 2);
                    if (rnd.nextBoolean()) {
                        level.setBlock(p.below(), Blocks.MOSS_BLOCK.defaultBlockState(), 2);
                    }
                } else if (r < 0.33f && ground.is(BlockTags.DIRT)) {
                    level.setBlock(p, Blocks.BIG_DRIPLEAF.defaultBlockState(), 2);
                } else if (r < 0.45f) {
                    level.setBlock(p.below(), Blocks.MOSS_BLOCK.defaultBlockState(), 2);
                }
            }
        }
        // Flores rojas en mancha
        if (rnd.nextFloat() < 0.35f) {
            int cx = x0 + 2 + rnd.nextInt(12), cz = z0 + 2 + rnd.nextInt(12);
            for (int n = 0; n < 14; n++) {
                int x = cx + rnd.nextInt(7) - 3, z = cz + rnd.nextInt(7) - 3;
                if (!Gen.inBox(x0, z0, x, z)) {
                    continue;
                }
                int g = Gen.groundY(level, x, z);
                p.set(x, g + 1, z);
                if (level.getBlockState(p).isAir() && level.getBlockState(p.below()).is(BlockTags.DIRT)) {
                    float r = rnd.nextFloat();
                    if (r < 0.15f) {
                        doublePlant(level, p, Blocks.ROSE_BUSH.defaultBlockState());
                    } else {
                        level.setBlock(p, (r < 0.6f ? Blocks.POPPY : Blocks.RED_TULIP).defaultBlockState(), 2);
                    }
                }
            }
        }
        // Arbustos dorados, hierba alta seca y arbustos secos
        int bushes = 2 + rnd.nextInt(5);
        for (int n = 0; n < bushes; n++) {
            int x = x0 + rnd.nextInt(16), z = z0 + rnd.nextInt(16);
            int g = Gen.groundY(level, x, z);
            p.set(x, g + 1, z);
            BlockState ground = level.getBlockState(p.below());
            if (!level.getBlockState(p).isAir() || !level.getFluidState(p.below()).isEmpty()) {
                continue;
            }
            if (ground.is(BlockTags.SAND) || ground.is(BlockTags.TERRACOTTA)) {
                level.setBlock(p, Blocks.DEAD_BUSH.defaultBlockState(), 2);
            } else if (ground.is(BlockTags.DIRT)) {
                if (rnd.nextFloat() < 0.55f) {
                    bush(level, x0, z0, x, g + 1, z, rnd);
                } else {
                    doublePlant(level, p, Blocks.TALL_GRASS.defaultBlockState());
                }
            }
        }
        // Acacias: sueltas (0-2 por chunk)
        float t = rnd.nextFloat();
        int trees = t < 0.45f ? 0 : t < 0.85f ? 1 : 2;
        for (int n = 0; n < trees; n++) {
            int x = x0 + rnd.nextInt(16), z = z0 + rnd.nextInt(16);
            int g = Gen.groundY(level, x, z);
            BlockState ground = level.getBlockState(p.set(x, g, z));
            if ((ground.is(BlockTags.DIRT) || ground.is(Blocks.RED_SAND) || ground.is(BlockTags.TERRACOTTA) || ground.is(Blocks.PACKED_MUD)) && level.getFluidState(p.above()).isEmpty()) {
                acacia(level, x0, z0, new BlockPos(x, g + 1, z), rnd);
            }
        }
        return true;
    }

    private static boolean waterNear(WorldGenLevel level, int x, int g, int z) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (!level.getFluidState(new BlockPos(x + dx, g, z + dz)).isEmpty() || !level.getFluidState(new BlockPos(x + dx, g - 1, z + dz)).isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void doublePlant(WorldGenLevel level, BlockPos p, BlockState s) {
        if (level.getBlockState(p.above()).isAir()) {
            level.setBlock(p, s.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER), 2);
            level.setBlock(p.above(), s.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER), 2);
        }
    }

    // Arbusto dorado: un pequeño montón de hojas de acacia (el bioma las tiñe de amarillo)
    private static void bush(WorldGenLevel level, int x0, int z0, int x, int y, int z, RandomSource rnd) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int r = rnd.nextInt(2);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dy = 0; dy <= (r > 0 && rnd.nextBoolean() ? 1 : 0); dy++) {
                    if (Math.abs(dx) + Math.abs(dz) + dy > r + 1 || !Gen.inBox(x0, z0, x + dx, z + dz)) {
                        continue;
                    }
                    p.set(x + dx, y + dy, z + dz);
                    if (level.getBlockState(p).isAir() || level.getBlockState(p).canBeReplaced()) {
                        level.setBlock(p, GOLD_LEAF, 2);
                    }
                }
            }
        }
    }

    // ACACIA: tronco corto, se abre en 2-3 ramas inclinadas y cada una acaba en una copa plana de dos capas
    static void acacia(WorldGenLevel level, int x0, int z0, BlockPos base, RandomSource rnd) {
        if (!Gen.inBox(x0, z0, base.getX() - 10, base.getZ() - 10) || !Gen.inBox(x0, z0, base.getX() + 10, base.getZ() + 10)) {
            return;
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int y = 0; y < 5; y++) {
            if (!Gen.isSoft(level.getBlockState(p.set(base.getX(), base.getY() + y, base.getZ())))) {
                return;
            }
        }
        BlockState log = Blocks.ACACIA_LOG.defaultBlockState();
        BlockState wood = Blocks.ACACIA_WOOD.defaultBlockState();
        boolean green = rnd.nextFloat() < 0.45f;
        int trunk = 2 + rnd.nextInt(3);
        double lean = rnd.nextDouble() * Math.PI * 2;
        int tx = base.getX(), tz = base.getZ(), ty = base.getY();
        for (int y = 0; y < trunk; y++) {
            set(level, p.set(tx, ty + y, tz), log);
            if (y == trunk - 2 && rnd.nextBoolean()) {
                tx += (int) Math.round(Math.cos(lean));
                tz += (int) Math.round(Math.sin(lean));
                set(level, p.set(tx, ty + y, tz), wood);
            }
        }
        int topY = ty + trunk - 1;
        int branches = 2 + (rnd.nextFloat() < 0.4f ? 1 : 0);
        double a0 = rnd.nextDouble() * Math.PI * 2;
        for (int b = 0; b < branches; b++) {
            double a = a0 + b * Math.PI * 2 / branches + (rnd.nextDouble() - 0.5) * 0.7;
            int len = 2 + rnd.nextInt(3);
            double dx = Math.cos(a), dz = Math.sin(a);
            int bx = tx, bz = tz, by = topY;
            for (int s = 1; s <= len; s++) {
                int nx = tx + (int) Math.round(dx * s * 0.9);
                int nz = tz + (int) Math.round(dz * s * 0.9);
                int ny = topY + s;
                if (nx != bx || nz != bz) {
                    set(level, p.set(nx, by, nz), wood); // codo
                }
                set(level, p.set(nx, ny, nz), log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y));
                bx = nx;
                bz = nz;
                by = ny;
            }
            // Copa plana de dos capas, de borde irregular
            BlockState leaf = green ? (rnd.nextFloat() < 0.85f ? GREEN_LEAF : GOLD_LEAF) : (rnd.nextFloat() < 0.85f ? GOLD_LEAF : GREEN_LEAF);
            double R = 2.6 + rnd.nextDouble() * 1.8;
            double ph = rnd.nextDouble() * 6.28;
            for (int layer = 0; layer < 2; layer++) {
                double rr = layer == 0 ? R : R - 1.3;
                int ry = by + 1 + layer;
                int ir = (int) Math.ceil(rr) + 1;
                for (int ox = -ir; ox <= ir; ox++) {
                    for (int oz = -ir; oz <= ir; oz++) {
                        double ang = Math.atan2(oz, ox);
                        double w = rr * (1.0 + 0.16 * Math.sin(3 * ang + ph) + 0.08 * Math.sin(5 * ang - ph));
                        if (ox * ox + oz * oz > w * w || !Gen.inBox(x0, z0, bx + ox, bz + oz)) {
                            continue;
                        }
                        p.set(bx + ox, ry, bz + oz);
                        if (level.getBlockState(p).isAir() || level.getBlockState(p).canBeReplaced()) {
                            level.setBlock(p, leaf, 2);
                        }
                    }
                }
            }
            set(level, p.set(bx, by + 1, bz), log);
        }
    }

    private static void set(WorldGenLevel level, BlockPos p, BlockState s) {
        BlockState old = level.getBlockState(p);
        if (old.isAir() || old.canBeReplaced() || old.is(BlockTags.LEAVES)) {
            level.setBlock(p, s, 2);
        }
    }
}
