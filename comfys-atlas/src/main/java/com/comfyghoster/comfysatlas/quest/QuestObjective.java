package com.comfyghoster.comfysatlas.quest;

import java.util.Locale;

import org.jetbrains.annotations.Nullable;

import com.google.gson.JsonObject;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

// UN OBJETIVO de una misión. Tipos:
//  - KILL ("kill"): matar "count" criaturas de "entity" (un id como minecraft:zombie o una etiqueta como #minecraft:skeletons)
//  - COLLECT ("collect"): tener "count" objetos de "item" (id o #etiqueta) en el inventario. Con "consume": true se quitan al completar
//  - TALK ("talk"): hablar (clic derecho) con una criatura de tipo "npc", o que otro mod llame a AtlasQuests.talkedTo(jugador, id)
//  - LOCATION ("location"): llegar a x/z (y opcional) dentro de "radius" bloques, en "dimension" (por defecto la superficie).
//    Con "relative_to_spawn": true, x/z se cuentan desde el punto de aparición del mundo
//  - CUSTOM ("custom"): lo avanza otro mod con AtlasQuests.progress(...)
// "text" es el texto que se ve en el diario; si no se pone, se escribe solo ("Mata 3 Zombis")
public record QuestObjective(String id, Type type, @Nullable String target, int count, @Nullable BlockPos pos, boolean hasY,
        ResourceKey<Level> dimension, int radius, boolean relativeToSpawn, boolean consume, @Nullable Component customText) {

    public enum Type {
        KILL, COLLECT, TALK, LOCATION, CUSTOM;

        static Type parse(String name) {
            return switch (name.toLowerCase(Locale.ROOT)) {
                case "kill" -> KILL;
                case "collect", "item", "obtain" -> COLLECT;
                case "talk", "npc" -> TALK;
                case "location", "go", "reach" -> LOCATION;
                default -> CUSTOM;
            };
        }
    }

    static QuestObjective parse(JsonObject json, int index) {
        Type type = Type.parse(QuestDefinition.str(json, "type", "custom"));
        String id = QuestDefinition.str(json, "id", "objective_" + index);
        String target = switch (type) {
            case KILL -> QuestDefinition.str(json, "entity", null);
            case COLLECT -> QuestDefinition.str(json, "item", null);
            case TALK -> QuestDefinition.str(json, "npc", QuestDefinition.str(json, "entity", null));
            default -> QuestDefinition.str(json, "target", null);
        };
        int count = Math.max(1, json.has("count") ? json.get("count").getAsInt() : 1);
        BlockPos pos = null;
        boolean hasY = json.has("y");
        if (json.has("x") && json.has("z")) {
            pos = new BlockPos(json.get("x").getAsInt(), hasY ? json.get("y").getAsInt() : 64, json.get("z").getAsInt());
        }
        ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION,
                ResourceLocation.parse(QuestDefinition.str(json, "dimension", "minecraft:overworld")));
        int radius = json.has("radius") ? json.get("radius").getAsInt() : 8;
        boolean relative = json.has("relative_to_spawn") && json.get("relative_to_spawn").getAsBoolean();
        boolean consume = json.has("consume") && json.get("consume").getAsBoolean();
        Component text = json.has("text") ? QuestDefinition.text(json.get("text")) : null;
        if (type == Type.LOCATION) {
            count = 1;
        }
        return new QuestObjective(id, type, target, count, pos, hasY, dimension, radius, relative, consume, text);
    }

    // ¿Esta criatura cuenta para el objetivo?
    public boolean matchesEntity(EntityType<?> entityType) {
        if (target == null) {
            return true;
        }
        if (target.startsWith("#")) {
            return entityType.is(TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.parse(target.substring(1))));
        }
        return BuiltInRegistries.ENTITY_TYPE.getKey(entityType).equals(ResourceLocation.parse(target));
    }

    public boolean matchesItem(ItemStack stack) {
        if (target == null || stack.isEmpty()) {
            return false;
        }
        if (target.startsWith("#")) {
            return stack.is(TagKey.create(Registries.ITEM, ResourceLocation.parse(target.substring(1))));
        }
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(ResourceLocation.parse(target));
    }

    // El lugar de verdad (con relative_to_spawn, contado desde el punto de aparición del mundo); null si no tiene lugar
    @Nullable
    public BlockPos resolvedPos(Level level) {
        if (pos == null) {
            return null;
        }
        if (!relativeToSpawn) {
            return pos;
        }
        BlockPos spawn = level.getSharedSpawnPos();
        return new BlockPos(spawn.getX() + pos.getX(), hasY ? spawn.getY() + pos.getY() : spawn.getY(), spawn.getZ() + pos.getZ());
    }

    // El objeto que se muestra como icono (para COLLECT); null si es una etiqueta
    @Nullable
    public Item displayItem() {
        if (type != Type.COLLECT || target == null || target.startsWith("#")) {
            return null;
        }
        return BuiltInRegistries.ITEM.get(ResourceLocation.parse(target));
    }

    // El texto que se ve en el diario
    public Component text() {
        if (customText != null) {
            return customText;
        }
        return switch (type) {
            case KILL -> Component.translatable("comfysatlas.objective.kill", count, targetName(true));
            case COLLECT -> Component.translatable("comfysatlas.objective.collect", count, targetName(false));
            case TALK -> Component.translatable("comfysatlas.objective.talk", targetName(true));
            case LOCATION -> pos == null || relativeToSpawn ? Component.translatable("comfysatlas.objective.location_marked")
                    : Component.translatable("comfysatlas.objective.location", pos.getX(), pos.getZ());
            case CUSTOM -> Component.literal(id);
        };
    }

    private Component targetName(boolean entity) {
        if (target == null) {
            return Component.literal("?");
        }
        if (target.startsWith("#")) {
            ResourceLocation tag = ResourceLocation.parse(target.substring(1));
            // (las etiquetas no tienen nombre traducido de serie: se busca uno en nuestros idiomas y si no, la ruta)
            return Component.translatableWithFallback("comfysatlas.tag." + tag.getNamespace() + "." + tag.getPath().replace('/', '.'),
                    tag.getPath());
        }
        ResourceLocation id = ResourceLocation.parse(target);
        if (entity) {
            return BuiltInRegistries.ENTITY_TYPE.getOptional(id).map(EntityType::getDescription).orElse(Component.literal(id.getPath()));
        }
        return BuiltInRegistries.ITEM.getOptional(id).map(item -> item.getDescription()).orElse(Component.literal(id.getPath()));
    }
}
