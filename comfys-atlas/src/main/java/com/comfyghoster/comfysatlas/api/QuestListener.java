package com.comfyghoster.comfysatlas.api;

import com.comfyghoster.comfysatlas.quest.QuestDefinition;
import com.comfyghoster.comfysatlas.quest.QuestObjective;

import net.minecraft.server.level.ServerPlayer;

// Para que otros mods se enteren de lo que pasa con las misiones (en el servidor). Se apunta con AtlasQuests.addListener
public interface QuestListener {
    default void onQuestStarted(ServerPlayer player, QuestDefinition quest) {
    }

    default void onObjectiveCompleted(ServerPlayer player, QuestDefinition quest, QuestObjective objective) {
    }

    default void onQuestCompleted(ServerPlayer player, QuestDefinition quest) {
    }
}
