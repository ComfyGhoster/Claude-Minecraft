package com.comfyghoster.comfysscarymonsters.stealth;

import java.util.ArrayList;
import java.util.List;

import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

// Mensaje servidor -> un jugador: los monstruos cercanos que le han notado, para el indicador de detección (client.StealthClient).
// De cada uno: su id, en qué estado está (Stealth.State) y su sospecha (de 0 a 100). Una lista vacía quita los indicadores
public record StealthPayload(List<Entry> entries) implements CustomPacketPayload {
    public record Entry(int entityId, byte state, byte awareness) {
    }

    public static final Type<StealthPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysScaryMonsters.MODID, "stealth"));

    // Como mucho estos monstruos por mensaje (los dos lados cortan igual: si no, el que lee se encontraría datos de más)
    private static final int MAX_ENTRIES = 512;

    public static final StreamCodec<ByteBuf, StealthPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                int size = Math.min(payload.entries.size(), MAX_ENTRIES);
                ByteBufCodecs.VAR_INT.encode(buf, size);
                for (Entry e : payload.entries.subList(0, size)) {
                    ByteBufCodecs.VAR_INT.encode(buf, e.entityId);
                    buf.writeByte(e.state);
                    buf.writeByte(e.awareness);
                }
            },
            buf -> {
                int count = Math.clamp(ByteBufCodecs.VAR_INT.decode(buf), 0, MAX_ENTRIES);
                List<Entry> entries = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    entries.add(new Entry(ByteBufCodecs.VAR_INT.decode(buf), buf.readByte(), buf.readByte()));
                }
                return new StealthPayload(entries);
            });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
