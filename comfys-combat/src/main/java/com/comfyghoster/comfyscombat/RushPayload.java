package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje cliente -> servidor de la embestida cargada: "empiezo a cargar / cancelo / suelto" (Rush.CHARGE_START...). "charged" = los ticks
// que el cliente cree que lleva cargados al soltar (el servidor se fía solo de lo que él mismo contó, con un margen)
public record RushPayload(int action, int charged) implements CustomPacketPayload {
    public static final Type<RushPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "rush"));
    public static final StreamCodec<ByteBuf, RushPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RushPayload::action,
            ByteBufCodecs.VAR_INT, RushPayload::charged,
            RushPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
