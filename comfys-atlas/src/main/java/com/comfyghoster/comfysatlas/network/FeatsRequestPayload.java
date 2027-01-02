package com.comfyghoster.comfysatlas.network;

import com.comfyghoster.comfysatlas.ComfysAtlas;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Jugador → servidor: "mándame la lista de todos los logros" (al abrir esa sección del libro). Minecraft solo le cuenta al cliente los que ya están a la vista
public record FeatsRequestPayload() implements CustomPacketPayload {
    public static final Type<FeatsRequestPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "feats_request"));
    public static final StreamCodec<ByteBuf, FeatsRequestPayload> CODEC = StreamCodec.unit(new FeatsRequestPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
