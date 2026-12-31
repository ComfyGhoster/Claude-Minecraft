package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> quienes lo ven: el remate BUMERÁN del mazo. El jugador "playerId" lanza (una COPIA dibujada de) su mazo girando hacia
// "targetId" (-1 = a ningún enemigo: hacia el punto tx, ty, tz); tarda "outTicks" en llegar y "backTicks" en volver a sus manos. El mazo
// de verdad no sale nunca del inventario (MaceToss / MaceFx)
public record MaceTossPayload(int playerId, int targetId, double tx, double ty, double tz, int outTicks, int backTicks)
        implements CustomPacketPayload {
    public static final Type<MaceTossPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "mace_toss"));
    public static final StreamCodec<ByteBuf, MaceTossPayload> CODEC = StreamCodec.of((buf, p) -> {
        ByteBufCodecs.VAR_INT.encode(buf, p.playerId());
        ByteBufCodecs.VAR_INT.encode(buf, p.targetId());
        buf.writeDouble(p.tx());
        buf.writeDouble(p.ty());
        buf.writeDouble(p.tz());
        ByteBufCodecs.VAR_INT.encode(buf, p.outTicks());
        ByteBufCodecs.VAR_INT.encode(buf, p.backTicks());
    }, buf -> new MaceTossPayload(ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf), buf.readDouble(), buf.readDouble(),
            buf.readDouble(), ByteBufCodecs.VAR_INT.decode(buf), ByteBufCodecs.VAR_INT.decode(buf)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
