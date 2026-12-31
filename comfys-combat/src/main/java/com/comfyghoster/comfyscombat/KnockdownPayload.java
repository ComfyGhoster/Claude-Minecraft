package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> quienes lo ven: un MOB cae tirado por una barrida (Knockdown) durante "ticks" ticks (0 = se acabó: se levanta ya),
// cayendo de espaldas hacia "yaw" (grados de Minecraft: hacia donde salió empujado)
public record KnockdownPayload(int entityId, int ticks, float yaw, int style) implements CustomPacketPayload {
    public static final Type<KnockdownPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "knockdown"));
    public static final StreamCodec<ByteBuf, KnockdownPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, KnockdownPayload::entityId,
            ByteBufCodecs.VAR_INT, KnockdownPayload::ticks,
            ByteBufCodecs.FLOAT, KnockdownPayload::yaw,
            ByteBufCodecs.VAR_INT, KnockdownPayload::style,
            KnockdownPayload::new);
    // Cómo cae: de espaldas (la barrida); en estrella, cayendo por el aire; en estrella, ya estrellado (rebota)
    public static final int BACK = 0;
    public static final int STAR_FALL = 1;
    public static final int STAR = 2;

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
