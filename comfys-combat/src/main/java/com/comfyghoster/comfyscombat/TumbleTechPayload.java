package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje cliente -> servidor: el derribado pulsó ESQUIVAR (quiere recuperarse al tocar el suelo, como en Smash Bros). "dir" = hacia dónde
// quiere rodar (Tumble.TECH_IN_PLACE, TECH_FORWARD, TECH_BACK, según las teclas de andar) y "yaw" = hacia dónde mira
public record TumbleTechPayload(int dir, float yaw) implements CustomPacketPayload {
    public static final Type<TumbleTechPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "tumble_tech"));
    public static final StreamCodec<ByteBuf, TumbleTechPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TumbleTechPayload::dir,
            ByteBufCodecs.FLOAT, TumbleTechPayload::yaw,
            TumbleTechPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
