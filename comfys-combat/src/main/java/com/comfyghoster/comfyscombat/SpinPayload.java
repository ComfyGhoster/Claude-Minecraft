package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje cliente -> servidor: "empiezo a cargar / cancelo / giro"
public record SpinPayload(int action) implements CustomPacketPayload {
    public static final Type<SpinPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "spin"));
    public static final StreamCodec<ByteBuf, SpinPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SpinPayload::action,
            SpinPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
