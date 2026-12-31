package com.comfyghoster.comfysterrain.worldgen;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;

// ÁRBOLES GRANDES PROPIOS para la orilla de los charcos (generador procedural escrito desde cero, no son los de Minecraft):
//   - SAUCE: tronco que se curva, ramas que se abren en abanico y cortinas de hojas que cuelgan sobre el agua.
//   - VIEJO GIGANTE: tronco grueso 2x2 retorcido, contrafuertes, raíces que se meten en el agua con musgo y una copa muy ancha.
//   - INCLINADO: un árbol viejo que se tumba hacia el charco y luego levanta la punta, con hojas colgando.
// Todo con bloques que ya existen (troncos, hojas mezcladas, lianas, musgo). Las hojas se ponen "persistentes" para que no se
// caigan aunque queden lejos del tronco
final class PondTrees {
    private final WorldGenLevel level;
    private final RandomSource rnd;
    private final float temp;
    private final float rain;
    // Zona donde se puede escribir (el chunk que se está decorando y sus vecinos), con un poco de margen
    private final int minX;
    private final int maxX;
    private final int minZ;
    private final int maxZ;
    private final List<BlockPos> leaves = new ArrayList<>();

    PondTrees(WorldGenLevel level, BlockPos chunkOrigin, RandomSource rnd, float temp, float rain) {
        this.level = level;
        this.rnd = rnd;
        this.temp = temp;
        this.rain = rain;
        int cx = chunkOrigin.getX() & ~15;
        int cz = chunkOrigin.getZ() & ~15;
        this.minX = cx - 14;
        this.maxX = cx + 29;
        this.minZ = cz - 14;
        this.maxZ = cz + 29;
    }

    void grow(BlockPos base, int towardX, int towardZ, boolean onIsland) {
        leaves.clear();
        float r = rnd.nextFloat();
        if (onIsland) {
            if (r < 0.55f) {
                bigOld(base);
            } else {
                willow(base);
            }
            return;
        }
        float willowP = rain > 0.6f ? 0.45f : 0.25f;
        if (r < willowP) {
            willow(base);
        } else if (r < willowP + 0.3f) {
            bigOld(base);
        } else {
            leaning(base, towardX, towardZ);
        }
    }

