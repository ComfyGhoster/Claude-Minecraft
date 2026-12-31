package com.comfyghoster.comfysvoice;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Paquete del cliente al servidor: acaba de salir un golpe de Comfy's Combat (no un simple clic). Cada uno tiene su gruñido
public record StrikePayload() implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<StrikePayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ComfysVoice.MODID, "strike"));

    public static final StreamCodec<ByteBuf, StrikePayload> STREAM_CODEC = StreamCodec.unit(new StrikePayload());

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
