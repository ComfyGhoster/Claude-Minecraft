package com.comfyghoster.comfysterrain.worldgen;

import java.util.Map;

import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;

// Ayudas comunes de las formaciones (lava, rocas, palmeras): ver si hay aldeas cerca, encontrar el suelo, la caja de escritura...
//   Un "feature" solo puede escribir en su chunk y en los 8 de alrededor (una caja de 48x48 bloques): todo se comprueba con inBox
public final class Gen {
    private Gen() {
    }

    // (solo para las pruebas: si está activado, las formaciones apuntan dónde se han puesto)
    public static volatile boolean RECORD = false;
    public static final java.util.concurrent.ConcurrentLinkedQueue<Object[]> SPOTS = new java.util.concurrent.ConcurrentLinkedQueue<>();

    static void record(String type, int x, int y, int z) {
        if (RECORD && SPOTS.size() < 4000) {
            SPOTS.add(new Object[] { type, x, y, z });
        }
    }

    // La caja donde un feature del chunk (x0, z0) puede escribir
    static boolean inBox(int x0, int z0, int x, int z) {
        return x >= x0 - 16 && x < x0 + 32 && z >= z0 - 16 && z < z0 + 32;
    }

    // ¿Hay una estructura de superficie (aldea, templo, puesto de saqueadores...) en este chunk o en los de alrededor?
    // Las de bajo tierra (minas, ciudades antiguas) no cuentan: no se ven
    static boolean nearSurfaceStructure(WorldGenLevel level, int x0, int z0, int radiusChunks) {
        ChunkPos c = new ChunkPos(x0 >> 4, z0 >> 4);
        for (int i = -radiusChunks; i <= radiusChunks; i++) {
            for (int j = -radiusChunks; j <= radiusChunks; j++) {
                if (Math.abs(i) > 1 || Math.abs(j) > 1) {
                    continue; // (fuera de la región no se puede leer)
                }
                ChunkAccess ch = level.getChunk(c.x + i, c.z + j);
                if (hasSurface(ch.getAllReferences()) || hasSurface(ch.getAllStarts())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasSurface(Map<Structure, ?> map) {
        for (Map.Entry<Structure, ?> e : map.entrySet()) {
            Object v = e.getValue();
            if (v instanceof LongSet ls && ls.isEmpty()) {
                continue;
            }
            GenerationStep.Decoration step = e.getKey().step();
            if (step == GenerationStep.Decoration.SURFACE_STRUCTURES || step == GenerationStep.Decoration.LOCAL_MODIFICATIONS) {
                return true;
            }
        }
        return false;
    }

    // Lo que se considera "suelo" natural (para apoyar formaciones y cambiarle el material)
    static boolean isGround(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.GRAVEL)
                || s.is(BlockTags.TERRACOTTA) || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE) || s.is(Blocks.SNOW_BLOCK)
                || s.is(Blocks.CLAY) || s.is(Blocks.COBBLESTONE) || s.is(Blocks.MOSSY_COBBLESTONE) || s.is(Blocks.PACKED_ICE)
                || s.is(Blocks.BASALT) || s.is(Blocks.BLACKSTONE) || s.is(Blocks.MAGMA_BLOCK) || s.is(Blocks.SMOOTH_BASALT)
                || s.is(Blocks.OBSIDIAN) || s.is(Blocks.CALCITE) || s.is(Blocks.MUD);
    }

    // Plantas, hojas, troncos... lo que hay que quitar para que no arda junto a la lava
    static boolean isFlammableDeco(BlockState s) {
        return s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) || s.is(BlockTags.REPLACEABLE_BY_TREES) || s.is(BlockTags.FLOWERS)
                || s.is(Blocks.VINE) || s.is(Blocks.MOSS_CARPET) || s.is(Blocks.SWEET_BERRY_BUSH) || s.is(Blocks.BAMBOO)
                || s.is(Blocks.COCOA) || s.is(BlockTags.SAPLINGS) || s.is(Blocks.SUGAR_CANE) || s.is(Blocks.PUMPKIN) || s.is(Blocks.MELON);
    }

    // Lo que puede ocupar una formación sin romper nada importante (aire, agua, plantas, nieve)
    static boolean isSoft(BlockState s) {
        return s.isAir() || s.canBeReplaced() || s.is(BlockTags.LEAVES) || s.is(Blocks.SNOW) || s.is(Blocks.WATER);
    }

    // Altura del bloque sólido más alto de la columna (saltando hojas, troncos, plantas y agua)
    static int groundY(WorldGenLevel level, int x, int z) {
        int y = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, y, z);
        int min = level.getMinBuildHeight();
        while (y > min) {
            BlockState s = level.getBlockState(p.setY(y));
            if (!s.is(BlockTags.LEAVES) && !s.is(BlockTags.LOGS) && !s.canBeReplaced() && !s.isAir()) {
                break;
            }
            y--;
        }
        return y;
    }

    static Block pick(Block[] arr, RandomSource rnd) {
        return arr[rnd.nextInt(arr.length)];
    }

    static void set(WorldGenLevel level, BlockPos p, BlockState s) {
        level.setBlock(p, s, 2);
    }

    static void set(WorldGenLevel level, BlockPos p, Block b) {
        level.setBlock(p, b.defaultBlockState(), 2);
    }

    static double smooth(double a, double b, double x) {
        double t = Math.max(0.0, Math.min(1.0, (x - a) / (b - a)));
        return t * t * (3.0 - 2.0 * t);
    }

    static long hash(long a, long b, long c) {
        long z = a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL ^ c * 0x165667B19E3779F9L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    // Número 0..1 fijo para una posición (para manchas de material sin depender del orden en que se generen los chunks)
    static double rand01(long seed, int x, int y, int z) {
        return ((hash(seed, x * 31L + y, z) >>> 11) & 0xFFFFF) / (double) 0x100000; // [0, 1): nunca llega a 1 (si no, un índice se sale de la lista)
    }
}
