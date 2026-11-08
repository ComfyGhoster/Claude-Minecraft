package com.comfyghoster.comfyscompanions;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> cliente: "has dicho esta frase, muestra su subtítulo". El audio lo reproduce el servidor
// (así los demás jugadores cercanos también te oyen); el subtítulo es solo para ti
public record VoicePayload(int voice, int variant) implements CustomPacketPayload {
    public static final Type<VoicePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCompanions.MODID, "voice"));
    public static final StreamCodec<ByteBuf, VoicePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, VoicePayload::voice,
            ByteBufCodecs.VAR_INT, VoicePayload::variant,
            VoicePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
