package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> clientes: "el jugador con este id da este golpe / levanta o baja la guardia", para que los demás lo vean
public record FistAnimPayload(int entityId, int action, int combo, int step, int target) implements CustomPacketPayload {
    public static final Type<FistAnimPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "fist_anim"));
    public static final StreamCodec<ByteBuf, FistAnimPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, FistAnimPayload::entityId,
            ByteBufCodecs.VAR_INT, FistAnimPayload::action,
            ByteBufCodecs.VAR_INT, FistAnimPayload::combo,
            ByteBufCodecs.VAR_INT, FistAnimPayload::step,
            ByteBufCodecs.INT, FistAnimPayload::target,
            FistAnimPayload::new);

    // (sin enemigo señalado)
    public FistAnimPayload(int entityId, int action, int combo, int step) {
        this(entityId, action, combo, step, -1);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
