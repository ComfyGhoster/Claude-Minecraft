package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> clientes: cómo está un jugador derribado. Le llega a él y a quienes le ven, al caer, mientras está en
// el suelo (cada pocos ticks) y al levantarse o morir.
// - downed: si sigue derribado (false = ya se levantó o murió)
// - bleed: lo que le queda antes de desangrarse (1 = recién caído, 0 = muerto)
// - reviverId: quién le está reanimando (número de entidad), o -1
// - progress: cuánto lleva la reanimación (0 a 1)
public record DownedPayload(int entityId, boolean downed, float bleed, int reviverId, float progress) implements CustomPacketPayload {
    public static final Type<DownedPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "downed"));
    public static final StreamCodec<ByteBuf, DownedPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, DownedPayload::entityId,
            ByteBufCodecs.BOOL, DownedPayload::downed,
            ByteBufCodecs.FLOAT, DownedPayload::bleed,
            ByteBufCodecs.VAR_INT, DownedPayload::reviverId,
            ByteBufCodecs.FLOAT, DownedPayload::progress,
            DownedPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
