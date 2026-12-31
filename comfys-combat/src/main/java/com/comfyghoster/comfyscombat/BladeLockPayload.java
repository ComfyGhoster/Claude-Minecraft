package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> clientes cercanos: dos combatientes con las hojas TRABADAS (ver BladeLock). state: LOCK = trabadas haciendo fuerza,
// EVENT = el forcejeo 1 contra 1 (cámara de perfil y barra), END = se acabó (winner = la id del ganador, -1 si se separan).
// bar: 0..1, por encima de 0,5 va ganando "a". ticks: los que quedan (para la barra del evento)
public record BladeLockPayload(int state, int a, int b, int winner, int ticks, float bar) implements CustomPacketPayload {
    public static final Type<BladeLockPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "blade_lock"));
    public static final StreamCodec<ByteBuf, BladeLockPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BladeLockPayload::state,
            ByteBufCodecs.VAR_INT, BladeLockPayload::a,
            ByteBufCodecs.VAR_INT, BladeLockPayload::b,
            ByteBufCodecs.VAR_INT, BladeLockPayload::winner,
            ByteBufCodecs.VAR_INT, BladeLockPayload::ticks,
            ByteBufCodecs.FLOAT, BladeLockPayload::bar,
            BladeLockPayload::new);

    public static final int END = 0;
    public static final int LOCK = 1;
    public static final int EVENT = 2;

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
