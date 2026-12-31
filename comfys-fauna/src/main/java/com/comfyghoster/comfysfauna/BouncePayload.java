package com.comfyghoster.comfysfauna;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

// Servidor -> quien ve al animal: "este animal ha recibido un pisotón de esta fuerza" (se aplasta y rebota, y saltan partículas)
public record BouncePayload(int animalId, float strength) implements CustomPacketPayload {
    public static final Type<BouncePayload> TYPE = new Type<>(ComfysFauna.id("bounce"));
    public static final StreamCodec<FriendlyByteBuf, BouncePayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.animalId);
                buf.writeFloat(p.strength);
            },
            buf -> new BouncePayload(buf.readVarInt(), buf.readFloat()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
