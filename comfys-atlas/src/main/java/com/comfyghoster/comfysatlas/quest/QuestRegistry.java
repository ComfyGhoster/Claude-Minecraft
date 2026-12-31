package com.comfyghoster.comfysatlas.quest;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jetbrains.annotations.Nullable;

import com.comfyghoster.comfysatlas.CommonConfig;

import net.minecraft.resources.ResourceLocation;

// TODAS LAS MISIONES que existen en el servidor: las de los datapacks (se cambian con /reload) y las que registran otros mods por código
// (AtlasQuests.register: se mantienen aunque se recarguen los datapacks). Si un id está en los dos sitios, gana el datapack (así un
// datapack puede retocar la misión de un mod)
public final class QuestRegistry {
    private static volatile Map<ResourceLocation, QuestDefinition> fromData = Map.of();
    private static final Map<ResourceLocation, QuestDefinition> FROM_CODE = new ConcurrentHashMap<>();

    private QuestRegistry() {
    }

    static void setDataQuests(Map<ResourceLocation, QuestDefinition> quests) {
        fromData = Map.copyOf(quests);
    }

    public static void registerCode(QuestDefinition quest) {
        FROM_CODE.put(quest.id(), quest);
    }

    @Nullable
    public static QuestDefinition get(ResourceLocation id) {
        QuestDefinition quest = fromData.get(id);
        if (quest == null) {
            quest = FROM_CODE.get(id);
        }
        if (quest != null && quest.example() && !exampleQuestsOn()) {
            return null;
        }
        return quest;
    }

    public static Collection<QuestDefinition> all() {
        Map<ResourceLocation, QuestDefinition> all = new LinkedHashMap<>(FROM_CODE);
        all.putAll(fromData);
        if (!exampleQuestsOn()) {
            all.values().removeIf(QuestDefinition::example);
        }
        return all.values();
    }

    private static boolean exampleQuestsOn() {
        try {
            return CommonConfig.EXAMPLE_QUESTS.get();
        } catch (IllegalStateException e) {
            // (la configuración aún no está cargada)
            return true;
        }
    }
}
