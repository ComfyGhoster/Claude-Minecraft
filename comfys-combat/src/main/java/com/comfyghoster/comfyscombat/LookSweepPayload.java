package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// El jugador empieza o deja de BARRER LA CÁMARA de lado a lado (client.LookSweep). Él se lo dice al servidor, y el servidor a los que lo ven: con varios
// enemigos pegados, es lo que reparte las estocadas entre ellos (StabAim)
public record LookSweepPayload(int playerId, boolean on) implements CustomPacketPayload {
    public static final Type<LookSweepPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "look_sweep"));
    public static final StreamCodec<ByteBuf, LookSweepPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, LookSweepPayload::playerId, ByteBufCodecs.BOOL,
            LookSweepPayload::on, LookSweepPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
