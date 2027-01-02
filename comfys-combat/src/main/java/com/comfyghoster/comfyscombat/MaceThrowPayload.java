package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// El LANZAMIENTO LIBRE del mazo. Jugador -> servidor: RAISE (alza el mazo: botón derecho mantenido), LOWER (lo baja) o THROW (lo lanza:
// clic izquierdo con el mazo alzado). Servidor -> quienes lo ven: lo mismo con "playerId", para que vean la postura y el lanzamiento
public record MaceThrowPayload(int playerId, int action) implements CustomPacketPayload {
    public static final int RAISE = 0;
    public static final int LOWER = 1;
    public static final int THROW = 2;
    // Jugador -> servidor: lo siguiente que suelte, el tridente, sí se lanza (TridentThrow)
    public static final int TRIDENT = 3;
    public static final Type<MaceThrowPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "mace_throw"));
    public static final StreamCodec<ByteBuf, MaceThrowPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, MaceThrowPayload::playerId,
            ByteBufCodecs.VAR_INT, MaceThrowPayload::action,
            MaceThrowPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
