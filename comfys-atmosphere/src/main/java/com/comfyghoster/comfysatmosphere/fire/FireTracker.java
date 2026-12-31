package com.comfyghoster.comfysatmosphere.fire;

import java.util.function.LongConsumer;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

// Dónde hay FUEGO en el mundo cargado (para las marcas de quemado, las brasas y el humo). Se apunta cada fuego que aparece o se apaga
// (onBlockChanged, desde ClientLevelMixin) y, al llegar un trozo de mundo, se buscan los que ya tenía (solo en las secciones que pueden
// tenerlo: Minecraft guarda qué bloques hay en cada sección y lo dice al momento con maybeHas)
public final class FireTracker {
    // Trozo de mundo (ChunkPos.toLong) -> posiciones de sus fuegos (BlockPos.asLong)
    private static final Long2ObjectOpenHashMap<LongOpenHashSet> BY_CHUNK = new Long2ObjectOpenHashMap<>();

    private FireTracker() {
    }

    public static boolean isFire(BlockState state) {
        return state.is(BlockTags.FIRE);
    }

    public static void onBlockChanged(BlockPos pos, BlockState oldState, BlockState newState) {
        boolean was = isFire(oldState);
        boolean now = isFire(newState);
        if (now && !was) {
            add(pos.asLong());
        } else if (was && !now) {
            remove(pos.asLong());
            // Se ha apagado (o se ha consumido lo que ardía): quedan las marcas de quemado alrededor
            BurnMarks.fireOut(pos, oldState.is(Blocks.SOUL_FIRE));
        }
    }

    public static void onChunkLoaded(LevelChunk chunk) {
        long key = chunk.getPos().toLong();
        BY_CHUNK.remove(key);
        LevelChunkSection[] sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (section == null || section.hasOnlyAir() || !section.maybeHas(FireTracker::isFire)) {
                continue;
            }
            int baseX = chunk.getPos().getMinBlockX();
            int baseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
            int baseZ = chunk.getPos().getMinBlockZ();
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        if (isFire(section.getBlockState(x, y, z))) {
                            add(BlockPos.asLong(baseX + x, baseY + y, baseZ + z));
                        }
                    }
                }
            }
        }
    }

    public static void onChunkUnloaded(ChunkPos chunk) {
        BY_CHUNK.remove(chunk.toLong());
    }

    public static void clear() {
        BY_CHUNK.clear();
    }

    private static void add(long pos) {
        long chunk = ChunkPos.asLong(SectionPos.blockToSectionCoord(BlockPos.getX(pos)), SectionPos.blockToSectionCoord(BlockPos.getZ(pos)));
        BY_CHUNK.computeIfAbsent(chunk, k -> new LongOpenHashSet()).add(pos);
    }

    private static void remove(long pos) {
        long chunk = ChunkPos.asLong(SectionPos.blockToSectionCoord(BlockPos.getX(pos)), SectionPos.blockToSectionCoord(BlockPos.getZ(pos)));
        LongOpenHashSet set = BY_CHUNK.get(chunk);
        if (set != null) {
            set.remove(pos);
            if (set.isEmpty()) {
                BY_CHUNK.remove(chunk);
            }
        }
    }

    // Llama a "action" con cada fuego a menos de "radius" bloques (en horizontal) de (x, z)
    public static void forEachNear(double x, double z, double radius, LongConsumer action) {
        int cx = SectionPos.blockToSectionCoord(x);
        int cz = SectionPos.blockToSectionCoord(z);
        int r = (int) Math.ceil(radius / 16.0);
        double r2 = radius * radius;
        for (Long2ObjectMap.Entry<LongOpenHashSet> entry : BY_CHUNK.long2ObjectEntrySet()) {
            long key = entry.getLongKey();
            if (Math.abs(ChunkPos.getX(key) - cx) > r || Math.abs(ChunkPos.getZ(key) - cz) > r) {
                continue;
            }
            var it = entry.getValue().iterator();
            while (it.hasNext()) {
                long pos = it.nextLong();
                double dx = BlockPos.getX(pos) + 0.5 - x;
                double dz = BlockPos.getZ(pos) + 0.5 - z;
                if (dx * dx + dz * dz <= r2) {
                    action.accept(pos);
                }
            }
        }
    }
}
