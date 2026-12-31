package com.comfyghoster.comfysmelodies.net;

import com.comfyghoster.comfysmelodies.ComfysMelodies;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Servidor -> clientes: "que suene ya esta canción" (la eligió el trovador del cuento: el administrador)
public record PlayTrackPayload(String trackId) implements CustomPacketPayload {
    public static final Type<PlayTrackPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysMelodies.MODID, "play_track"));
    public static final StreamCodec<ByteBuf, PlayTrackPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(ChooseTrackPayload.MAX_ID), PlayTrackPayload::trackId, PlayTrackPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
