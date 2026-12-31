package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje cliente -> servidor: el derribado pulsó Espacio estando tirado (quiere levantarse de un salto)
public record TumbleRisePayload() implements CustomPacketPayload {
    public static final Type<TumbleRisePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "tumble_rise"));
    public static final StreamCodec<ByteBuf, TumbleRisePayload> CODEC = StreamCodec.unit(new TumbleRisePayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
