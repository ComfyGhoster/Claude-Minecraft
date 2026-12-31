package com.comfyghoster.comfysfauna;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

// Cliente -> servidor: "he caído encima de este animal" (con qué velocidad). El movimiento del jugador lo decide su propio cliente, así
// que es él quien nota el aterrizaje; el servidor lo comprueba, hace sonar al animal y avisa a todos para que vean el bote
public record LandPayload(int animalId, float speed) implements CustomPacketPayload {
    public static final Type<LandPayload> TYPE = new Type<>(ComfysFauna.id("land"));
    public static final StreamCodec<FriendlyByteBuf, LandPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.animalId);
                buf.writeFloat(p.speed);
            },
            buf -> new LandPayload(buf.readVarInt(), buf.readFloat()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
