package com.comfyghoster.comfysatlas.quest;

import java.util.HashMap;
import java.util.Map;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.google.gson.Gson;
import com.google.gson.JsonElement;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

// Lee las misiones de los datapacks: todos los JSON de data/<mod>/comfysatlas_quests/ (también en subcarpetas). El id de cada misión es
// <mod>:<ruta sin .json>, p. ej. data/comfysatlas/comfysatlas_quests/ejemplos/primeros_pasos.json → comfysatlas:ejemplos/primeros_pasos
public class QuestLoader extends SimpleJsonResourceReloadListener {
    public static final String DIRECTORY = "comfysatlas_quests";

    public QuestLoader() {
        super(new Gson(), DIRECTORY);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, QuestDefinition> quests = new HashMap<>();
        files.forEach((id, json) -> {
            try {
                quests.put(id, QuestDefinition.parse(id, json.getAsJsonObject()));
            } catch (RuntimeException e) {
                ComfysAtlas.LOGGER.error("[Comfy's Atlas] Could not read the quest {}: {}", id, e.getMessage());
            }
        });
        QuestRegistry.setDataQuests(quests);
        ComfysAtlas.LOGGER.info("[Comfy's Atlas] Loaded {} quests from datapacks", quests.size());
    }
}
