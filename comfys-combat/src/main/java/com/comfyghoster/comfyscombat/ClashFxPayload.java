package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> clientes cercanos: un parry, un bloqueo, una guardia rota o un choque de armas en este punto, para sus efectos en
// pantalla (ClashFx). attackerId / defenderId: quién golpeó y quién paró (-1 si no hay); sword = paró con un arma (chispas metálicas;
// si no, con los puños o el cuerpo: polvo)
public record ClashFxPayload(int kind, int attackerId, int defenderId, boolean sword, float x, float y, float z) implements CustomPacketPayload {
    public static final Type<ClashFxPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "clash_fx"));
    public static final StreamCodec<ByteBuf, ClashFxPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                net.minecraft.network.VarInt.write(buf, p.kind());
                net.minecraft.network.VarInt.write(buf, p.attackerId() + 1);
                net.minecraft.network.VarInt.write(buf, p.defenderId() + 1);
                buf.writeBoolean(p.sword());
                buf.writeFloat(p.x());
                buf.writeFloat(p.y());
                buf.writeFloat(p.z());
            },
            buf -> new ClashFxPayload(net.minecraft.network.VarInt.read(buf), net.minecraft.network.VarInt.read(buf) - 1,
                    net.minecraft.network.VarInt.read(buf) - 1, buf.readBoolean(), buf.readFloat(), buf.readFloat(), buf.readFloat()));

    public static final int PARRY = 0;
    public static final int BLOCK = 1;
    public static final int GUARD_BREAK = 2;
    public static final int CLASH = 3;
    // Parry BUENO: como el perfecto pero plateado y más pequeño
    public static final int GOOD_PARRY = 4;

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
