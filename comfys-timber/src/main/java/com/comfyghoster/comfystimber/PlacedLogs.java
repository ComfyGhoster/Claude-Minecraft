package com.comfyghoster.comfystimber;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

// Los TRONCOS COLOCADOS POR JUGADORES, guardados con el mundo (uno por dimensión): esos nunca se talan, se rompen normal (así una cabaña
// de troncos no se cae entera al quitar un bloque)
public final class PlacedLogs extends SavedData {
    private static final String NAME = "comfystimber_placed_logs";
    private final LongOpenHashSet positions = new LongOpenHashSet();

    public static PlacedLogs of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(PlacedLogs::new, PlacedLogs::load), NAME);
    }

    private static PlacedLogs load(CompoundTag tag, HolderLookup.Provider registries) {
        PlacedLogs data = new PlacedLogs();
        for (long p : tag.getLongArray("positions")) {
            data.positions.add(p);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put("positions", new LongArrayTag(positions.toLongArray()));
        return tag;
    }

    public boolean contains(BlockPos pos) {
        return positions.contains(pos.asLong());
    }

    public void add(BlockPos pos) {
        if (positions.add(pos.asLong())) {
            setDirty();
        }
    }

    public void remove(BlockPos pos) {
        if (positions.remove(pos.asLong())) {
            setDirty();
        }
    }
}
