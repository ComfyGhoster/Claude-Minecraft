package com.comfyghoster.comfysthoughts;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje del servidor al cliente: "acabas de matar a un enemigo". Solo el servidor sabe quién mató a quién.
// No lleva datos: basta con saber que ocurrió
public record KillPayload() implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<KillPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ComfysThoughts.MODID, "kill"));

    public static final StreamCodec<ByteBuf, KillPayload> STREAM_CODEC = StreamCodec.unit(new KillPayload());

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
