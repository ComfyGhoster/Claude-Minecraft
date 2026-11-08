package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> clientes: "el jugador con este id carga / cancela / gira", para que los demás lo vean
public record SpinAnimPayload(int entityId, int action) implements CustomPacketPayload {
    public static final Type<SpinAnimPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "spin_anim"));
    public static final StreamCodec<ByteBuf, SpinAnimPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SpinAnimPayload::entityId,
            ByteBufCodecs.VAR_INT, SpinAnimPayload::action,
            SpinAnimPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
