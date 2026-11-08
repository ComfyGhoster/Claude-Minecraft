package com.comfyghoster.comfysthoughts;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje del servidor al cliente: "se te acaba de romper algo". Solo el servidor se entera de verdad de que un
// objeto se ha roto, por eso hace falta avisar al cliente, que es quien reproduce el pensamiento.
// "armor" indica si era una pieza de armadura (el jugador puede decidir en el config si también cuenta)
public record ToolBrokenPayload(boolean armor) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<ToolBrokenPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ComfysThoughts.MODID, "tool_broken"));

    public static final StreamCodec<ByteBuf, ToolBrokenPayload> STREAM_CODEC =
            StreamCodec.composite(ByteBufCodecs.BOOL, ToolBrokenPayload::armor, ToolBrokenPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
