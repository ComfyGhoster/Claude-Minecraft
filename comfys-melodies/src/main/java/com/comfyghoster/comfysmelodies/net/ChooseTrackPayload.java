package com.comfyghoster.comfysmelodies.net;

import com.comfyghoster.comfysmelodies.ComfysMelodies;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Cliente -> servidor: "quiero que suene esta canción" (el id de tracks.json). El servidor comprueba que quien lo pide puede
public record ChooseTrackPayload(String trackId) implements CustomPacketPayload {
    // Lo más largo que puede ser el id de una canción en los mensajes de red (también en PlayTrackPayload)
    public static final int MAX_ID = 128;
    public static final Type<ChooseTrackPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysMelodies.MODID, "choose_track"));
    public static final StreamCodec<ByteBuf, ChooseTrackPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(MAX_ID), ChooseTrackPayload::trackId, ChooseTrackPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
