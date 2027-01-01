package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> clientes: "este jugador ha parado un arma de filo con los puños" (pasa un poco de daño: el "¡Bloqueado!" que flota en el
// aire explica que el bloqueo sí funcionó). Para él y para quienes le ven
public record BlockedPayload(int entityId) implements CustomPacketPayload {
    public static final Type<BlockedPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "blocked"));
    public static final StreamCodec<ByteBuf, BlockedPayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, BlockedPayload::entityId,
            BlockedPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
