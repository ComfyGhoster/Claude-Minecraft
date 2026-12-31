package com.comfyghoster.comfysterrain.worldgen;

import com.comfyghoster.comfysterrain.worldgen.TerrainSettings.Param;
import com.comfyghoster.comfysterrain.worldgen.noise.Noise2;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

// FORMACIONES DE ROCA: pilares (sueltos, "bosques de piedra" y pilares costeros en el mar), monolitos (menhires, bloques
// erráticos y, muy raro, un crómlech) y arcos de piedra (en desiertos/badlands y sobre el agua en las costas).
// Son "features" grandes con comprobación de espacio: se apoyan en el suelo real (los pies bajan hasta tocarlo), no se ponen
// junto a aldeas y eligen la piedra por el CLIMA del bioma y su suelo (no por el nombre), así valen para biomas de otros mods.
// Todo cabe en la región de 48x48 bloques que puede tocar un feature (por eso los arcos llegan a ~36 bloques de luz).
// NOTA para el RPG: el crómlech es un "lugar misterioso"; más adelante puede tener algo especial (un altar, un jefe, una misión)
public class RockFeature extends Feature<NoneFeatureConfiguration> {
    private static final Noise2 N = new Noise2(0x5EED_0F_0C4L);
    private static final Noise2 N2 = new Noise2(0x0A7C_4E5L);

    enum Palette {
        TEMPERATE, WET, DESERT, BADLANDS, COLD, SEA
    }

