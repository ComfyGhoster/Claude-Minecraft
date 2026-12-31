package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> los que ven a un derribado: se ha dado un empujón; en sus pantallas hace la voltereta (DownedRoll).
// Él ya la ve en la suya al pulsar Espacio
public record ShoveAnimPayload(int entityId) implements CustomPacketPayload {
    public static final Type<ShoveAnimPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "shove_anim"));
    public static final StreamCodec<ByteBuf, ShoveAnimPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ShoveAnimPayload::entityId,
            ShoveAnimPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
