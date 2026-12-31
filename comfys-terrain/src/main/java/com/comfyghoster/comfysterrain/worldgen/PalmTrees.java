package com.comfyghoster.comfysterrain.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

// PALMERAS procedurales (y el árbol muerto carbonizado de las zonas de lava).
// Palmera: tronco de jungla que se curva de verdad (una curva suave muestreada a cuartos de bloque; cada bloque se orienta según
// la inclinación del tramo y, donde cambia la orientación, va madera de jungla con corteza por los 6 lados para que no se vean
// las "escaleras"), una corona con 6-8 frondas largas que suben un poco y caen en arco, y cocos (vainas de cacao maduras, que
// solo pueden ir pegadas a tronco de jungla: por eso es el bloque perfecto) bajo la copa.
// Variantes: alta casi recta, baja muy inclinada (hacia el agua si se le da dirección) y grupos de 2-3
final class PalmTrees {
    private PalmTrees() {
    }

    private static final BlockState LOG_Y = Blocks.JUNGLE_LOG.defaultBlockState();
    private static final BlockState WOOD = Blocks.JUNGLE_WOOD.defaultBlockState();
    private static final BlockState LEAF = Blocks.JUNGLE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);

    // lean: dirección hacia la que se inclina (p. ej. hacia el mar); null = al azar
    static boolean grow(WorldGenLevel level, int x0, int z0, BlockPos ground, RandomSource rnd, double[] lean) {
        float v = rnd.nextFloat();
        if (v < 0.22f) {
            // Grupo: 2-3 palmeras que salen juntas y se abren
            int n = 2 + rnd.nextInt(2);
            double a0 = lean != null ? Math.atan2(lean[1], lean[0]) : rnd.nextDouble() * Math.PI * 2;
            boolean any = false;
            for (int i = 0; i < n; i++) {
                double a = a0 + (i - (n - 1) / 2.0) * 0.9 + (rnd.nextDouble() - 0.5) * 0.3;
                int ox = (int) Math.round(Math.cos(a + Math.PI / 2) * (i - (n - 1) / 2.0) * 1.6);
                int oz = (int) Math.round(Math.sin(a + Math.PI / 2) * (i - (n - 1) / 2.0) * 1.6);
                BlockPos g = ground.offset(ox, 0, oz);
                g = new BlockPos(g.getX(), Gen.groundY(level, g.getX(), g.getZ()), g.getZ());
                any |= one(level, x0, z0, g, rnd, 6 + rnd.nextInt(6), 2.0 + rnd.nextDouble() * 3.0, a);
            }
            return any;
        }
        double a = lean != null ? Math.atan2(lean[1], lean[0]) + (rnd.nextDouble() - 0.5) * 0.6 : rnd.nextDouble() * Math.PI * 2;
        if (v < 0.55f) {
            // Baja e inclinada
            return one(level, x0, z0, ground, rnd, 6 + rnd.nextInt(4), 3.5 + rnd.nextDouble() * 2.5, a);
        }
        // Alta, con leve curva
        return one(level, x0, z0, ground, rnd, 10 + rnd.nextInt(5), 1.0 + rnd.nextDouble() * 2.0, a);
    }

    private static boolean one(WorldGenLevel level, int x0, int z0, BlockPos ground, RandomSource rnd, int height, double leanAmt, double ang) {
        BlockState g = level.getBlockState(ground);
        if (!(g.is(net.minecraft.tags.BlockTags.SAND) || g.is(net.minecraft.tags.BlockTags.DIRT) || g.is(Blocks.GRAVEL))) {
            return false;
        }
        double cx = Math.cos(ang);
        double cz = Math.sin(ang);
        int bx = ground.getX();
        int by = ground.getY() + 1;
        int bz = ground.getZ();
        // ¿Hay sitio? (tronco y copa dentro de la región y sin chocar con nada sólido)
        double topX = bx + cx * leanAmt;
        double topZ = bz + cz * leanAmt;
        int R = 6;
        if (!Gen.inBox(x0, z0, (int) Math.floor(topX) - R, (int) Math.floor(topZ) - R) || !Gen.inBox(x0, z0, (int) Math.floor(topX) + R, (int) Math.floor(topZ) + R)
                || !Gen.inBox(x0, z0, bx, bz)) {
            return false;
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int y = 0; y < height + 2; y++) {
            double t = y / (double) height;
            double off = leanAmt * (1.0 - (1.0 - t) * (1.0 - t));
            if (!Gen.isSoft(level.getBlockState(p.set((int) Math.floor(bx + 0.5 + cx * off), by + y, (int) Math.floor(bz + 0.5 + cz * off))))) {
                return false;
            }
        }
        // Tronco: la curva x(t) = lean·(1-(1-t)²) sale inclinada y se endereza arriba (como las palmeras reales)
        int lx = Integer.MIN_VALUE, ly = 0, lz = 0;
        Direction.Axis lastAxis = null;
        int steps = height * 4;
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            double off = leanAmt * (1.0 - (1.0 - t) * (1.0 - t));
            double slope = leanAmt * 2.0 * (1.0 - t) / height; // avance horizontal por bloque de subida
            int x = (int) Math.floor(bx + 0.5 + cx * off);
            int y = by + (int) Math.floor(t * height);
            int z = (int) Math.floor(bz + 0.5 + cz * off);
            if (x == lx && y == ly && z == lz) {
                continue;
            }
            Direction.Axis axis = slope > 1.1 ? (Math.abs(cx) > Math.abs(cz) ? Direction.Axis.X : Direction.Axis.Z) : Direction.Axis.Y;
            if (lx != Integer.MIN_VALUE && (Math.abs(x - lx) + Math.abs(y - ly) + Math.abs(z - lz)) > 1) {
                // Paso en diagonal: un bloque de madera (corteza por todos lados) une los dos tramos
                setIfSoft(level, p.set(x, ly, z), WOOD);
            }
            BlockState s = axis == lastAxis || lastAxis == null ? LOG_Y.setValue(RotatedPillarBlock.AXIS, axis) : WOOD;
            setIfSoft(level, p.set(x, y, z), s);
            lastAxis = axis;
            lx = x;
            ly = y;
            lz = z;
        }
        BlockPos top = new BlockPos(lx, ly, lz);
        // Corona: un pequeño núcleo de hojas alrededor de la punta
        setIfSoft(level, p.set(lx, ly + 1, lz), LEAF);
        for (Direction d : Direction.Plane.HORIZONTAL) {
            setIfSoft(level, p.set(lx + d.getStepX(), ly + 1, lz + d.getStepZ()), LEAF);
            setIfSoft(level, p.set(lx + d.getStepX(), ly, lz + d.getStepZ()), LEAF);
        }
        // Frondas: 6-8 hojas largas que suben un poco y caen en arco
        int n = 6 + rnd.nextInt(3);
        double a0 = rnd.nextDouble() * Math.PI * 2;
        for (int k = 0; k < n; k++) {
            double a = a0 + k * Math.PI * 2 / n + (rnd.nextDouble() - 0.5) * 0.35;
            double len = 4.0 + rnd.nextDouble() * 2.2;
            double fx = Math.cos(a);
            double fz = Math.sin(a);
            double rise = 0.9 + rnd.nextDouble() * 0.5;
            int px = Integer.MIN_VALUE, py = 0, pz = 0;
            for (double s = 0.6; s <= len; s += 0.3) {
                double h = 1.0 + rise * s * 0.55 - 0.24 * s * s;
                int x = (int) Math.floor(lx + 0.5 + fx * s);
                int y = (int) Math.floor(ly + 0.5 + h);
                int z = (int) Math.floor(lz + 0.5 + fz * s);
                if (x == px && y == py && z == pz) {
                    continue;
                }
                if (px != Integer.MIN_VALUE && y != py && (x != px || z != pz)) {
                    setIfSoft(level, p.set(x, py, z), LEAF); // (sin huecos al bajar)
                }
                setIfSoft(level, p.set(x, y, z), LEAF);
                px = x;
                py = y;
                pz = z;
            }
            // la punta cuelga un bloque más
            if (px != Integer.MIN_VALUE && rnd.nextFloat() < 0.6f) {
                setIfSoft(level, p.set(px, py - 1, pz), LEAF);
            }
        }
        // Cocos (cacao maduro) pegados al tronco bajo la copa
        if (rnd.nextFloat() < 0.7f) {
            int c = 1 + rnd.nextInt(3);
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (c <= 0) {
                    break;
                }
                p.set(top.getX() + d.getStepX(), top.getY() - 1, top.getZ() + d.getStepZ());
                if (level.getBlockState(p).isAir() && level.getBlockState(p.relative(d.getOpposite())).is(net.minecraft.tags.BlockTags.JUNGLE_LOGS)) {
                    level.setBlock(p, Blocks.COCOA.defaultBlockState().setValue(CocoaBlock.FACING, d.getOpposite()).setValue(CocoaBlock.AGE, 2), 2);
                    c--;
                }
            }
        }
        return true;
    }

    private static void setIfSoft(WorldGenLevel level, BlockPos p, BlockState s) {
        BlockState old = level.getBlockState(p);
        if (old.isAir() || old.canBeReplaced() || old.is(net.minecraft.tags.BlockTags.LEAVES) && !s.is(net.minecraft.tags.BlockTags.LEAVES)) {
            level.setBlock(p, s, 2);
        }
    }

    // Árbol muerto y carbonizado: tronco oscuro torcido con 1-3 ramas, sin hojas
    static void deadTree(WorldGenLevel level, int x0, int z0, BlockPos base, RandomSource rnd) {
        if (!Gen.inBox(x0, z0, base.getX() - 3, base.getZ() - 3) || !Gen.inBox(x0, z0, base.getX() + 3, base.getZ() + 3)) {
            return;
        }
        BlockState log = (rnd.nextBoolean() ? Blocks.DARK_OAK_LOG : Blocks.STRIPPED_DARK_OAK_LOG).defaultBlockState();
        int h = 3 + rnd.nextInt(4);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int x = base.getX();
        int z = base.getZ();
        for (int y = 0; y < h; y++) {
            if (y == h / 2 + 1 && rnd.nextBoolean()) {
                x += rnd.nextInt(3) - 1;
            }
            p.set(x, base.getY() + y, z);
            if (!Gen.isSoft(level.getBlockState(p))) {
                return;
            }
            level.setBlock(p, log, 2);
        }
        int branches = 1 + rnd.nextInt(3);
        for (int b = 0; b < branches; b++) {
            Direction d = Direction.Plane.HORIZONTAL.getRandomDirection(rnd);
            int by = base.getY() + h - 1 - rnd.nextInt(2);
            int len = 1 + rnd.nextInt(2);
            for (int i = 1; i <= len; i++) {
                p.set(x + d.getStepX() * i, by + (i == len ? 1 : 0), z + d.getStepZ() * i);
                if (Gen.isSoft(level.getBlockState(p))) {
                    level.setBlock(p, log.setValue(RotatedPillarBlock.AXIS, i == len ? Direction.Axis.Y : d.getAxis()), 2);
                }
            }
        }
    }
}
