package com.comfyghoster.comfyscompanions;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> clientes cercanos: "este jugador ha hecho este gesto" (ven el gesto en su personaje). gesture: el número del gesto
// (Gesture.ordinal())
public record GesturePayload(int entityId, int gesture) implements CustomPacketPayload {
    public static final Type<GesturePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCompanions.MODID, "gesture"));
    public static final StreamCodec<ByteBuf, GesturePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, GesturePayload::entityId,
            ByteBufCodecs.VAR_INT, GesturePayload::gesture,
            GesturePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
