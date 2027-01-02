package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

// Mensaje servidor -> quienes lo ven: LA MAREA del tridente (Tide). kind = LEVEL: el jugador tiene ahora "power" de marea; WAVE: suelta una ola recta
// desde (x, y, z) hacia (dx, dz), de "length" bloques de largo y "half" a cada lado; RING: la misma ola en círculo
public record TidePayload(int kind, int playerId, int power, double x, double y, double z, float dx, float dz, float length, float half)
        implements CustomPacketPayload {
    public static final int LEVEL = 0;
    public static final int WAVE = 1;
    public static final int RING = 2;
    // (la que monta el jugador: va con él; "length" son los ticks que dura)
    public static final int RIDE = 3;
    public static final Type<TidePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "tide"));
    public static final StreamCodec<ByteBuf, TidePayload> CODEC = StreamCodec.of((buf, p) -> {
        buf.writeByte(p.kind());
        ByteBufCodecs.VAR_INT.encode(buf, p.playerId());
        buf.writeByte(p.power());
        if (p.kind() != LEVEL) {
            buf.writeDouble(p.x());
            buf.writeDouble(p.y());
            buf.writeDouble(p.z());
            buf.writeFloat(p.dx());
            buf.writeFloat(p.dz());
            buf.writeFloat(p.length());
            buf.writeFloat(p.half());
        }
    }, buf -> {
        int kind = buf.readByte();
        int player = ByteBufCodecs.VAR_INT.decode(buf);
        int power = buf.readByte();
        return kind == LEVEL ? level(player, power) : new TidePayload(kind, player, power, buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat());
    });

    static TidePayload level(int player, int power) {
        return new TidePayload(LEVEL, player, power, 0.0, 0.0, 0.0, 0.0f, 0.0f, 0.0f, 0.0f);
    }

    static TidePayload wave(int player, boolean ring, Vec3 from, Vec3 dir, float length, float half, int power) {
        return new TidePayload(ring ? RING : WAVE, player, power, from.x, from.y, from.z, (float) dir.x, (float) dir.z, length, half);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
