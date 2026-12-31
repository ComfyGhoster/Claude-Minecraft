package com.comfyghoster.comfysatlas.network;

import com.comfyghoster.comfysatlas.ComfysAtlas;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Servidor → jugador: un aviso para el toast con estilo de libro. kind: 0 = misión nueva, 1 = objetivo cumplido, 2 = misión completada
public record QuestNotifyPayload(int kind, ResourceLocation quest, String objective) implements CustomPacketPayload {
    public static final int STARTED = 0;
    public static final int OBJECTIVE = 1;
    public static final int COMPLETED = 2;

    public static final Type<QuestNotifyPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "quest_notify"));
    public static final StreamCodec<FriendlyByteBuf, QuestNotifyPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, QuestNotifyPayload::kind,
            ResourceLocation.STREAM_CODEC, QuestNotifyPayload::quest,
            ByteBufCodecs.STRING_UTF8, QuestNotifyPayload::objective,
            QuestNotifyPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
