package com.comfyghoster.comfysvoice;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Paquete (mensaje) que el cliente envía al servidor cada vez que el jugador hace clic izquierdo.
// No lleva datos: basta con saber que ocurrió; el servidor mira qué lleva el jugador en la mano.
public record AttackPayload() implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<AttackPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ComfysVoice.MODID, "attack"));

    public static final StreamCodec<ByteBuf, AttackPayload> STREAM_CODEC = StreamCodec.unit(new AttackPayload());

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
