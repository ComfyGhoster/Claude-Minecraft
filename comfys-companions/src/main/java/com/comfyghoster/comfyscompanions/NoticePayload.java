package com.comfyghoster.comfyscompanions;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> cliente: un aviso corto en pantalla (solo subtítulo, sin voz).
// - NOT_NEARBY: "Parece que Asha no está cerca" (das una orden y ella no puede obedecerla)
// - FEEL_NEAR: te acercas a Asha perdida: "Sientes que Asha está cerca" (sale como pensamiento de Comfy's Thoughts si está
//   instalado). A partir de ahí la G ya le llega
public record NoticePayload(int notice) implements CustomPacketPayload {
    public static final int NOT_NEARBY = 0;
    public static final int FEEL_NEAR = 1;

    public static final Type<NoticePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCompanions.MODID, "notice"));
    public static final StreamCodec<ByteBuf, NoticePayload> CODEC = ByteBufCodecs.VAR_INT.map(NoticePayload::new, NoticePayload::notice);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
