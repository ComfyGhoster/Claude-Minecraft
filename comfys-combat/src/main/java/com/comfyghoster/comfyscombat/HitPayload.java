package com.comfyghoster.comfyscombat;

import java.util.List;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> clientes: "el golpe de este jugador acertó a estos". Con él cada pantalla hace la pausa de impacto (la
// animación y la estela del que golpea se congelan "ticks" ticks y los golpeados tiemblan), el destello del golpe y, en la del
// que golpea, la sacudida de cámara.
// - strength: lo fuerte que fue (0 suave, 1 normal, 2 fuerte, 3 muy fuerte): tamaño del destello y de la sacudida
// - freezeAttacker: si se congela también al que golpea (en el giro no: daña a todos de golpe al empezar y se vería un tirón)
// - height: a qué altura fue el golpe (bloques sobre los pies de quien golpea), para que el destello salga ahí
public record HitPayload(int attackerId, int ticks, int strength, boolean freezeAttacker, float height, List<Integer> targets)
        implements CustomPacketPayload {
    public static final Type<HitPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "hit"));
    public static final StreamCodec<ByteBuf, HitPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, HitPayload::attackerId,
            ByteBufCodecs.VAR_INT, HitPayload::ticks,
            ByteBufCodecs.VAR_INT, HitPayload::strength,
            ByteBufCodecs.BOOL, HitPayload::freezeAttacker,
            ByteBufCodecs.FLOAT, HitPayload::height,
            ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), HitPayload::targets,
            HitPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
