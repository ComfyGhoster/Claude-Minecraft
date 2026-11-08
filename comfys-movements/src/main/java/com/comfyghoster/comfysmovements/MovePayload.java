package com.comfyghoster.comfysmovements;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje cliente -> servidor: "acabo de hacer este movimiento". El impulso ya lo ha aplicado el cliente (en Minecraft
// el movimiento del jugador lo calcula su propio ordenador); el servidor solo pone sonido y partículas, quita el daño de
// caída del doble salto y avisa a los demás jugadores para que vean la animación
public record MovePayload(int move) implements CustomPacketPayload {
    public static final Type<MovePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "move"));
    public static final StreamCodec<ByteBuf, MovePayload> CODEC = ByteBufCodecs.VAR_INT.map(MovePayload::new, MovePayload::move);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
