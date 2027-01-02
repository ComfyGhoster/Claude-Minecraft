package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> quienes lo ven: el MAZO azota el suelo en (x, y, z). kind = SLAM (el azote cargado: la onda de bloques que saltan, de
// "radius" bloques) o HIT (un golpe al suelo de un combo: una onda pequeña). Los bloques que saltan son SOLO un dibujo (MaceFx): ningún
// bloque de verdad se mueve ni se rompe. "playerId" = quién lo dio (su pantalla tiembla más)
public record MaceFxPayload(int kind, int playerId, double x, double y, double z, float radius, boolean great) implements CustomPacketPayload {
    public static final int SLAM = 0;
    public static final int HIT = 1;
    // Caer en creativo tras dejar de volar (CreativeLanding): como SLAM, pero los bloques saltan más alto cuanto mayor es "radius"
    public static final int LANDING = 2;
    public static final Type<MaceFxPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "mace_fx"));
    public static final StreamCodec<ByteBuf, MaceFxPayload> CODEC = StreamCodec.of((buf, p) -> {
        buf.writeByte(p.kind());
        ByteBufCodecs.VAR_INT.encode(buf, p.playerId());
        buf.writeDouble(p.x());
        buf.writeDouble(p.y());
        buf.writeDouble(p.z());
        buf.writeFloat(p.radius());
        buf.writeBoolean(p.great());
    }, buf -> new MaceFxPayload(buf.readByte(), ByteBufCodecs.VAR_INT.decode(buf), buf.readDouble(), buf.readDouble(), buf.readDouble(),
            buf.readFloat(), buf.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
