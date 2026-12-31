package com.comfyghoster.comfysatlas.api;

import java.util.Collection;

import org.jetbrains.annotations.Nullable;

import com.comfyghoster.comfysatlas.quest.QuestDefinition;
import com.comfyghoster.comfysatlas.quest.QuestManager;
import com.comfyghoster.comfysatlas.quest.QuestProgress;
import com.comfyghoster.comfysatlas.quest.QuestRegistry;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

// LA API DE MISIONES de Comfy's Atlas: lo que pueden usar otros mods (Comfy's Companions, Comfy's Tales, los futuros NPC...). Todo se
// llama en el SERVIDOR. Para no depender del Atlas a la fuerza, un mod puede comprobar antes ModList.get().isLoaded("comfysatlas").
//
// Ejemplos:
//   // Registrar una misión desde código (mismo formato que los JSON de los datapacks)
//   AtlasQuests.register(AtlasQuests.quest(ResourceLocation.fromNamespaceAndPath("comfyscompanions", "la_granja"))
//           .category("comfyscompanions.quest.category.granja").title("comfyscompanions.quest.granja.title")
//           .description("comfyscompanions.quest.granja.desc")
//           .collect("trigo", "minecraft:wheat", 10, true)
//           .talk("volver", "comfyscompanions:granjera")
//           .rewardItem("minecraft:emerald", 3).rewardXp(25));
//   // Un NPC da la misión, y cuenta que hablaste con él
//   AtlasQuests.give(player, id);
//   AtlasQuests.talkedTo(player, ResourceLocation.fromNamespaceAndPath("comfyscompanions", "granjera"));
//   // Un objetivo "custom" que avanza tu mod
//   AtlasQuests.progress(player, id, "encender_hoguera", 1);
public final class AtlasQuests {
    private AtlasQuests() {
    }

    // ---------- definir misiones ----------

    // Registra (o sustituye) una misión desde código. Se mantiene aunque se recarguen los datapacks
    public static QuestDefinition register(ResourceLocation id, JsonObject json) {
        QuestDefinition quest = QuestDefinition.parse(id, json);
        QuestRegistry.registerCode(quest);
        return quest;
    }

    public static QuestDefinition register(Builder builder) {
        return register(builder.id, builder.json);
    }

    // Lo mismo, con el JSON en texto
    public static QuestDefinition register(ResourceLocation id, String json) {
        return register(id, JsonParser.parseString(json).getAsJsonObject());
    }

    public static Builder quest(ResourceLocation id) {
        return new Builder(id);
    }

    @Nullable
    public static QuestDefinition get(ResourceLocation id) {
        return QuestRegistry.get(id);
    }

    public static Collection<QuestDefinition> all() {
        return QuestRegistry.all();
    }

    // ---------- el progreso de un jugador ----------

    public static boolean give(ServerPlayer player, ResourceLocation id) {
        return QuestManager.give(player, id);
    }

    public static boolean complete(ServerPlayer player, ResourceLocation id) {
        return QuestManager.complete(player, id);
    }

    public static boolean reset(ServerPlayer player, ResourceLocation id) {
        return QuestManager.reset(player, id);
    }

    public static boolean isActive(ServerPlayer player, ResourceLocation id) {
        QuestProgress.Entry entry = QuestManager.data(player).get(id);
        return entry != null && !entry.completed;
    }

    public static boolean isCompleted(ServerPlayer player, ResourceLocation id) {
        QuestProgress.Entry entry = QuestManager.data(player).get(id);
        return entry != null && entry.completed;
    }

    // Cuánto lleva de un objetivo (0 si no tiene la misión)
    public static int getProgress(ServerPlayer player, ResourceLocation id, String objective) {
        QuestProgress.Entry entry = QuestManager.data(player).get(id);
        return entry == null ? 0 : entry.get(objective);
    }

    // Avanza un objetivo (cualquier tipo; normalmente "custom")
    public static void progress(ServerPlayer player, ResourceLocation id, String objective, int amount) {
        QuestManager.addProgress(player, id, objective, amount);
    }

