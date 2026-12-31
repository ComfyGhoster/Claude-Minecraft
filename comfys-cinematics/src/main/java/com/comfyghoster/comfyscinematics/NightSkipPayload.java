package com.comfyghoster.comfyscinematics;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Servidor -> jugadores del mundo: "se durmió lo suficiente y la hora ha saltado de aquí a aquí". slept = tú eras de los que dormían (ves la
// cinemática); si no, solo ves correr el cielo desde donde estés
public record NightSkipPayload(long from, long to, boolean slept) implements CustomPacketPayload {
    public static final Type<NightSkipPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCinematics.MODID, "night_skip"));
    public static final StreamCodec<ByteBuf, NightSkipPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_LONG, NightSkipPayload::from,
            ByteBufCodecs.VAR_LONG, NightSkipPayload::to,
            ByteBufCodecs.BOOL, NightSkipPayload::slept,
            NightSkipPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
