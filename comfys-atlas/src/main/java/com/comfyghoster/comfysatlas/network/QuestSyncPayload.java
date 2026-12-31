package com.comfyghoster.comfysatlas.network;

import com.comfyghoster.comfysatlas.ComfysAtlas;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Servidor → jugador: TODAS sus misiones (el JSON de cada una + su progreso). Se manda al entrar, tras /reload y cada vez que cambia algo
public record QuestSyncPayload(CompoundTag data) implements CustomPacketPayload {
    public static final Type<QuestSyncPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "quest_sync"));
    public static final StreamCodec<FriendlyByteBuf, QuestSyncPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.TRUSTED_COMPOUND_TAG, QuestSyncPayload::data, QuestSyncPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
