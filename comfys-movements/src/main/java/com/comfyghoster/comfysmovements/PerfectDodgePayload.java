package com.comfyghoster.comfysmovements;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> jugadores cercanos: "este jugador ha hecho un esquive perfecto".
// Con él cada cliente pinta el "¡Esquivado!" flotante y, si se creó la zona lenta (zone = true), el anillo azul, el efecto
// de pantalla (fuerte para quien esquivó, suave para los jugadores frenados) y la cámara lenta de los proyectiles.
// text = con el "¡Esquivado!" (un parry con los puños ya enseña "Bloqueado": solo uno).
// slowedIds son las entidades frenadas (con duración "ticks", la de los jefes es la mitad: va en bossIds)
public record PerfectDodgePayload(int dodgerId, double x, double y, double z, float radius, int ticks, int tickRate,
        boolean zone, List<Integer> slowedIds, List<Integer> bossIds, boolean text) implements CustomPacketPayload {
    public static final Type<PerfectDodgePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "perfect_dodge"));
    public static final StreamCodec<FriendlyByteBuf, PerfectDodgePayload> CODEC =
            StreamCodec.of((buf, payload) -> payload.write(buf), PerfectDodgePayload::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeVarInt(dodgerId);
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        buf.writeFloat(radius);
        buf.writeVarInt(ticks);
        buf.writeVarInt(tickRate);
        buf.writeBoolean(zone);
        writeIds(buf, slowedIds);
        writeIds(buf, bossIds);
        buf.writeBoolean(text);
    }

    private static PerfectDodgePayload read(FriendlyByteBuf buf) {
        return new PerfectDodgePayload(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readFloat(),
                buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), readIds(buf), readIds(buf), buf.readBoolean());
    }

    private static void writeIds(FriendlyByteBuf buf, List<Integer> ids) {
        buf.writeVarInt(ids.size());
        for (int id : ids) {
            buf.writeVarInt(id);
        }
    }

    // Como mucho unos miles: un mensaje roto o malicioso no puede pedir una lista gigante
    private static List<Integer> readIds(FriendlyByteBuf buf) {
        int count = Math.min(buf.readVarInt(), 4096);
        List<Integer> ids = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ids.add(buf.readVarInt());
        }
        return ids;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
