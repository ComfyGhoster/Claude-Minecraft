package com.comfyghoster.comfyscinematics;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Servidor -> jugador nuevo: "te acabo de subir al cielo; aterrizarás en este sitio y mirando hacia aquí". Su cliente, cuando tenga el
// terreno cargado, empieza la cinemática de la caída
public record StartFallPayload(double x, double y, double z, float yaw, float pitch) implements CustomPacketPayload {
    public static final Type<StartFallPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCinematics.MODID, "start_fall"));
    public static final StreamCodec<ByteBuf, StartFallPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, StartFallPayload::x,
            ByteBufCodecs.DOUBLE, StartFallPayload::y,
            ByteBufCodecs.DOUBLE, StartFallPayload::z,
            ByteBufCodecs.FLOAT, StartFallPayload::yaw,
            ByteBufCodecs.FLOAT, StartFallPayload::pitch,
            StartFallPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}