    // ------------------------------------------------------------------------------------------------------------------------
    private void willow(BlockPos b) {
        Block log = temp < 0.3f ? Blocks.SPRUCE_LOG : Blocks.OAK_LOG;
        Block leaf = Blocks.MANGROVE_LEAVES;
        Block leaf2 = Blocks.OAK_LEAVES;
        int h = 6 + rnd.nextInt(3);
        double ang = rnd.nextDouble() * Math.PI * 2.0;
        double lean = 1.0 + rnd.nextDouble() * 1.5;
        double[] p0 = { b.getX() + 0.5, b.getY(), b.getZ() + 0.5 };
        double[] p1 = { p0[0] + Math.cos(ang) * lean, p0[1] + h * 0.55, p0[2] + Math.sin(ang) * lean };
        double[] p2 = { p1[0] - Math.cos(ang) * lean * 0.4, p0[1] + h, p1[2] - Math.sin(ang) * lean * 0.4 };
        line(p0, p1, log, 0.95);
        line(p1, p2, log, 0.5);
        roots(b, log, 3 + rnd.nextInt(3), 3, false);
        // Ramas en abanico
        int n = 5 + rnd.nextInt(3);
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2.0 / n + rnd.nextDouble() * 0.7;
            double len = 3.5 + rnd.nextDouble() * 2.5;
            double[] s = { p2[0], p2[1] - rnd.nextInt(3), p2[2] };
            double[] e = { s[0] + Math.cos(a) * len, s[1] + 1.0 + rnd.nextDouble() * 2.0, s[2] + Math.sin(a) * len };
            line(s, e, log, 0.4);
            cluster(e, 2.6 + rnd.nextDouble() * 0.8, 1.5, leaf, leaf2, 0.3f);
        }
        cluster(new double[] { p2[0], p2[1] + 1.5, p2[2] }, 3.0, 2.0, leaf, leaf2, 0.3f);
        // Cortinas de hojas colgando
        hangCurtains(0.55f, 2, 6);
    }

    // ------------------------------------------------------------------------------------------------------------------------
    private void bigOld(BlockPos b) {
        boolean cold = temp < 0.3f;
        Block log = cold ? Blocks.SPRUCE_LOG : Blocks.DARK_OAK_LOG;
        Block leaf = cold ? Blocks.SPRUCE_LEAVES : Blocks.DARK_OAK_LEAVES;
        Block leaf2 = Blocks.OAK_LEAVES;
        int h = 8 + rnd.nextInt(4);
        int x = b.getX();
        int z = b.getZ();
        int y0 = b.getY();
        // Tronco 2x2 que se retuerce: cada pocos bloques se desplaza un paso
        int sx = 0;
        int sz = 0;
        for (int y = 0; y < h; y++) {
            if (y > 2 && y % 3 == 0 && rnd.nextFloat() < 0.7f) {
                int nsx = Math.max(-2, Math.min(2, sx + rnd.nextInt(3) - 1));
                int nsz = Math.max(-2, Math.min(2, sz + rnd.nextInt(3) - 1));
                // (rellena el paso para que el tronco quede unido)
                for (int a = 0; a < 2; a++) {
                    for (int c = 0; c < 2; c++) {
                        log(x + nsx + a, y0 + y - 1, z + nsz + c, log, Direction.Axis.Y);
                    }
                }
                sx = nsx;
                sz = nsz;
            }
            for (int a = 0; a < 2; a++) {
                for (int c = 0; c < 2; c++) {
                    log(x + sx + a, y0 + y, z + sz + c, log, Direction.Axis.Y);
                }
            }
        }
        // Contrafuertes en la base
        for (int a = -1; a <= 2; a++) {
            for (int c = -1; c <= 2; c++) {
                boolean edge = a == -1 || a == 2 || c == -1 || c == 2;
                if (edge && !((a == -1 || a == 2) && (c == -1 || c == 2)) && rnd.nextFloat() < 0.6f) {
                    int hh = 1 + rnd.nextInt(3);
                    for (int y = 0; y < hh; y++) {
                        log(x + a, y0 + y, z + c, log, Direction.Axis.Y);
                    }
                }
            }
        }
        roots(b, log, 5 + rnd.nextInt(3), 6, true);
        // Musgo en el suelo alrededor
        for (int a = -4; a <= 5; a++) {
            for (int c = -4; c <= 5; c++) {
                if (rnd.nextFloat() < 0.4f && a * a + c * c < 22) {
                    BlockPos g = new BlockPos(x + a, y0 - 1, z + c);
                    if (inside(g) && level.getBlockState(g).is(Blocks.GRASS_BLOCK)) {
                        level.setBlock(g, Blocks.MOSS_BLOCK.defaultBlockState(), 2);
                        if (rnd.nextFloat() < 0.4f && level.getBlockState(g.above()).isAir()) {
                            level.setBlock(g.above(), Blocks.MOSS_CARPET.defaultBlockState(), 2);
                        }
                    }
                }
            }
        }
        // Ramas gruesas y copa ancha
        double tx = x + sx + 1.0;
        double tz = z + sz + 1.0;
        int n = 4 + rnd.nextInt(3);
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2.0 / n + rnd.nextDouble() * 0.8;
            double sy = y0 + h * (0.55 + 0.4 * rnd.nextDouble());
            double len = 4.0 + rnd.nextDouble() * 3.0;
            double[] s = { tx, sy, tz };
            double[] m = { tx + Math.cos(a) * len * 0.55, sy + 1.5 + rnd.nextDouble(), tz + Math.sin(a) * len * 0.55 };
            double[] e = { tx + Math.cos(a) * len, sy + 2.0 + rnd.nextDouble() * 2.0, tz + Math.sin(a) * len };
            line(s, m, log, 0.7);
            line(m, e, log, 0.4);
            cluster(e, 3.4 + rnd.nextDouble() * 1.2, 2.3, leaf, leaf2, 0.25f);
        }
        cluster(new double[] { tx, y0 + h + 1.5, tz }, 4.2, 2.8, leaf, leaf2, 0.25f);
        hangCurtains(0.12f, 1, 3);
    }

    // ------------------------------------------------------------------------------------------------------------------------
    private void leaning(BlockPos b, int towardX, int towardZ) {
        Block log = temp < 0.3f ? Blocks.SPRUCE_LOG : (rnd.nextFloat() < 0.5f ? Blocks.OAK_LOG : Blocks.BIRCH_LOG);
        Block leaf = log == Blocks.BIRCH_LOG ? Blocks.BIRCH_LEAVES : Blocks.OAK_LEAVES;
        Block leaf2 = temp > 0.5f ? Blocks.FLOWERING_AZALEA_LEAVES : Blocks.OAK_LEAVES;
        double dx = towardX - b.getX();
        double dz = towardZ - b.getZ();
        double l = Math.hypot(dx, dz);
        if (l < 0.5) {
            double a = rnd.nextDouble() * Math.PI * 2.0;
            dx = Math.cos(a);
            dz = Math.sin(a);
        } else {
            dx /= l;
            dz /= l;
        }
        double L = 9.0 + rnd.nextDouble() * 3.0;
        double reach = L * (0.6 + 0.2 * rnd.nextDouble());
        double[] p0 = { b.getX() + 0.5, b.getY(), b.getZ() + 0.5 };
        double[] ctrl = { p0[0] + dx * reach * 0.8, p0[1] + L * 0.35, p0[2] + dz * reach * 0.8 };
        double[] tip = { p0[0] + dx * reach, p0[1] + L * 0.75, p0[2] + dz * reach };
        // Tronco curvo (curva de Bézier): se tumba hacia el agua y luego sube la punta
        double[] prev = p0;
        int steps = 8;
        for (int i = 1; i <= steps; i++) {
            double t = i / (double) steps;
            double u = 1.0 - t;
            double[] q = { u * u * p0[0] + 2 * u * t * ctrl[0] + t * t * tip[0], u * u * p0[1] + 2 * u * t * ctrl[1] + t * t * tip[1],
                    u * u * p0[2] + 2 * u * t * ctrl[2] + t * t * tip[2] };
            line(prev, q, log, t < 0.35 ? 0.85 : 0.45);
            prev = q;
        }
        roots(b, log, 3 + rnd.nextInt(2), 3, false);
        int n = 2 + rnd.nextInt(3);
        for (int i = 0; i < n; i++) {
            double a = Math.atan2(dz, dx) + (rnd.nextDouble() - 0.5) * 2.6;
            double len = 2.5 + rnd.nextDouble() * 2.5;
            double[] s = { tip[0] - dx * rnd.nextDouble() * 2.0, tip[1] - rnd.nextDouble() * 1.5, tip[2] - dz * rnd.nextDouble() * 2.0 };
            double[] e = { s[0] + Math.cos(a) * len, s[1] + 1.0 + rnd.nextDouble() * 1.5, s[2] + Math.sin(a) * len };
            line(s, e, log, 0.4);
            cluster(e, 2.5 + rnd.nextDouble(), 1.6, leaf, leaf2, 0.15f);
        }
        cluster(new double[] { tip[0], tip[1] + 1.2, tip[2] }, 3.6, 2.2, leaf, leaf2, 0.15f);
        hangCurtains(0.3f, 1, 4);
    }

    // ------------------------------------------------------------------------------------------------------------------------
    // Raíces: salen del pie hacia fuera y bajan; si encuentran agua se meten en ella. Llevan musgo encima
    private void roots(BlockPos b, Block log, int count, int maxLen, boolean thick) {
        for (int i = 0; i < count; i++) {
            double a = i * Math.PI * 2.0 / count + rnd.nextDouble() * 0.6;
            double cx = b.getX() + 0.5 + (thick ? 0.5 : 0.0);
            double cz = b.getZ() + 0.5 + (thick ? 0.5 : 0.0);
            int len = 2 + rnd.nextInt(Math.max(1, maxLen - 1));
            double y = b.getY() + (thick ? 1 : 0);
            for (int s = 1; s <= len; s++) {
                double rx = cx + Math.cos(a) * (s + (thick ? 1.0 : 0.3));
                double rz = cz + Math.sin(a) * (s + (thick ? 1.0 : 0.3));
                if (s % 2 == 0) {
                    y -= 1.0;
                }
                BlockPos p = BlockPos.containing(rx, y, rz);
                BlockState st = level.getBlockState(p);
                if (st.isSolid() && !st.is(BlockTags.LOGS) && !st.is(BlockTags.LEAVES)) {
                    // (se mete en la tierra: un bloque de tierra con raíces y se acaba)
                    if (inside(p) && st.is(BlockTags.DIRT)) {
                        level.setBlock(p, Blocks.ROOTED_DIRT.defaultBlockState(), 2);
                    }
                    break;
                }
                Direction.Axis ax = Math.abs(Math.cos(a)) > Math.abs(Math.sin(a)) ? Direction.Axis.X : Direction.Axis.Z;
                log(p.getX(), p.getY(), p.getZ(), log, ax);
                BlockPos up = p.above();
                if (rnd.nextFloat() < 0.45f && inside(up) && level.getBlockState(up).isAir()) {
                    level.setBlock(up, Blocks.MOSS_CARPET.defaultBlockState(), 2);
                }
            }
        }
    }

    // Copa con forma orgánica: varias elipses pequeñas juntas, con bordes mordidos al azar (nada de bolas cuadradas)
    private void cluster(double[] c, double rx, double ry, Block leaf, Block leaf2, float mix) {
        int sub = 3 + rnd.nextInt(2);
        for (int s = 0; s < sub; s++) {
            double ox = s == 0 ? 0 : (rnd.nextDouble() - 0.5) * rx;
            double oy = s == 0 ? 0 : (rnd.nextDouble() - 0.3) * ry * 0.6;
            double oz = s == 0 ? 0 : (rnd.nextDouble() - 0.5) * rx;
            double r = s == 0 ? rx : rx * (0.55 + 0.25 * rnd.nextDouble());
            double rr = s == 0 ? ry : ry * 0.8;
            int R = (int) Math.ceil(r);
            int RY = (int) Math.ceil(rr);
            for (int a = -R; a <= R; a++) {
                for (int y = -RY; y <= RY; y++) {
                    for (int b = -R; b <= R; b++) {
                        double fx = (a + 0.5 - (ox - Math.floor(ox))) / r;
                        double fy = (y) / rr;
                        double fz = (b + 0.5 - (oz - Math.floor(oz))) / r;
                        double d = fx * fx + fy * fy * (y < 0 ? 1.6 : 1.0) + fz * fz;
                        if (d > 1.0 - rnd.nextDouble() * 0.28) {
                            continue;
                        }
                        int px = (int) Math.floor(c[0] + ox) + a;
                        int py = (int) Math.floor(c[1] + oy) + y;
                        int pz = (int) Math.floor(c[2] + oz) + b;
                        leaf(px, py, pz, rnd.nextFloat() < mix ? leaf2 : leaf);
                    }
                }
            }
        }
    }

    // Cortinas: de las hojas con aire debajo cuelgan tiras de hojas, acabadas a veces en liana
    private void hangCurtains(float chance, int minLen, int maxLen) {
        List<BlockPos> copy = new ArrayList<>(leaves);
        for (BlockPos l : copy) {
            if (rnd.nextFloat() >= chance) {
                continue;
            }
            BlockPos below = l.below();
            if (!inside(below) || !level.getBlockState(below).isAir()) {
                continue;
            }
            BlockState leafState = level.getBlockState(l);
            int len = minLen + rnd.nextInt(Math.max(1, maxLen - minLen + 1));
            BlockPos p = below;
            for (int i = 0; i < len; i++) {
                if (!inside(p) || !level.getBlockState(p).isAir()) {
                    break;
                }
                if (i == len - 1 && rnd.nextFloat() < 0.6f) {
                    level.setBlock(p, Blocks.VINE.defaultBlockState().setValue(VineBlock.UP, true), 2);
                    break;
                }
                level.setBlock(p, leafState, 2);
                p = p.below();
            }
        }
    }

    // Línea de tronco/rama entre dos puntos, con grosor (radio)
    private void line(double[] a, double[] b, Block log, double radius) {
        double dx = b[0] - a[0];
        double dy = b[1] - a[1];
        double dz = b[2] - a[2];
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        Direction.Axis axis = Math.abs(dy) >= Math.max(Math.abs(dx), Math.abs(dz)) ? Direction.Axis.Y
                : Math.abs(dx) > Math.abs(dz) ? Direction.Axis.X : Direction.Axis.Z;
        int steps = Math.max(1, (int) Math.ceil(len * 2.0));
        int R = (int) Math.ceil(radius);
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            double x = a[0] + dx * t;
            double y = a[1] + dy * t;
            double z = a[2] + dz * t;
            for (int ox = -R; ox <= R; ox++) {
                for (int oy = -R; oy <= R; oy++) {
                    for (int oz = -R; oz <= R; oz++) {
                        if (ox * ox + oy * oy + oz * oz > radius * radius + 0.01) {
                            continue;
                        }
                        log((int) Math.floor(x) + ox, (int) Math.floor(y) + oy, (int) Math.floor(z) + oz, log, axis);
                    }
                }
            }
        }
    }

    private boolean inside(BlockPos p) {
        return p.getX() >= minX && p.getX() <= maxX && p.getZ() >= minZ && p.getZ() <= maxZ && p.getY() > level.getMinBuildHeight()
                && p.getY() < level.getMaxBuildHeight() - 1;
    }

    private void log(int x, int y, int z, Block log, Direction.Axis axis) {
        BlockPos p = new BlockPos(x, y, z);
        if (!inside(p)) {
            return;
        }
        BlockState st = level.getBlockState(p);
        if (st.isAir() || st.canBeReplaced() || st.is(BlockTags.LEAVES) || st.is(Blocks.MOSS_CARPET) || st.is(Blocks.LILY_PAD)
                || st.is(Blocks.SEAGRASS) || st.is(Blocks.GRASS_BLOCK) || st.is(Blocks.DIRT)) {
            level.setBlock(p, log.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis), 2);
        }
    }

    private void leaf(int x, int y, int z, Block leaf) {
        BlockPos p = new BlockPos(x, y, z);
        if (!inside(p)) {
            return;
        }
        BlockState st = level.getBlockState(p);
        if (st.isAir() || (st.canBeReplaced() && st.getFluidState().isEmpty())) {
            level.setBlock(p, leaf.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true), 2);
            leaves.add(p);
        }
    }
}
