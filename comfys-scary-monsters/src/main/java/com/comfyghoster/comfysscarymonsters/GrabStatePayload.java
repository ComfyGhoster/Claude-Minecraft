package com.comfyghoster.comfysscarymonsters;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> el jugador agarrado: "te tiene agarrado el zombi con este id (-1 = ya no) y llevas este progreso
// para soltarte (0 a 1)". Con esto su cliente bloquea el movimiento y dibuja la barra de "pulsa espacio"
public record GrabStatePayload(int zombieId, float progress) implements CustomPacketPayload {
    public static final Type<GrabStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysScaryMonsters.MODID, "grab_state"));
    public static final StreamCodec<ByteBuf, GrabStatePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, GrabStatePayload::zombieId,
            ByteBufCodecs.FLOAT, GrabStatePayload::progress,
            GrabStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
