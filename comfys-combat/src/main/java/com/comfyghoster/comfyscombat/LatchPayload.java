package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> el jugador que nada: "te has enganchado a este enemigo" (state 1) o "te has soltado" (0). El movimiento del propio
// jugador lo lleva su ordenador, así que es él quien se mantiene pegado al enemigo mientras dura
public record LatchPayload(int target, int state) implements CustomPacketPayload {
    public static final Type<LatchPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "latch"));
    public static final StreamCodec<ByteBuf, LatchPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, LatchPayload::target,
            ByteBufCodecs.VAR_INT, LatchPayload::state,
            LatchPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
