package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> clientes de la embestida: el jugador "entityId" carga, cancela, suelta, golpea o estampa a alguien (Rush.CHARGE_START...),
// con qué arma (Rush.SWORD...) y con cuánta carga (0-100). En HIT y SLAM, "target" = a quién (si no, -1)
public record RushAnimPayload(int entityId, int action, int kind, int power, int target) implements CustomPacketPayload {
    public static final Type<RushAnimPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "rush_anim"));
    public static final StreamCodec<ByteBuf, RushAnimPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RushAnimPayload::entityId,
            ByteBufCodecs.VAR_INT, RushAnimPayload::action,
            ByteBufCodecs.VAR_INT, RushAnimPayload::kind,
            ByteBufCodecs.VAR_INT, RushAnimPayload::power,
            ByteBufCodecs.VAR_INT, RushAnimPayload::target,
            RushAnimPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
