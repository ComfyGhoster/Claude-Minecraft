package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> el jugador que golpeó: "tu martillazo o tu patada voladora acertó: rebota con esta velocidad". El
// movimiento del propio jugador lo lleva su ordenador, así que el rebote se aplica allí (y le devuelve el martillazo)
public record FistBouncePayload(float x, float y, float z) implements CustomPacketPayload {
    public static final Type<FistBouncePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "fist_bounce"));
    public static final StreamCodec<ByteBuf, FistBouncePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT, FistBouncePayload::x,
            ByteBufCodecs.FLOAT, FistBouncePayload::y,
            ByteBufCodecs.FLOAT, FistBouncePayload::z,
            FistBouncePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
