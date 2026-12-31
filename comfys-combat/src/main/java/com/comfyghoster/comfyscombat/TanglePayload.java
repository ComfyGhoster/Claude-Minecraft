package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> jugador: la secuencia de golpes seguidos (estilo Dragon Ball) con un enemigo (ver duel.Tangle).
// state: 1 = empieza o sigue (con la barra: 0 = el enemigo gana, 1 = ganas tú), 0 = acaba (bar = 1 ganaste, 0 perdiste, 0,5 empate)
public record TanglePayload(int state, int mobId, float bar) implements CustomPacketPayload {
    public static final Type<TanglePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "tangle"));
    public static final StreamCodec<ByteBuf, TanglePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TanglePayload::state,
            ByteBufCodecs.VAR_INT, TanglePayload::mobId,
            ByteBufCodecs.FLOAT, TanglePayload::bar,
            TanglePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
