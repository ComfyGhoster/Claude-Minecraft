package com.comfyghoster.comfystimber;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

// Cliente -> servidor: "le he dado un hachazo a este tronco, por esta cara"
public record ChopHitPayload(BlockPos pos, Direction face) implements CustomPacketPayload {
    public static final Type<ChopHitPayload> TYPE = new Type<>(ComfysTimber.id("chop_hit"));
    public static final StreamCodec<FriendlyByteBuf, ChopHitPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeBlockPos(p.pos);
                buf.writeEnum(p.face);
            },
            buf -> new ChopHitPayload(buf.readBlockPos(), buf.readEnum(Direction.class)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