    public static void setProgress(ServerPlayer player, ResourceLocation id, String objective, int value) {
        QuestManager.setProgress(player, id, objective, value);
    }

    // El jugador habló con el NPC "npcId": avanza todos sus objetivos TALK con ese "npc"
    public static void talkedTo(ServerPlayer player, ResourceLocation npcId) {
        QuestManager.talkedTo(player, npcId);
    }

    public static void addListener(QuestListener listener) {
        QuestManager.LISTENERS.add(listener);
    }

    // ---------- constructor de misiones (produce el mismo JSON que los datapacks) ----------
    public static final class Builder {
        private final ResourceLocation id;
        private final JsonObject json = new JsonObject();
        private final JsonArray objectives = new JsonArray();
        private final JsonObject rewards = new JsonObject();
        private final JsonArray items = new JsonArray();

        private Builder(ResourceLocation id) {
            this.id = id;
            json.add("objectives", objectives);
            rewards.add("items", items);
            json.add("rewards", rewards);
        }

        // Los textos son CLAVES de traducción (se ven en el idioma del jugador)
        public Builder category(String translationKey) {
            json.add("category", translatable(translationKey));
            return this;
        }

        public Builder title(String translationKey) {
            json.add("title", translatable(translationKey));
            return this;
        }

        public Builder description(String translationKey) {
            json.add("description", translatable(translationKey));
            return this;
        }

        public Builder icon(String itemId) {
            json.addProperty("icon", itemId);
            return this;
        }

        public Builder autoStart() {
            json.addProperty("auto_start", true);
            return this;
        }

        public Builder next(ResourceLocation nextQuest) {
            json.addProperty("next", nextQuest.toString());
            return this;
        }

        public Builder kill(String objectiveId, String entityOrTag, int count) {
            JsonObject o = objective(objectiveId, "kill");
            o.addProperty("entity", entityOrTag);
            o.addProperty("count", count);
            return this;
        }

        public Builder collect(String objectiveId, String itemOrTag, int count, boolean consume) {
            JsonObject o = objective(objectiveId, "collect");
            o.addProperty("item", itemOrTag);
            o.addProperty("count", count);
            o.addProperty("consume", consume);
            return this;
        }

        public Builder talk(String objectiveId, String npcId) {
            objective(objectiveId, "talk").addProperty("npc", npcId);
            return this;
        }

        public Builder location(String objectiveId, BlockPos pos, int radius, String dimension) {
            JsonObject o = objective(objectiveId, "location");
            o.addProperty("x", pos.getX());
            o.addProperty("y", pos.getY());
            o.addProperty("z", pos.getZ());
            o.addProperty("radius", radius);
            o.addProperty("dimension", dimension);
            return this;
        }

        public Builder custom(String objectiveId, String textTranslationKey, int count) {
            JsonObject o = objective(objectiveId, "custom");
            o.add("text", translatable(textTranslationKey));
            o.addProperty("count", count);
            return this;
        }

        // Cambia el texto del último objetivo añadido
        public Builder text(String translationKey) {
            if (!objectives.isEmpty()) {
                objectives.get(objectives.size() - 1).getAsJsonObject().add("text", translatable(translationKey));
            }
            return this;
        }

        public Builder rewardItem(String itemId, int count) {
            JsonObject item = new JsonObject();
            item.addProperty("item", itemId);
            item.addProperty("count", count);
            items.add(item);
            return this;
        }

        public Builder rewardXp(int xp) {
            rewards.addProperty("xp", xp);
            return this;
        }

        public JsonObject json() {
            return json;
        }

        private JsonObject objective(String objectiveId, String type) {
            JsonObject o = new JsonObject();
            o.addProperty("id", objectiveId);
            o.addProperty("type", type);
            objectives.add(o);
            return o;
        }

        private static JsonObject translatable(String key) {
            JsonObject text = new JsonObject();
            text.addProperty("translate", key);
            return text;
        }
    }
}