    public RockFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        if (!(ctx.chunkGenerator() instanceof ComfysChunkGenerator)) {
            return false;
        }
        WorldGenLevel level = ctx.level();
        TerrainEngine engine = RiverWaterFeature.engineOf(level);
        double amount = engine != null ? engine.settings.get(Param.ROCKS) : 1.0;
        RandomSource rnd = ctx.random();
        if (rnd.nextDouble() >= amount * 0.5) {
            return false;
        }
        int x0 = ctx.origin().getX() & ~15;
        int z0 = ctx.origin().getZ() & ~15;
        int cx = x0 + 8;
        int cz = z0 + 8;
        if (engine != null) {
            TerrainEngine.Column c = engine.column(cx, cz);
            if (c.volc != 0 || !Double.isNaN(c.crater) || !Double.isNaN(c.waterLevel) && c.waterLevel > TerrainEngine.SEA) {
                return false; // (las formaciones volcánicas, cráteres y lagos ya tienen lo suyo)
            }
        }
        if (Gen.nearSurfaceStructure(level, x0, z0, 1)) {
            return false;
        }
        int gy = Gen.groundY(level, cx, cz);
        BlockPos g = new BlockPos(cx, gy, cz);
        boolean water = !level.getFluidState(g.above()).isEmpty();
        Holder<Biome> biome = level.getBiome(g);
        Palette pal = palette(level, biome, level.getBlockState(g), water);
        float roll = rnd.nextFloat();
        if (water) {
            int depth = TerrainEngine.SEA - gy;
            if (depth < 1 || depth > 14 || !landNear(level, x0, z0, cx, cz)) {
                return false;
            }
            if (roll < 0.3f) {
                return arch(level, x0, z0, cx, cz, rnd, pal, true);
            }
            return seaStack(level, x0, z0, cx, cz, gy, rnd, pal);
        }
        switch (pal) {
            case DESERT, BADLANDS -> {
                if (roll < 0.3f) {
                    return arch(level, x0, z0, cx, cz, rnd, pal, false);
                } else if (roll < 0.75f) {
                    return pillars(level, x0, z0, cx, cz, rnd, pal, rnd.nextFloat() < 0.4f);
                }
                return monolith(level, x0, z0, cx, gy, cz, rnd, pal);
            }
            case COLD -> {
                if (roll < 0.35f) {
                    return pillars(level, x0, z0, cx, cz, rnd, pal, false);
                } else if (roll < 0.43f) {
                    return cromlech(level, x0, z0, cx, gy, cz, rnd, pal);
                }
                return rnd.nextBoolean() ? monolith(level, x0, z0, cx, gy, cz, rnd, pal) : boulder(level, x0, z0, cx, gy, cz, rnd, pal);
            }
            default -> {
                if (roll < 0.28f) {
                    return pillars(level, x0, z0, cx, cz, rnd, pal, false);
                } else if (roll < 0.38f) {
                    return pillars(level, x0, z0, cx, cz, rnd, pal, true);
                } else if (roll < 0.43f) {
                    return cromlech(level, x0, z0, cx, gy, cz, rnd, pal);
                }
                return rnd.nextFloat() < 0.55f ? monolith(level, x0, z0, cx, gy, cz, rnd, pal) : boulder(level, x0, z0, cx, gy, cz, rnd, pal);
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------------
    // Materiales según el clima y el suelo del bioma

    private static Palette palette(WorldGenLevel level, Holder<Biome> biome, BlockState ground, boolean water) {
        Biome b = biome.value();
        float t = b.getBaseTemperature();
        float rain = b.getModifiedClimateSettings().downfall();
        if (water) {
            return t < 0.15f ? Palette.COLD : Palette.SEA;
        }
        if (biome.is(BiomeTags.IS_BADLANDS) || ground.is(Blocks.RED_SAND) || ground.is(BlockTags.TERRACOTTA)) {
            return Palette.BADLANDS;
        }
        if (ground.is(BlockTags.SAND) || t >= 1.5f && rain < 0.2f) {
            return Palette.DESERT;
        }
        if (t < 0.15f || ground.is(Blocks.SNOW_BLOCK)) {
            return Palette.COLD;
        }
        return rain >= 0.75f ? Palette.WET : Palette.TEMPERATE;
    }

    private static final Block[] BAD_BANDS = { Blocks.ORANGE_TERRACOTTA, Blocks.TERRACOTTA, Blocks.RED_TERRACOTTA, Blocks.TERRACOTTA, Blocks.YELLOW_TERRACOTTA,
            Blocks.WHITE_TERRACOTTA, Blocks.LIGHT_GRAY_TERRACOTTA, Blocks.BROWN_TERRACOTTA, Blocks.RED_SANDSTONE, Blocks.ORANGE_TERRACOTTA };

    private static BlockState rock(Palette pal, int x, int y, int z, long seed) {
        double v = Gen.rand01(seed, x, y, z);
        double bands = y + 1.5 * N.sample(x / 23.0, z / 23.0);
        switch (pal) {
            case BADLANDS -> {
                return BAD_BANDS[Math.floorMod((int) Math.floor(bands / 2.0), BAD_BANDS.length)].defaultBlockState();
            }
            case DESERT -> {
                int band = Math.floorMod((int) Math.floor(bands / 3.0), 5);
                return (band == 2 ? Blocks.SMOOTH_SANDSTONE : band == 4 && v < 0.5 ? Blocks.CUT_SANDSTONE : Blocks.SANDSTONE).defaultBlockState();
            }
            case COLD -> {
                return (v < 0.55 ? Blocks.STONE : v < 0.8 ? Blocks.ANDESITE : v < 0.92 ? Blocks.COBBLESTONE : Blocks.CALCITE).defaultBlockState();
            }
            case SEA -> {
                return (v < 0.5 ? Blocks.STONE : v < 0.72 ? Blocks.ANDESITE : v < 0.86 ? Blocks.COBBLESTONE : Blocks.TUFF).defaultBlockState();
            }
            case WET -> {
                return (v < 0.45 ? Blocks.STONE : v < 0.62 ? Blocks.ANDESITE : v < 0.75 ? Blocks.MOSSY_COBBLESTONE : v < 0.85 ? Blocks.TUFF
                        : v < 0.93 ? Blocks.COBBLESTONE : Blocks.MOSS_BLOCK).defaultBlockState();
            }
            default -> {
                return (v < 0.5 ? Blocks.STONE : v < 0.72 ? Blocks.ANDESITE : v < 0.84 ? Blocks.TUFF : v < 0.93 ? Blocks.COBBLESTONE
                        : Blocks.MOSSY_COBBLESTONE).defaultBlockState();
            }
        }
    }

    private static boolean canFill(BlockState s) {
        return Gen.isSoft(s) || Gen.isGround(s) || s.is(BlockTags.LOGS);
    }

    private static boolean landNear(WorldGenLevel level, int x0, int z0, int cx, int cz) {
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6;
            for (int r = 8; r <= 22; r += 7) {
                int x = cx + (int) Math.round(Math.cos(a) * r);
                int z = cz + (int) Math.round(Math.sin(a) * r);
                if (Gen.inBox(x0, z0, x, z) && Gen.groundY(level, x, z) >= TerrainEngine.SEA) {
                    return true;
                }
            }
        }
        return false;
    }

    // ---------------------------------------------------------------------------------------------------------------------
    // PILARES

    private boolean pillars(WorldGenLevel level, int x0, int z0, int cx, int cz, RandomSource rnd, Palette pal, boolean forest) {
        int n = forest ? 4 + rnd.nextInt(6) : 1 + (rnd.nextFloat() < 0.3f ? 1 : 0);
        boolean any = false;
        for (int i = 0; i < n; i++) {
            double r = forest ? 1.4 + rnd.nextDouble() * 1.8 : 1.6 + rnd.nextDouble() * 1.6;
            int span = (int) (21 - r * 1.4 - 2);
            int px = cx + (i == 0 ? 0 : rnd.nextInt(span * 2 + 1) - span);
            int pz = cz + (i == 0 ? 0 : rnd.nextInt(span * 2 + 1) - span);
            int h = forest ? 14 + rnd.nextInt(27) : 8 + rnd.nextInt(rnd.nextFloat() < 0.3f ? 30 : 16);
            any |= pillar(level, x0, z0, px, pz, -1, h, r, rnd, pal);
        }
        if (any) {
            Gen.record(forest ? "bosque-piedra" : "pilar", cx, Gen.groundY(level, cx, cz), cz);
        }
        return any;
    }

    private boolean seaStack(WorldGenLevel level, int x0, int z0, int cx, int cz, int floor, RandomSource rnd, Palette pal) {
        boolean any = false;
        int n = 1 + (rnd.nextFloat() < 0.45f ? 1 + rnd.nextInt(2) : 0);
        for (int i = 0; i < n; i++) {
            int px = cx + (i == 0 ? 0 : rnd.nextInt(21) - 10);
            int pz = cz + (i == 0 ? 0 : rnd.nextInt(21) - 10);
            int f = Gen.groundY(level, px, pz);
            if (TerrainEngine.SEA - f > 16) {
                continue;
            }
            int h = (TerrainEngine.SEA - f) + 6 + rnd.nextInt(18);
            any |= pillar(level, x0, z0, px, pz, f, h, 2.0 + rnd.nextDouble() * 2.4, rnd, pal);
        }
        if (any) {
            Gen.record("pilar-mar", cx, floor, cz);
        }
        return any;
    }

    // Un pilar: más ancho en la base, sección irregular que cambia con la altura, muescas de erosión; arriba hierba (o nieve,
    // o arena) y a veces un arbolito; lianas y musgo en las caras si el clima es húmedo
    private boolean pillar(WorldGenLevel level, int x0, int z0, int px, int pz, int baseY, int h, double rb, RandomSource rnd, Palette pal) {
        int R = (int) Math.ceil(rb * 1.5) + 1;
        if (!Gen.inBox(x0, z0, px - R, pz - R) || !Gen.inBox(x0, z0, px + R, pz + R)) {
            return false;
        }
        // Pie: el suelo más bajo bajo el pilar (para que no flote)
        int minG = Integer.MAX_VALUE, maxG = Integer.MIN_VALUE;
        for (int dx = -R; dx <= R; dx += Math.max(1, R)) {
            for (int dz = -R; dz <= R; dz += Math.max(1, R)) {
                int gg = Gen.groundY(level, px + dx, pz + dz);
                minG = Math.min(minG, gg);
                maxG = Math.max(maxG, gg);
            }
        }
        if (baseY < 0 && maxG - minG > 8) {
            return false; // ladera demasiado empinada
        }
        int y0 = baseY >= 0 ? baseY : minG;
        int top = y0 + h;
        if (top > level.getMaxBuildHeight() - 4) {
            return false;
        }
        long seed = level.getSeed();
        double ph = rnd.nextDouble() * 6.28, ph2 = rnd.nextDouble() * 6.28;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int[] topY = new int[(2 * R + 1) * (2 * R + 1)];
        java.util.Arrays.fill(topY, Integer.MIN_VALUE);
        for (int y = y0 - 3; y <= top; y++) {
            double t = Math.max(0.0, (y - y0) / (double) h);
            double r = rb * (1.25 - 0.45 * t) * (1.0 + 0.12 * Math.sin(y * 0.5 + ph)) + 0.25 * N.sample(px * 0.1 + y * 0.15, pz * 0.1);
            // muescas de erosión
            if (Math.sin(y * 0.33 + ph2) > 0.82) {
                r *= 0.8;
            }
            // remate redondeado arriba
            if (y > top - 2) {
                r *= y == top ? 0.7 : 0.88;
            }
            for (int dx = -R; dx <= R; dx++) {
                for (int dz = -R; dz <= R; dz++) {
                    double a = Math.atan2(dz, dx);
                    double rr = r * (1.0 + 0.16 * Math.sin(3 * a + ph + y * 0.07) + 0.08 * Math.sin(5 * a - ph2));
                    if (dx * dx + dz * dz > rr * rr) {
                        continue;
                    }
                    p.set(px + dx, y, pz + dz);
                    if (!canFill(level.getBlockState(p))) {
                        continue;
                    }
                    level.setBlock(p, rock(pal, p.getX(), y, p.getZ(), seed), 2);
                    topY[(dx + R) * (2 * R + 1) + dz + R] = y;
                }
            }
        }
        // Cima y caras
        boolean green = pal == Palette.TEMPERATE || pal == Palette.WET || pal == Palette.SEA;
        int greens = 0;
        for (int dx = -R; dx <= R; dx++) {
            for (int dz = -R; dz <= R; dz++) {
                int y = topY[(dx + R) * (2 * R + 1) + dz + R];
                if (y < top - 3) {
                    continue;
                }
                p.set(px + dx, y, pz + dz);
                switch (pal) {
                    case COLD -> {
                        level.setBlock(p, Blocks.SNOW_BLOCK.defaultBlockState(), 2);
                        level.setBlock(p.move(0, 1, 0), Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 1 + rnd.nextInt(2)), 2);
                    }
                    case DESERT -> level.setBlock(p, Blocks.SAND.defaultBlockState(), 2);
                    case BADLANDS -> level.setBlock(p, (rnd.nextBoolean() ? Blocks.RED_SAND : Blocks.COARSE_DIRT).defaultBlockState(), 2);
                    default -> {
                        level.setBlock(p, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                        greens++;
                        if (rnd.nextFloat() < 0.35f) {
                            level.setBlock(p.move(0, 1, 0), (rnd.nextFloat() < 0.8f ? Blocks.SHORT_GRASS : Blocks.FERN).defaultBlockState(), 2);
                        }
                    }
                }
            }
        }
        if (green && greens >= 5 && h >= 10 && rnd.nextFloat() < 0.45f) {
            smallTree(level, x0, z0, px, topY[R * (2 * R + 1) + R] + 1, pz, rnd);
        }
        // Lianas y musgo por las caras (clima húmedo o templado)
        if (green) {
            int tries = (int) (h * rb * (pal == Palette.WET ? 3.0 : 1.4));
            for (int i = 0; i < tries; i++) {
                double a = rnd.nextDouble() * 6.28;
                int y = y0 + rnd.nextInt(Math.max(1, h));
                for (double d = R + 0.5; d >= 0; d -= 0.5) {
                    int x = px + (int) Math.round(Math.cos(a) * d);
                    int z = pz + (int) Math.round(Math.sin(a) * d);
                    p.set(x, y, z);
                    if (!level.getBlockState(p).isAir()) {
                        break;
                    }
                    Direction face = faceToward(level, p);
                    if (face != null) {
                        if (rnd.nextFloat() < 0.7f) {
                            vineDown(level, p, face, 1 + rnd.nextInt(6));
                        } else {
                            BlockPos wall = p.relative(face);
                            if (level.getBlockState(wall).is(Blocks.STONE) || level.getBlockState(wall).is(Blocks.COBBLESTONE)) {
                                level.setBlock(wall, Blocks.MOSSY_COBBLESTONE.defaultBlockState(), 2);
                            }
                        }
                        break;
                    }
                }
            }
        }
        return true;
    }

    private static Direction faceToward(WorldGenLevel level, BlockPos p) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockState s = level.getBlockState(p.relative(d));
            if (s.isFaceSturdy(level, p.relative(d), d.getOpposite())) {
                return d;
            }
        }
        return null;
    }

    private static void vineDown(WorldGenLevel level, BlockPos start, Direction face, int len) {
        BlockState vine = Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(face), true);
        BlockPos.MutableBlockPos p = start.mutable();
        for (int i = 0; i < len; i++) {
            if (!level.getBlockState(p).isAir()) {
                return;
            }
            level.setBlock(p, vine, 2);
            p.move(0, -1, 0);
        }
    }

    // Arbolito en lo alto de un pilar: tronco corto y una copa redondeada
    private static void smallTree(WorldGenLevel level, int x0, int z0, int x, int y, int z, RandomSource rnd) {
        if (!Gen.inBox(x0, z0, x - 3, z - 3) || !Gen.inBox(x0, z0, x + 3, z + 3)) {
            return;
        }
        boolean birch = rnd.nextFloat() < 0.25f;
        BlockState log = (birch ? Blocks.BIRCH_LOG : Blocks.OAK_LOG).defaultBlockState();
        BlockState leaf = (birch ? Blocks.BIRCH_LEAVES : rnd.nextFloat() < 0.3f ? Blocks.AZALEA_LEAVES : Blocks.OAK_LEAVES).defaultBlockState()
                .setValue(LeavesBlock.PERSISTENT, true);
        int h = 2 + rnd.nextInt(3);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < h; i++) {
            if (!Gen.isSoft(level.getBlockState(p.set(x, y + i, z)))) {
                return;
            }
            level.setBlock(p, log, 2);
        }
        double r = 1.6 + rnd.nextDouble() * 0.8;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -1; dy <= 2; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    double d = Math.sqrt(dx * dx + dy * dy * 1.8 + dz * dz);
                    if (d <= r + rnd.nextDouble() * 0.4) {
                        p.set(x + dx, y + h + dy, z + dz);
                        if (level.getBlockState(p).isAir()) {
                            level.setBlock(p, leaf, 2);
                        }
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------------------------------------------------------------
    // MONOLITOS

    // Menhir: losa alta y estrecha, enterrada en su base y a veces inclinada; musgo arriba y algún liquen brillante
    private boolean monolith(WorldGenLevel level, int x0, int z0, int cx, int gy, int cz, RandomSource rnd, Palette pal) {
        Gen.record("monolito", cx, gy, cz);
        return menhir(level, x0, z0, cx, cz, 4 + rnd.nextInt(12), 1 + rnd.nextInt(2), 1 + rnd.nextInt(2), rnd.nextFloat() < 0.4f ? 0.12 + rnd.nextDouble() * 0.25 : 0.0,
                rnd.nextDouble() * 6.28, rnd, pal);
    }

    private boolean menhir(WorldGenLevel level, int x0, int z0, int cx, int cz, int h, int halfW, int thick, double tilt, double ang, RandomSource rnd,
            Palette pal) {
        int gy = Gen.groundY(level, cx, cz);
        if (!level.getFluidState(new BlockPos(cx, gy + 1, cz)).isEmpty()) {
            return false;
        }
        double ux = Math.cos(ang), uz = Math.sin(ang);
        long seed = level.getSeed();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int topAt = Integer.MIN_VALUE;
        for (int y = -2; y <= h; y++) {
            double t = Math.max(0, y) / (double) h;
            double shift = tilt * Math.max(0, y);
            double w = (halfW + 0.5) * (1.0 - 0.3 * t * t) * (y >= h - 1 ? 0.75 : 1.0);
            double th = (thick * 0.5 + 0.35) * (1.0 - 0.2 * t);
            for (int a = -4; a <= 4; a++) {
                for (int b = -3; b <= 3; b++) {
                    // a: a lo ancho (perpendicular a la dirección de inclinación), b: grosor
                    double along = b - shift;
                    if (Math.abs(a) > w || Math.abs(along) > th) {
                        continue;
                    }
                    int x = cx + (int) Math.round(-uz * a + ux * b);
                    int z = cz + (int) Math.round(ux * a + uz * b);
                    if (!Gen.inBox(x0, z0, x, z)) {
                        continue;
                    }
                    p.set(x, gy + 1 + y, z);
                    if (canFill(level.getBlockState(p))) {
                        level.setBlock(p, monoRock(pal, x, p.getY(), z, seed), 2);
                        topAt = Math.max(topAt, p.getY());
                    }
                }
            }
        }
        decorateStone(level, x0, z0, cx, cz, gy, h, rnd, pal);
        return topAt > gy;
    }

    private static BlockState monoRock(Palette pal, int x, int y, int z, long seed) {
        if (pal == Palette.TEMPERATE || pal == Palette.WET || pal == Palette.COLD) {
            double v = Gen.rand01(seed, x, y, z);
            return (v < 0.4 ? Blocks.STONE : v < 0.65 ? Blocks.ANDESITE : v < 0.8 ? Blocks.MOSSY_COBBLESTONE : v < 0.9 ? Blocks.COBBLESTONE
                    : Blocks.TUFF).defaultBlockState();
        }
        return rock(pal, x, y, z, seed);
    }

    // Musgo encima y alrededor de la piedra, liquen brillante raro en una cara
    private static void decorateStone(WorldGenLevel level, int x0, int z0, int cx, int cz, int gy, int h, RandomSource rnd, Palette pal) {
        if (pal == Palette.DESERT || pal == Palette.BADLANDS) {
            return;
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                int x = cx + dx, z = cz + dz;
                if (!Gen.inBox(x0, z0, x, z)) {
                    continue;
                }
                int y = Gen.groundY(level, x, z);
                p.set(x, y + 1, z);
                if (!level.getBlockState(p).isAir() && !level.getBlockState(p).canBeReplaced()) {
                    continue;
                }
                boolean onStone = y > gy + 1;
                float ch = onStone ? 0.55f : 0.12f;
                if (pal == Palette.COLD) {
                    if (onStone && rnd.nextFloat() < 0.6f) {
                        level.setBlock(p, Blocks.SNOW.defaultBlockState(), 2);
                    }
                } else if (rnd.nextFloat() < ch) {
                    level.setBlock(p, Blocks.MOSS_CARPET.defaultBlockState(), 2);
                }
            }
        }
        if (rnd.nextFloat() < 0.25f) {
            // liquen brillante en una cara (de noche se ve)
            for (int i = 0; i < 6; i++) {
                int y = gy + 1 + rnd.nextInt(Math.max(1, h));
                Direction d = Direction.Plane.HORIZONTAL.getRandomDirection(rnd);
                for (int r = 4; r >= 1; r--) {
                    p.set(cx + d.getStepX() * r, y, cz + d.getStepZ() * r);
                    if (!Gen.inBox(x0, z0, p.getX(), p.getZ())) {
                        continue;
                    }
                    BlockPos wall = p.relative(d.getOpposite());
                    if (level.getBlockState(p).isAir() && level.getBlockState(wall).isFaceSturdy(level, wall, d)) {
                        level.setBlock(p, Blocks.GLOW_LICHEN.defaultBlockState().setValue(MultifaceBlock.getFaceProperty(d.getOpposite()), true), 2);
                        break;
                    }
                }
            }
        }
    }

    // Bloque errático: una roca grande y redondeada, medio enterrada
    private boolean boulder(WorldGenLevel level, int x0, int z0, int cx, int gy, int cz, RandomSource rnd, Palette pal) {
        double rx = 2.0 + rnd.nextDouble() * 2.5, ry = 1.6 + rnd.nextDouble() * 1.6, rz = 1.8 + rnd.nextDouble() * 2.2;
        double cy = gy + ry * 0.35;
        long seed = level.getSeed();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int R = (int) Math.ceil(Math.max(rx, rz)) + 1;
        for (int dx = -R; dx <= R; dx++) {
            for (int dz = -R; dz <= R; dz++) {
                if (!Gen.inBox(x0, z0, cx + dx, cz + dz)) {
                    continue;
                }
                for (int dy = -(int) ry - 2; dy <= (int) ry + 1; dy++) {
                    double y = cy + dy;
                    double d = (dx * dx) / (rx * rx) + (dy * dy) / (ry * ry) + (dz * dz) / (rz * rz);
                    double wob = 1.0 + 0.25 * N2.sample((cx + dx) / 3.0 + dy * 0.4, (cz + dz) / 3.0);
                    if (d > wob) {
                        continue;
                    }
                    p.set(cx + dx, (int) Math.round(y), cz + dz);
                    if (canFill(level.getBlockState(p))) {
                        level.setBlock(p, monoRock(pal, p.getX(), p.getY(), p.getZ(), seed), 2);
                    }
                }
            }
        }
        decorateStone(level, x0, z0, cx, cz, gy, (int) (ry * 2), rnd, pal);
        Gen.record("erratico", cx, gy, cz);
        return true;
    }

    // Crómlech: un círculo de menhires (y una piedra plana en el centro) en terreno llano. Muy raro
    private boolean cromlech(WorldGenLevel level, int x0, int z0, int cx, int gy, int cz, RandomSource rnd, Palette pal) {
        double R = 6.5 + rnd.nextDouble() * 4.0;
        int n = 8 + rnd.nextInt(5);
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6;
            int g = Gen.groundY(level, cx + (int) Math.round(Math.cos(a) * R), cz + (int) Math.round(Math.sin(a) * R));
            if (Math.abs(g - gy) > 2) {
                return false;
            }
        }
        double a0 = rnd.nextDouble() * 6.28;
        for (int i = 0; i < n; i++) {
            if (rnd.nextFloat() < 0.12f) {
                continue; // alguna piedra caída hace siglos
            }
            double a = a0 + i * Math.PI * 2 / n;
            int x = cx + (int) Math.round(Math.cos(a) * R);
            int z = cz + (int) Math.round(Math.sin(a) * R);
            menhir(level, x0, z0, x, z, 3 + rnd.nextInt(4), rnd.nextInt(2), 0, rnd.nextFloat() < 0.25f ? 0.15 : 0.0, a + Math.PI / 2, rnd, pal);
        }
        Gen.record("cromlech", cx, gy, cz);
        // Piedra central plana (de "altar")
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 0; dz++) {
                p.set(cx + dx, Gen.groundY(level, cx + dx, cz + dz) + 1, cz + dz);
                if (Gen.isSoft(level.getBlockState(p))) {
                    level.setBlock(p, Blocks.SMOOTH_STONE.defaultBlockState(), 2);
                }
            }
        }
        return true;
    }

    // ---------------------------------------------------------------------------------------------------------------------
    // ARCOS

    // Un arco orgánico: una curva entre dos pies bien apoyados, más gruesa en los pies, con grosor que varía y bordes erosionados
    // (no es un semicírculo: la altura sigue una curva aplanada y cada tramo tiene su grosor)
    private boolean arch(WorldGenLevel level, int x0, int z0, int cx, int cz, RandomSource rnd, Palette pal, boolean coast) {
        double ang = rnd.nextDouble() * Math.PI;
        double ux = Math.cos(ang), uz = Math.sin(ang);
        double th0 = 2.0 + rnd.nextDouble() * 1.4;
        double foot = th0 * 1.6;
        // Luz máxima para que todo quepa en la región: 15-36 bloques
        double maxHalf = Math.min(23.0 - foot - 1.0, 22.0 / Math.max(Math.abs(ux), Math.abs(uz)) - foot - 1.0);
        double half = Math.min(maxHalf, 7.5 + rnd.nextDouble() * 11.0);
        if (half < 7.0) {
            return false;
        }
        double ax = cx - ux * half, az = cz - uz * half, bx = cx + ux * half, bz = cz + uz * half;
        int ga = Gen.groundY(level, (int) Math.round(ax), (int) Math.round(az));
        int gb = Gen.groundY(level, (int) Math.round(bx), (int) Math.round(bz));
        if (Math.abs(ga - gb) > 10) {
            return false;
        }
        boolean wetA = !level.getFluidState(new BlockPos((int) Math.round(ax), ga + 1, (int) Math.round(az))).isEmpty();
        boolean wetB = !level.getFluidState(new BlockPos((int) Math.round(bx), gb + 1, (int) Math.round(bz))).isEmpty();
        if (!coast && (wetA || wetB) || coast && wetA && wetB && TerrainEngine.SEA - Math.min(ga, gb) > 8) {
            return false;
        }
        double rise = half * 2.0 * (0.4 + rnd.nextDouble() * 0.3) + Math.max(0, (coast ? TerrainEngine.SEA - Math.min(ga, gb) : 0));
        int baseHigh = Math.max(ga, gb);
        // El hueco del arco debe estar libre: el suelo en medio, bien por debajo de la clave
        int gmid = Gen.groundY(level, cx, cz);
        if (gmid > baseHigh + rise * 0.6 - th0 * 2) {
            return false;
        }
        long seed = level.getSeed();
        double ph = rnd.nextDouble() * 6.28;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int steps = (int) (half * 2.0 * 3.0 + rise * 3.0);
        for (int i = 0; i <= steps; i++) {
            double u = i / (double) steps;
            double s = Math.sin(Math.PI * u);
            double px = ax + (bx - ax) * u;
            double pz = az + (bz - az) * u;
            double yb = ga + (gb - ga) * u;
            double py = yb + (rise + baseHigh - yb) * Math.pow(s, 0.62);
            double th = th0 * (0.8 + 0.35 * Math.sin(u * 9.0 + ph) * 0.5 + 0.85 * Math.pow(1.0 - s, 2.0));
            double wPerp = th * 1.35;
            // Pies: se prolongan hacia abajo hasta meterse en el suelo
            double down = (u < 0.14 || u > 0.86) ? th + 4 : 0;
            stamp(level, x0, z0, px, py, pz, th, wPerp, down, ux, uz, pal, seed, p);
        }
        Gen.record(coast ? "arco-costa" : "arco-tierra", cx, Gen.groundY(level, cx, cz), cz);
        return true;
    }

    // Pone una "bola" de roca (más ancha de lado que de alto) en un punto de la curva; down > 0 alarga hacia abajo (pies)
    private static void stamp(WorldGenLevel level, int x0, int z0, double px, double py, double pz, double th, double wPerp, double down, double ux, double uz,
            Palette pal, long seed, BlockPos.MutableBlockPos p) {
        int R = (int) Math.ceil(Math.max(th, wPerp)) + 1;
        int x1 = (int) Math.floor(px), y1 = (int) Math.floor(py), z1 = (int) Math.floor(pz);
        for (int dx = -R; dx <= R; dx++) {
            for (int dz = -R; dz <= R; dz++) {
                int x = x1 + dx, z = z1 + dz;
                if (!Gen.inBox(x0, z0, x, z)) {
                    continue;
                }
                double ox = x + 0.5 - px, oz = z + 0.5 - pz;
                double along = ox * ux + oz * uz;
                double perp = -ox * uz + oz * ux;
                double hor = (along * along) / (th * th) + (perp * perp) / (wPerp * wPerp);
                if (hor > 1.15) {
                    continue;
                }
                int yLow = (int) Math.floor(py - th - down);
                for (int y = yLow; y <= y1 + R; y++) {
                    double oy = y + 0.5 - py;
                    double vy = oy < 0 && down > 0 ? Math.max(0, oy + down) : oy;
                    double d = hor + (vy * vy) / (th * th);
                    double wob = 1.0 + 0.22 * N2.sample(x / 4.0 + y * 0.3, z / 4.0 - y * 0.2);
                    if (d > wob) {
                        continue;
                    }
                    p.set(x, y, z);
                    BlockState s = level.getBlockState(p);
                    if (canFill(s)) {
                        level.setBlock(p, rock(pal, x, y, z, seed), 2);
                    }
                }
            }
        }
    }
}
