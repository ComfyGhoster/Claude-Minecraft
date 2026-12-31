package com.comfyghoster.comfysatlas.quest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.comfyghoster.comfysatlas.api.QuestListener;
import com.comfyghoster.comfysatlas.network.QuestNotifyPayload;
import com.comfyghoster.comfysatlas.network.QuestSyncPayload;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// EL MOTOR DE MISIONES (en el servidor): dar, avanzar, completar y reiniciar misiones, los objetivos que se cumplen solos (matar, tener
// objetos, llegar a un sitio, hablar con alguien), las recompensas, y mandar el estado al cliente. La API pública (AtlasQuests) llama aquí
public final class QuestManager {
    public static final List<QuestListener> LISTENERS = new CopyOnWriteArrayList<>();

    private QuestManager() {
    }

    public static void init() {
        // Al entrar: las misiones automáticas y el estado completo
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                giveAutoQuests(player);
                sync(player);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                sync(player);
            }
        });
        // Tras /reload: las definiciones pueden haber cambiado
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) -> {
            if (event.getPlayer() != null) {
                sync(event.getPlayer());
            } else {
                event.getPlayerList().getPlayers().forEach(player -> {
                    giveAutoQuests(player);
                    sync(player);
                });
            }
        });
        // Matar
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent event) -> {
            if (event.getSource().getEntity() instanceof ServerPlayer player) {
                forEachActive(player, (quest, objective) -> {
                    if (objective.type() == QuestObjective.Type.KILL && objective.matchesEntity(event.getEntity().getType())) {
                        addProgress(player, quest.id(), objective.id(), 1);
                    }
                });
            }
        });
        // Hablar (clic derecho a una criatura del tipo pedido)
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.EntityInteract event) -> {
            if (event.getEntity() instanceof ServerPlayer player && event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND) {
                forEachActive(player, (quest, objective) -> {
                    if (objective.type() == QuestObjective.Type.TALK && objective.target() != null
                            && objective.matchesEntity(event.getTarget().getType())) {
                        addProgress(player, quest.id(), objective.id(), 1);
                    }
                });
            }
        });
        // Una vez por segundo: objetos en el inventario y lugares
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event) -> {
            if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 20 == 7) {
                checkInventoryAndPlaces(player);
            }
        });
    }

    public static QuestProgress data(ServerPlayer player) {
        return player.getData(ComfysAtlas.QUESTS);
    }

    // ---------- acciones ----------

    // Da una misión (si no la tiene ya). Devuelve false si no existe o ya la tenía
    public static boolean give(ServerPlayer player, ResourceLocation id) {
        QuestDefinition quest = QuestRegistry.get(id);
        if (quest == null) {
            return false;
        }
        QuestProgress progress = data(player);
        if (progress.get(id) != null) {
            return false;
        }
        QuestProgress.Entry entry = new QuestProgress.Entry();
        entry.startedAt = player.level().getGameTime();
        progress.entries().put(id, entry);
        notify(player, QuestNotifyPayload.STARTED, id, "");
        LISTENERS.forEach(listener -> listener.onQuestStarted(player, quest));
        // Puede que ya cumpla algo (lleva los objetos, está en el sitio)
        checkInventoryAndPlaces(player);
        sync(player);
        return true;
    }

    // Completa una misión: marca todo, da las recompensas y, si tiene "next", da la siguiente
    public static boolean complete(ServerPlayer player, ResourceLocation id) {
        QuestDefinition quest = QuestRegistry.get(id);
        if (quest == null) {
            return false;
        }
        QuestProgress progress = data(player);
        QuestProgress.Entry entry = progress.get(id);
        if (entry == null) {
            entry = new QuestProgress.Entry();
            entry.startedAt = player.level().getGameTime();
            progress.entries().put(id, entry);
        }
        if (entry.completed) {
            return false;
        }
        for (QuestObjective objective : quest.objectives()) {
            entry.progress.put(objective.id(), objective.count());
            if (objective.type() == QuestObjective.Type.COLLECT && objective.consume()) {
                removeItems(player.getInventory(), objective, objective.count());
            }
        }
        entry.completed = true;
        for (ItemStack reward : quest.rewardItems()) {
            ItemStack copy = reward.copy();
            if (!player.getInventory().add(copy)) {
                player.drop(copy, false);
            }
        }
        if (quest.rewardXp() > 0) {
            player.giveExperiencePoints(quest.rewardXp());
        }
        notify(player, QuestNotifyPayload.COMPLETED, id, "");
        LISTENERS.forEach(listener -> listener.onQuestCompleted(player, quest));
        sync(player);
        if (quest.next() != null) {
            give(player, quest.next());
        }
        return true;
    }

    // Quita la misión (como si nunca la hubiera tenido)
    public static boolean reset(ServerPlayer player, ResourceLocation id) {
        QuestProgress progress = data(player);
        boolean had = progress.entries().remove(id) != null;
        progress.autoGiven().remove(id);
        sync(player);
        return had;
    }

    // Avanza un objetivo (amount puede ser negativo). Si se cumple, aviso; si se cumplen todos, la misión se completa
    public static void addProgress(ServerPlayer player, ResourceLocation questId, String objectiveId, int amount) {
        QuestProgress.Entry entry = data(player).get(questId);
        if (entry == null || entry.completed) {
            return;
        }
        setProgress(player, questId, objectiveId, entry.get(objectiveId) + amount);
    }

    public static void setProgress(ServerPlayer player, ResourceLocation questId, String objectiveId, int value) {
        QuestDefinition quest = QuestRegistry.get(questId);
        QuestProgress.Entry entry = data(player).get(questId);
        if (quest == null || entry == null || entry.completed) {
            return;
        }
        QuestObjective objective = quest.objective(objectiveId);
        if (objective == null) {
            return;
        }
        int before = entry.get(objectiveId);
        int now = Math.max(0, Math.min(objective.count(), value));
        if (now == before) {
            return;
        }
        entry.progress.put(objectiveId, now);
        if (now >= objective.count() && before < objective.count()) {
            LISTENERS.forEach(listener -> listener.onObjectiveCompleted(player, quest, objective));
            if (allDone(quest, entry)) {
                complete(player, questId);
                return;
            }
            notify(player, QuestNotifyPayload.OBJECTIVE, questId, objectiveId);
        }
        sync(player);
    }

    public static boolean allDone(QuestDefinition quest, QuestProgress.Entry entry) {
        for (QuestObjective objective : quest.objectives()) {
            if (entry.get(objective.id()) < objective.count()) {
                return false;
            }
        }
        return true;
    }

    // "Hablaste con este NPC": avanza los objetivos TALK cuyo "npc" sea este id (lo llaman los mods de NPCs)
    public static void talkedTo(ServerPlayer player, ResourceLocation npcId) {
        forEachActive(player, (quest, objective) -> {
            if (objective.type() == QuestObjective.Type.TALK && npcId.toString().equals(objective.target())) {
                addProgress(player, quest.id(), objective.id(), 1);
            }
        });
    }

    // ---------- objetivos automáticos ----------

    private interface ObjectiveVisitor {
        void visit(QuestDefinition quest, QuestObjective objective);
    }

    private static void forEachActive(ServerPlayer player, ObjectiveVisitor visitor) {
        // (copia: avanzar puede completar misiones y dar otras mientras se recorre)
        List<Map.Entry<ResourceLocation, QuestProgress.Entry>> active = new ArrayList<>(data(player).entries().entrySet());
        for (Map.Entry<ResourceLocation, QuestProgress.Entry> e : active) {
            if (e.getValue().completed) {
                continue;
            }
            QuestDefinition quest = QuestRegistry.get(e.getKey());
            if (quest != null) {
                for (QuestObjective objective : quest.objectives()) {
                    visitor.visit(quest, objective);
                }
            }
        }
    }

    private static void checkInventoryAndPlaces(ServerPlayer player) {
        forEachActive(player, (quest, objective) -> {
            if (objective.type() == QuestObjective.Type.COLLECT) {
                setProgress(player, quest.id(), objective.id(), countItems(player.getInventory(), objective));
            } else if (objective.type() == QuestObjective.Type.LOCATION && player.level().dimension().equals(objective.dimension())) {
                BlockPos pos = objective.resolvedPos(player.level());
                if (pos != null) {
                    double dx = player.getX() - (pos.getX() + 0.5), dz = player.getZ() - (pos.getZ() + 0.5);
                    double dy = objective.hasY() ? player.getY() - pos.getY() : 0;
                    if (dx * dx + dy * dy + dz * dz <= (double) objective.radius() * objective.radius()) {
                        setProgress(player, quest.id(), objective.id(), 1);
                    }
                }
            }
        });
    }

    private static int countItems(Inventory inventory, QuestObjective objective) {
        int count = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (objective.matchesItem(stack)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static void removeItems(Inventory inventory, QuestObjective objective, int amount) {
        for (int i = 0; i < inventory.getContainerSize() && amount > 0; i++) {
            ItemStack stack = inventory.getItem(i);
            if (objective.matchesItem(stack)) {
                int take = Math.min(amount, stack.getCount());
                stack.shrink(take);
                amount -= take;
            }
        }
    }

    private static void giveAutoQuests(ServerPlayer player) {
        QuestProgress progress = data(player);
        for (QuestDefinition quest : QuestRegistry.all()) {
            if (quest.autoStart() && !progress.autoGiven().contains(quest.id())) {
                progress.autoGiven().add(quest.id());
                give(player, quest.id());
            }
        }
    }

    // ---------- red ----------

    public static void sync(ServerPlayer player) {
        if (!player.connection.hasChannel(QuestSyncPayload.TYPE)) {
            return;
        }
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        data(player).entries().forEach((id, entry) -> {
            QuestDefinition quest = QuestRegistry.get(id);
            if (quest != null) {
                CompoundTag item = QuestProgress.writeEntry(id, entry);
                item.putString("json", quest.source().toString());
                list.add(item);
            }
        });
        tag.put("quests", list);
        PacketDistributor.sendToPlayer(player, new QuestSyncPayload(tag));
    }

    private static void notify(ServerPlayer player, int kind, ResourceLocation quest, String objective) {
        if (player.connection.hasChannel(QuestNotifyPayload.TYPE)) {
            PacketDistributor.sendToPlayer(player, new QuestNotifyPayload(kind, quest, objective));
        }
    }
}
