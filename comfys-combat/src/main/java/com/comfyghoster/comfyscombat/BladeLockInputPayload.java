package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje jugador -> servidor: una pulsación en las hojas trabadas (key: 0 = clic de ataque, 1 = izquierda (A), 2 = derecha (D)).
// El servidor las cuenta con límites (BladeLock.onPress): solo vale alternar y no más de unas pocas por segundo
public record BladeLockInputPayload(int key) implements CustomPacketPayload {
    public static final Type<BladeLockInputPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "blade_lock_input"));
    public static final StreamCodec<ByteBuf, BladeLockInputPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BladeLockInputPayload::key,
            BladeLockInputPayload::new);

    public static final int ATTACK = 0;
    public static final int LEFT = 1;
    public static final int RIGHT = 2;

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
