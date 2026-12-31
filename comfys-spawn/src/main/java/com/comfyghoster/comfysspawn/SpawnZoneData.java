package com.comfyghoster.comfysspawn;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

// Lo que el mod RECUERDA de cada mundo (se guarda en <mundo>/data/comfysspawn_zone.dat, "SavedData"):
//  - checked: si ya se decidió algo para este mundo (construir o no), para no volver a hacerlo nunca
//  - built: si la cúpula se construyó
//  - spawn / yaw: el punto del interior donde aparece el jugador y hacia dónde mira
//  - center / door: el centro de la cúpula y el núcleo de la puerta (los usa la prueba de desarrollo)
public final class SpawnZoneData extends SavedData {
    private static final String NAME = "comfysspawn_zone";
    public boolean checked;
    public boolean built;
    public BlockPos spawn = BlockPos.ZERO;
    public float yaw;
    public BlockPos center = BlockPos.ZERO;
    public BlockPos door = BlockPos.ZERO;
    public BlockPos chest = BlockPos.ZERO;

    public static SpawnZoneData of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(SpawnZoneData::new, SpawnZoneData::load), NAME);
    }

    private static SpawnZoneData load(CompoundTag tag, HolderLookup.Provider registries) {
        SpawnZoneData d = new SpawnZoneData();
        d.checked = tag.getBoolean("checked");
        d.built = tag.getBoolean("built");
        d.spawn = BlockPos.of(tag.getLong("spawn"));
        d.yaw = tag.getFloat("yaw");
        d.center = BlockPos.of(tag.getLong("center"));
        d.door = BlockPos.of(tag.getLong("door"));
        d.chest = BlockPos.of(tag.getLong("chest"));
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putBoolean("checked", checked);
        tag.putBoolean("built", built);
        tag.putLong("spawn", spawn.asLong());
        tag.putFloat("yaw", yaw);
        tag.putLong("center", center.asLong());
        tag.putLong("door", door.asLong());
        tag.putLong("chest", chest.asLong());
        return tag;
    }
}
