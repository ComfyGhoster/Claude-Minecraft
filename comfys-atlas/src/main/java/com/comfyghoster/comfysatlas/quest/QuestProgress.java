package com.comfyghoster.comfysatlas.quest;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.util.INBTSerializable;

// LAS MISIONES DE UN JUGADOR (se guardan dentro de su archivo de jugador, como "attachment"): cuáles tiene, cuáles completó, cuánto
// lleva de cada objetivo (por id de objetivo, así si se retoca el JSON no se mezclan) y qué misiones automáticas ya se le dieron
public class QuestProgress implements INBTSerializable<CompoundTag> {
    public static final class Entry {
        public boolean completed;
        public long startedAt;
        public final Map<String, Integer> progress = new HashMap<>();

        public int get(String objective) {
            return progress.getOrDefault(objective, 0);
        }
    }

    private final Map<ResourceLocation, Entry> entries = new LinkedHashMap<>();
    private final Set<ResourceLocation> autoGiven = new HashSet<>();

    public Map<ResourceLocation, Entry> entries() {
        return entries;
    }

    @Nullable
    public Entry get(ResourceLocation id) {
        return entries.get(id);
    }

    public Set<ResourceLocation> autoGiven() {
        return autoGiven;
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        entries.forEach((id, entry) -> list.add(writeEntry(id, entry)));
        tag.put("quests", list);
        ListTag given = new ListTag();
        autoGiven.forEach(id -> given.add(StringTag.valueOf(id.toString())));
        tag.put("auto_given", given);
        return tag;
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag tag) {
        entries.clear();
        autoGiven.clear();
        for (Tag element : tag.getList("quests", Tag.TAG_COMPOUND)) {
            CompoundTag quest = (CompoundTag) element;
            ResourceLocation id = ResourceLocation.tryParse(quest.getString("id"));
            if (id != null) {
                entries.put(id, readEntry(quest));
            }
        }
        for (Tag element : tag.getList("auto_given", Tag.TAG_STRING)) {
            ResourceLocation id = ResourceLocation.tryParse(element.getAsString());
            if (id != null) {
                autoGiven.add(id);
            }
        }
    }

    public static CompoundTag writeEntry(ResourceLocation id, Entry entry) {
        CompoundTag quest = new CompoundTag();
        quest.putString("id", id.toString());
        quest.putBoolean("completed", entry.completed);
        quest.putLong("started", entry.startedAt);
        CompoundTag progress = new CompoundTag();
        entry.progress.forEach(progress::putInt);
        quest.put("progress", progress);
        return quest;
    }

    public static Entry readEntry(CompoundTag quest) {
        Entry entry = new Entry();
        entry.completed = quest.getBoolean("completed");
        entry.startedAt = quest.getLong("started");
        CompoundTag progress = quest.getCompound("progress");
        for (String key : progress.getAllKeys()) {
            entry.progress.put(key, progress.getInt(key));
        }
        return entry;
    }
}
