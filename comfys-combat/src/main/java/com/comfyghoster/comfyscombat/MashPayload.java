package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje jugador -> servidor: "he hecho clic" durante la secuencia de golpes seguidos (cada clic llena un poco la barra)
public record MashPayload() implements CustomPacketPayload {
    public static final Type<MashPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "mash"));
    public static final StreamCodec<ByteBuf, MashPayload> CODEC = StreamCodec.unit(new MashPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
