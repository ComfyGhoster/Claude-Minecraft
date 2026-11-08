package com.comfyghoster.comfyscompanions;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import javax.annotation.Nullable;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

// Lo que el mundo recuerda de la compañera de cada jugador. Se guarda con el mundo (archivo data/comfyscompanions.dat).
// Sirve para: saber si ya se le dio su compañera, dónde la vimos por última vez, y guardarla "en el bolsillo"
// (con todo su equipo) cuando se le manda lejos.
public class CompanionData extends SavedData {
    private static final String FILE_NAME = "comfyscompanions";

    public enum State {
        NONE,       // todavía no tiene compañera
        FOLLOWING,  // la acompaña (o está cargada en algún sitio del mundo)
        DISMISSED,  // mandada lejos: guardada en `stored` hasta que se la llame
        LOST        // murió y reapareció lejos: hay que encontrarla
    }

    public static class Entry {
        public boolean given;
        public State state = State.NONE;
        @Nullable public UUID companion;
        @Nullable public CompoundTag stored;
        // Última posición conocida (para poder cargar la zona cuando se la llama desde lejos)
        public String dimension = "minecraft:overworld";
        public double x;
        public double y;
        public double z;
    }

    private final Map<UUID, Entry> entries = new HashMap<>();

    public static CompanionData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(CompanionData::new, CompanionData::load), FILE_NAME);
    }

    public Entry entry(UUID owner) {
        return entries.computeIfAbsent(owner, id -> new Entry());
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Map.Entry<UUID, Entry> mapEntry : entries.entrySet()) {
            Entry entry = mapEntry.getValue();
            CompoundTag item = new CompoundTag();
            item.putUUID("Owner", mapEntry.getKey());
            item.putBoolean("Given", entry.given);
            item.putString("State", entry.state.name());
            if (entry.companion != null) {
                item.putUUID("Companion", entry.companion);
            }
            if (entry.stored != null) {
                item.put("Stored", entry.stored);
            }
            item.putString("Dim", entry.dimension);
            item.putDouble("X", entry.x);
            item.putDouble("Y", entry.y);
            item.putDouble("Z", entry.z);
            list.add(item);
        }
        tag.put("Entries", list);
        return tag;
    }

    private static CompanionData load(CompoundTag tag, HolderLookup.Provider registries) {
        CompanionData data = new CompanionData();
        ListTag list = tag.getList("Entries", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag item = list.getCompound(i);
            Entry entry = new Entry();
            entry.given = item.getBoolean("Given");
            try {
                entry.state = State.valueOf(item.getString("State"));
            } catch (IllegalArgumentException e) {
                entry.state = State.NONE;
            }
            if (item.hasUUID("Companion")) {
                entry.companion = item.getUUID("Companion");
            }
            if (item.contains("Stored", Tag.TAG_COMPOUND)) {
                entry.stored = item.getCompound("Stored");
            }
            entry.dimension = item.getString("Dim");
            entry.x = item.getDouble("X");
            entry.y = item.getDouble("Y");
            entry.z = item.getDouble("Z");
            data.entries.put(item.getUUID("Owner"), entry);
        }
        return data;
    }
}
