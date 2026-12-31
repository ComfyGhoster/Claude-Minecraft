package com.comfyghoster.comfystimber;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;

// RECONOCER UN ÁRBOL (de Minecraft o de cualquier mod): desde el tronco golpeado se buscan los troncos conectados hacia arriba
// (también en diagonal: ramas) por las etiquetas de troncos, y desde ellos las hojas por la etiqueta de hojas / la clase LeavesBlock.
// Solo cuenta como árbol si tiene HOJAS NATURALES (las que pone un jugador llevan "persistent" y no cuentan): así una casa de troncos no
// se tala. También se llevan lo que cuelga del árbol (lianas, cacao, las manzanas de Comfy's Vegetation...)
public final class Trees {
    // Lo que se cae con el árbol
    public record Tree(List<BlockPos> logs, List<BlockPos> foliage, List<BlockPos> base, int naturalLeaves) {
        public int size() {
            return logs.size() + foliage.size();
        }
    }

    private static final int LEAF_REACH = 6;
    private static final int MIN_NATURAL_LEAVES = 3;

    private Trees() {
    }

    public static boolean isLog(BlockState state) {
        return state.is(BlockTags.LOGS) && !state.is(ComfysTimber.STUMP.get());
    }

    public static boolean isLeaves(BlockState state) {
        return state.is(BlockTags.LEAVES) || state.getBlock() instanceof LeavesBlock;
    }

    static boolean naturalLeaves(BlockState state) {
        return !state.hasProperty(LeavesBlock.PERSISTENT) || !state.getValue(LeavesBlock.PERSISTENT);
    }

    // Lo que cuelga del árbol y debe caer con él
    static boolean attached(BlockState state) {
        if (state.getBlock() instanceof VineBlock || state.getBlock() instanceof CocoaBlock) {
            return true;
        }
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return id.contains("apple") || id.contains("hanging_fruit") || id.contains("fruit");
    }

    // El árbol que hay desde "cut" hacia arriba, o null si no es un árbol natural. placed = troncos puestos por jugadores
    public static Tree find(Level level, BlockPos cut, int maxLogs, Predicate<BlockPos> placed) {
        BlockState start = level.getBlockState(cut);
        if (!isLog(start) || placed.test(cut)) {
            return null;
        }
        List<BlockPos> logs = new ArrayList<>();
        LongOpenHashSet seen = new LongOpenHashSet();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(cut.immutable());
        seen.add(cut.asLong());
        while (!queue.isEmpty() && logs.size() < maxLogs) {
            BlockPos p = queue.poll();
            logs.add(p);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = 0; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) {
                            continue;
                        }
                        BlockPos n = p.offset(dx, dy, dz);
                        // (a la altura del corte, solo vecinos rectos: así un árbol vecino tocando en diagonal no se cuela)
                        if (n.getY() < cut.getY() || (n.getY() == cut.getY() && dx != 0 && dz != 0) || seen.contains(n.asLong())) {
                            continue;
                        }
                        // (solo se marcan los troncos: las hojas de al lado las busca el paso siguiente)
                        if (isLog(level.getBlockState(n)) && !placed.test(n)) {
                            seen.add(n.asLong());
                            queue.add(n);
                        }
                    }
                }
            }
        }
        // Las hojas (y lo que cuelga), a pocos pasos de algún tronco
        List<BlockPos> foliage = new ArrayList<>();
        Long2IntOpenHashMap dist = new Long2IntOpenHashMap();
        ArrayDeque<BlockPos> leafQueue = new ArrayDeque<>();
        for (BlockPos log : logs) {
            for (BlockPos n : neighbors(log)) {
                long key = n.asLong();
                if (!seen.contains(key) && !dist.containsKey(key)) {
                    dist.put(key, 1);
                    leafQueue.add(n);
                }
            }
        }
        int natural = 0;
        while (!leafQueue.isEmpty() && foliage.size() < maxLogs * 6) {
            BlockPos p = leafQueue.poll();
            BlockState state = level.getBlockState(p);
            int d = dist.get(p.asLong());
            boolean leaves = isLeaves(state);
            if (leaves && naturalLeaves(state) && p.getY() >= cut.getY()) {
                foliage.add(p);
                natural++;
                if (d < LEAF_REACH) {
                    for (BlockPos n : neighbors(p)) {
                        long key = n.asLong();
                        if (!seen.contains(key) && !dist.containsKey(key)) {
                            dist.put(key, d + 1);
                            leafQueue.add(n);
                        }
                    }
                }
            } else if (!leaves && attached(state)) {
                foliage.add(p);
            }
        }
        if (natural < MIN_NATURAL_LEAVES) {
            return null;
        }
        List<BlockPos> base = new ArrayList<>();
        for (BlockPos log : logs) {
            if (log.getY() == cut.getY()) {
                base.add(log);
            }
        }
        return new Tree(logs, foliage, base, natural);
    }

    private static BlockPos[] neighbors(BlockPos p) {
        return new BlockPos[] { p.above(), p.below(), p.north(), p.south(), p.east(), p.west() };
    }
}
