package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje cliente -> servidor: "este es el estilo de combate a mano que elegí en mi config" (Strike.Style, por su número)
public record StylePreferencePayload(int style) implements CustomPacketPayload {
    public static final Type<StylePreferencePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "style_choice"));
    public static final StreamCodec<ByteBuf, StylePreferencePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, StylePreferencePayload::style,
            StylePreferencePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
