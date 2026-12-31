package com.comfyghoster.comfystimber;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

// Servidor -> clientes: cómo va el corte de un tronco. stage 1-4 = la muesca; 0 = sin muesca (talado o se curó);
// -1 = "este tronco NO se tala" (colocado por un jugador, no es un árbol...): el cliente lo minará normal
public record ChopStatePayload(BlockPos pos, int stage, Direction face) implements CustomPacketPayload {
    public static final Type<ChopStatePayload> TYPE = new Type<>(ComfysTimber.id("chop_state"));
    public static final StreamCodec<FriendlyByteBuf, ChopStatePayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeBlockPos(p.pos);
                buf.writeVarInt(p.stage + 1);
                buf.writeEnum(p.face);
            },
            buf -> new ChopStatePayload(buf.readBlockPos(), buf.readVarInt() - 1, buf.readEnum(Direction.class)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
