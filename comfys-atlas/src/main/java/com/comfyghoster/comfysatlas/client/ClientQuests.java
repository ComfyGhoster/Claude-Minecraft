package com.comfyghoster.comfysatlas.client;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.comfyghoster.comfysatlas.network.QuestNotifyPayload;
import com.comfyghoster.comfysatlas.network.QuestSyncPayload;
import com.comfyghoster.comfysatlas.quest.QuestDefinition;
import com.comfyghoster.comfysatlas.quest.QuestObjective;
import com.comfyghoster.comfysatlas.quest.QuestProgress;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.Level;

// LAS MISIONES EN EL CLIENTE: la copia que manda el servidor (QuestSyncPayload) para dibujar el diario, y los avisos (toasts)
public final class ClientQuests {
    public record Quest(QuestDefinition def, QuestProgress.Entry state) {
        public int progress(QuestObjective objective) {
            return Math.min(objective.count(), state.get(objective.id()));
        }

        public boolean done(QuestObjective objective) {
            return progress(objective) >= objective.count();
        }
    }

    public record MapTarget(BlockPos pos, ResourceLocation quest, Component title) {
    }

    private static List<Quest> quests = List.of();
    // Avisos de misiones que aún no han llegado: el servidor avisa de "misión nueva" ANTES de mandar sus datos, y sin ellos no se sabe el título
    // (antes se escribía el id, "comfysatlas:ejemplos/..."). Esperan aquí hasta la siguiente copia (onSync)
    private static final List<QuestNotifyPayload> waiting = new ArrayList<>();
    // Sube cada vez que llega algo nuevo (la pantalla lo mira para rehacer su lista)
    public static int version;

    private ClientQuests() {
    }

    public static List<Quest> all() {
        return quests;
    }

    @Nullable
    public static Quest get(ResourceLocation id) {
        for (Quest quest : quests) {
            if (quest.def().id().equals(id)) {
                return quest;
            }
        }
        return null;
    }

    public static void clear() {
        quests = List.of();
        waiting.clear();
        QuestHud.clear();
        version++;
    }

    public static void onSync(QuestSyncPayload payload) {
        List<Quest> list = new ArrayList<>();
        for (Tag element : payload.data().getList("quests", Tag.TAG_COMPOUND)) {
            CompoundTag tag = (CompoundTag) element;
            try {
                ResourceLocation id = ResourceLocation.parse(tag.getString("id"));
                QuestDefinition def = QuestDefinition.parse(id, JsonParser.parseString(tag.getString("json")).getAsJsonObject());
                list.add(new Quest(def, QuestProgress.readEntry(tag)));
            } catch (RuntimeException e) {
                ComfysAtlas.LOGGER.warn("[Comfy's Atlas] Bad quest from the server: {}", e.getMessage());
            }
        }
        List<Quest> before = quests;
        quests = List.copyOf(list);
        QuestHud.onSync(before, quests);
        version++;
        List<QuestNotifyPayload> pending = List.copyOf(waiting);
        waiting.clear();
        for (QuestNotifyPayload notice : pending) {
            Quest quest = get(notice.quest());
            if (quest != null) {
                show(notice, quest);
            }
        }
    }

    // Aviso con estilo de libro y un sonido discreto
    public static void onNotify(QuestNotifyPayload payload) {
        Quest quest = get(payload.quest());
        if (quest == null) {
            waiting.add(payload);
        } else {
            show(payload, quest);
        }
    }

    private static void show(QuestNotifyPayload payload, Quest quest) {
        Minecraft mc = Minecraft.getInstance();
        Component title = quest.def().title();
        Component line;
        switch (payload.kind()) {
            case QuestNotifyPayload.STARTED -> {
                line = Component.translatable("comfysatlas.toast.started");
                play(mc, SoundEvents.BOOK_PAGE_TURN, 1.0f);
            }
            case QuestNotifyPayload.OBJECTIVE -> {
                QuestObjective objective = quest.def().objective(payload.objective());
                line = Component.translatable("comfysatlas.toast.objective");
                if (objective != null) {
                    title = objective.text();
                }
                play(mc, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.7f);
            }
            default -> {
                line = Component.translatable("comfysatlas.toast.completed");
                play(mc, SoundEvents.PLAYER_LEVELUP, 0.55f);
            }
        }
        mc.getToasts().addToast(new QuestToast(payload.kind(), line, title));
    }

    private static void play(Minecraft mc, net.minecraft.sounds.SoundEvent sound, float volume) {
        if (mc.player != null) {
            mc.player.playSound(sound, volume * 0.6f, 1.0f);
        }
    }

    // Los lugares de las misiones activas (objetivos LOCATION aún sin cumplir) en la dimensión actual
    public static List<MapTarget> mapTargets(@Nullable Level level) {
        List<MapTarget> targets = new ArrayList<>();
        if (level == null) {
            return targets;
        }
        for (Quest quest : quests) {
            if (quest.state().completed) {
                continue;
            }
            for (QuestObjective objective : quest.def().objectives()) {
                if (objective.type() == QuestObjective.Type.LOCATION && !quest.done(objective)
                        && objective.dimension().equals(level.dimension())) {
                    BlockPos pos = objective.resolvedPos(level);
                    if (pos != null) {
                        targets.add(new MapTarget(pos, quest.def().id(), quest.def().title()));
                    }
                }
            }
        }
        return targets;
    }
}
