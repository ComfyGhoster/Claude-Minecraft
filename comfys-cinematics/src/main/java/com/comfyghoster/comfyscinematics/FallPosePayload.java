package com.comfyghoster.comfyscinematics;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Servidor -> quienes ven a un jugador que cae del cielo por primera vez: qué pose lleva (0 = ninguna, 1 = cayendo en estrella,
// 2 = tumbado en el suelo, 3 = levantándose). Así los demás jugadores lo ven caer en tiempo real
public record FallPosePayload(int entityId, int mode) implements CustomPacketPayload {
    public static final Type<FallPosePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCinematics.MODID, "fall_pose"));
    public static final StreamCodec<ByteBuf, FallPosePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FallPosePayload::entityId,
            ByteBufCodecs.VAR_INT, FallPosePayload::mode,
            FallPosePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}