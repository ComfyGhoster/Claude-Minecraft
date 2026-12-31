package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje cliente -> servidor: "estando derribado, me he dado un empujón (Espacio)". El empujón en sí lo mueve el cliente
// (como el dash de Comfy's Movements); el servidor comprueba que de verdad está derribado y pone el sonido y el polvo
public record ShovePayload() implements CustomPacketPayload {
    public static final ShovePayload INSTANCE = new ShovePayload();
    public static final Type<ShovePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "shove"));
    public static final StreamCodec<ByteBuf, ShovePayload> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
