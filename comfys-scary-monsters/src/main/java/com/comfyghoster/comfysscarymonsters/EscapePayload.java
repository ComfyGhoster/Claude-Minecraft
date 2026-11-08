package com.comfyghoster.comfysscarymonsters;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje cliente -> servidor: "he pulsado la tecla de saltar N veces para soltarme". El servidor decide si te sueltas
// (así no se puede hacer trampa desde el cliente)
public record EscapePayload(int presses) implements CustomPacketPayload {
    public static final Type<EscapePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysScaryMonsters.MODID, "escape"));
    public static final StreamCodec<ByteBuf, EscapePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, EscapePayload::presses,
            EscapePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
