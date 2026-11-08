package com.comfyghoster.comfyscompanions;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> cliente: "Asha acaba de decir esta frase", para mostrar su subtítulo (y, más adelante, reproducir su voz)
public record AshaLinePayload(int line, int variant) implements CustomPacketPayload {
    public static final Type<AshaLinePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCompanions.MODID, "asha_line"));
    public static final StreamCodec<ByteBuf, AshaLinePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, AshaLinePayload::line,
            ByteBufCodecs.VAR_INT, AshaLinePayload::variant,
            AshaLinePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
