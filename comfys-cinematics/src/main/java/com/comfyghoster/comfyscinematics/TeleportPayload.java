package com.comfyghoster.comfyscinematics;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

// Servidor -> jugadores: "este jugador (entityId) se acaba de teletransportar de 'from' a 'to'". Lo manda TeleportWatcher a quien
// se teletransporta y a los que estaban cerca de donde salió o de donde llegó. "parts" dice qué le toca ver a cada uno (se suman):
// DEPARTURE = el sitio de salida está en tu mundo y cerca, ARRIVAL = el de llegada, SELF = eres tú, OTHER_WORLD = cambió de dimensión.
// "kind" es el tipo de teletransporte (TeleportWatcher.KIND_...)
public record TeleportPayload(int entityId, int kind, int parts, Vec3 from, Vec3 to) implements CustomPacketPayload {
    public static final int DEPARTURE = 1;
    public static final int ARRIVAL = 2;
    public static final int SELF = 4;
    public static final int OTHER_WORLD = 8;

    public static final Type<TeleportPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysCinematics.MODID, "teleport"));
    // Cómo se escribe y se lee en la conexión (a mano: son más datos de los que caben en StreamCodec.composite)
    public static final StreamCodec<ByteBuf, TeleportPayload> CODEC = StreamCodec.of(TeleportPayload::write, TeleportPayload::read);

    private static void write(ByteBuf buf, TeleportPayload payload) {
        buf.writeInt(payload.entityId());
        buf.writeByte(payload.kind());
        buf.writeByte(payload.parts());
        writeVec(buf, payload.from());
        writeVec(buf, payload.to());
    }

    private static TeleportPayload read(ByteBuf buf) {
        int entityId = buf.readInt();
        int kind = buf.readByte();
        int parts = buf.readByte();
        Vec3 from = readVec(buf);
        Vec3 to = readVec(buf);
        return new TeleportPayload(entityId, kind, parts, from, to);
    }

    private static void writeVec(ByteBuf buf, Vec3 v) {
        buf.writeDouble(v.x);
        buf.writeDouble(v.y);
        buf.writeDouble(v.z);
    }

    private static Vec3 readVec(ByteBuf buf) {
        return new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
    }

    public boolean has(int part) {
        return (parts & part) != 0;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
