package com.comfyghoster.comfyscombat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> clientes: algo del duelo de los mobs (ver duel.Duel):
// - type POSE: "el mob con esta id hace este golpe (kind = el número de Strike) o postura (kind negativo, ver Pose) durante tantos ticks"
// - type CLASH: dos espadas chocan en este punto: sacudida de cámara fuerte (strength 0 a 3)
// - type PARRY: una parada perfecta (mob o jugador) en este punto: sacudida de cámara media
public record DuelFxPayload(int fx, int entityId, int kind, int ticks, int strength, float x, float y, float z)
        implements CustomPacketPayload {
    public static final Type<DuelFxPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "duel_fx"));
    public static final StreamCodec<ByteBuf, DuelFxPayload> CODEC = StreamCodec.of(
            (buf, p) -> {
                net.minecraft.network.VarInt.write(buf, p.fx());
                net.minecraft.network.VarInt.write(buf, p.entityId());
                net.minecraft.network.VarInt.write(buf, p.kind());
                net.minecraft.network.VarInt.write(buf, p.ticks());
                net.minecraft.network.VarInt.write(buf, p.strength());
                buf.writeFloat(p.x());
                buf.writeFloat(p.y());
                buf.writeFloat(p.z());
            },
            buf -> new DuelFxPayload(net.minecraft.network.VarInt.read(buf), net.minecraft.network.VarInt.read(buf), net.minecraft.network.VarInt.read(buf),
                    net.minecraft.network.VarInt.read(buf), net.minecraft.network.VarInt.read(buf), buf.readFloat(), buf.readFloat(), buf.readFloat()));

    public static final int POSE = 0;
    public static final int CLASH = 1;
    public static final int PARRY = 2;
    // El jugador se libera de un agarre empujando al rival: hace la animación de empuje (las dos palmas)
    public static final int PUSH = 3;
    // Un mob que pelea como el jugador (Asha, de Comfy's Companions; ver MobCombat): kind = el número de Strike, ticks = el combo
    // (-1 suelto) y strength = el golpe dentro del combo. Con MOB_POSE, kind es una postura (GUARD) que dura ticks; MOB_STOP la quita
    public static final int MOB_STRIKE = 4;
    public static final int MOB_POSE = 5;
    public static final int MOB_STOP = 6;

    // Posturas de los mobs (kind negativo en POSE)
    public static final int GUARD = -1;
    public static final int DODGE_LEFT = -2;
    public static final int DODGE_RIGHT = -3;
    public static final int DODGE_BACK = -4;
    public static final int STAGGER = -5;
    // Has perdido el forcejeo: te tiran hacia delante (animación de tropiezo en tu pantalla)
    public static final int THROWN = 7;

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
