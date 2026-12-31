package com.comfyghoster.comfysatlas.quest;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

// UNA MISIÓN, tal como viene en su JSON (de un datapack: data/<mod>/comfysatlas_quests/<nombre>.json, o de otro mod con AtlasQuests).
// Se guarda también el JSON original ("source"): es lo que viaja al cliente, que lo vuelve a leer igual (así hay un solo formato).
//
// Formato:
// {
//   "category": "Tutorial" o {"translate": "clave"},  (las misiones se agrupan por categoría en el diario)
//   "title": ..., "description": ...,                 (texto o {"translate": "clave"})
//   "icon": "minecraft:compass",                       (opcional)
//   "auto_start": true,                                (se da sola a cada jugador al entrar)
//   "example": true,                                   (es de ejemplo: se quita con la opción exampleQuests)
//   "objectives": [ {"id": "...", "type": "kill|collect|talk|location|custom", ...} ],   (ver QuestObjective)
//   "rewards": {"items": [{"item": "minecraft:bread", "count": 4}], "xp": 20},
//   "next": "mod:otra_mision"                          (opcional: se da al completar esta)
// }
public record QuestDefinition(ResourceLocation id, Component category, Component title, Component description, @Nullable Item icon,
        List<QuestObjective> objectives, List<ItemStack> rewardItems, int rewardXp, boolean autoStart, boolean example,
        @Nullable ResourceLocation next, JsonObject source) {

    public static QuestDefinition parse(ResourceLocation id, JsonObject json) {
        Component category = json.has("category") ? text(json.get("category")) : Component.translatable("comfysatlas.quest.category.misc");
        Component title = json.has("title") ? text(json.get("title")) : Component.literal(id.getPath());
        Component description = json.has("description") ? text(json.get("description")) : Component.empty();
        Item icon = null;
        if (json.has("icon")) {
            icon = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(json.get("icon").getAsString())).orElse(null);
        }
        List<QuestObjective> objectives = new ArrayList<>();
        if (json.has("objectives")) {
            JsonArray array = json.getAsJsonArray("objectives");
            for (int i = 0; i < array.size(); i++) {
                objectives.add(QuestObjective.parse(array.get(i).getAsJsonObject(), i));
            }
        }
        List<ItemStack> items = new ArrayList<>();
        int xp = 0;
        if (json.has("rewards")) {
            JsonObject rewards = json.getAsJsonObject("rewards");
            if (rewards.has("items")) {
                for (JsonElement element : rewards.getAsJsonArray("items")) {
                    JsonObject entry = element.getAsJsonObject();
                    Item item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(str(entry, "item", "minecraft:air"))).orElse(Items.AIR);
                    if (item != Items.AIR) {
                        items.add(new ItemStack(item, entry.has("count") ? entry.get("count").getAsInt() : 1));
                    }
                }
            }
            xp = rewards.has("xp") ? rewards.get("xp").getAsInt() : 0;
        }
        boolean autoStart = json.has("auto_start") && json.get("auto_start").getAsBoolean();
        boolean example = json.has("example") && json.get("example").getAsBoolean();
        ResourceLocation next = json.has("next") ? ResourceLocation.parse(json.get("next").getAsString()) : null;
        return new QuestDefinition(id, category, title, description, icon, List.copyOf(objectives), List.copyOf(items), xp, autoStart, example,
                next, json);
    }

    @Nullable
    public QuestObjective objective(String objectiveId) {
        for (QuestObjective objective : objectives) {
            if (objective.id().equals(objectiveId)) {
                return objective;
            }
        }
        return null;
    }

    // Un texto: "hola" o {"translate": "clave"} o cualquier texto de Minecraft en JSON
    static Component text(JsonElement element) {
        if (element.isJsonPrimitive()) {
            return Component.literal(element.getAsString());
        }
        return ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, element).result().orElse(Component.literal(element.toString()));
    }

    static String str(JsonObject json, String key, @Nullable String fallback) {
        return json.has(key) ? json.get(key).getAsString() : fallback;
    }
}
