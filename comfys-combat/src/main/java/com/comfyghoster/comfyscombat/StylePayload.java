package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> cliente: "este es tu estilo de combate a mano" (Strike.Style, por su número)
public record StylePayload(int style) implements CustomPacketPayload {
    public static final Type<StylePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "style"));
    public static final StreamCodec<ByteBuf, StylePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, StylePayload::style,
            StylePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
