package com.comfyghoster.comfysmovements;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> clientes: "el jugador con este id ha hecho este movimiento", para que los demás vean su animación
public record MoveAnimPayload(int entityId, int move) implements CustomPacketPayload {
    public static final Type<MoveAnimPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "move_anim"));
    public static final StreamCodec<ByteBuf, MoveAnimPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, MoveAnimPayload::entityId,
            ByteBufCodecs.VAR_INT, MoveAnimPayload::move,
            MoveAnimPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
