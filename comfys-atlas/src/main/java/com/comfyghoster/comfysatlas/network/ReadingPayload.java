package com.comfyghoster.comfysatlas.network;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import com.comfyghoster.comfysatlas.ComfysAtlas;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

// "Ese jugador ha abierto (o guardado) su Atlas": va del que lo abre al servidor, y de ahí a quienes lo ven, para que también vean el libro en sus manos
public record ReadingPayload(UUID who, boolean reading) implements CustomPacketPayload {
    public static final Type<ReadingPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "reading"));
    public static final StreamCodec<ByteBuf, ReadingPayload> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, ReadingPayload::who, ByteBufCodecs.BOOL,
            ReadingPayload::reading, ReadingPayload::new);
    // (en el servidor) quiénes lo tienen abierto
    private static final Set<UUID> READERS = new HashSet<>();

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    // En el servidor. (Quién es lo dice la conexión, no el mensaje: nadie puede hablar por otro)
    static void onServer(ServerPlayer player, boolean reading) {
        if (reading ? READERS.add(player.getUUID()) : READERS.remove(player.getUUID())) {
            ReadingPayload payload = new ReadingPayload(player.getUUID(), reading);
            for (ServerPlayer other : player.serverLevel().players()) {
                if (other != player && other.connection.hasChannel(TYPE)) {
                    PacketDistributor.sendToPlayer(other, payload);
                }
            }
        }
    }

    // Alguien empieza a ver a "seen": se le cuenta si está leyendo
    public static void onSeen(ServerPlayer watcher, ServerPlayer seen) {
        if (watcher.connection.hasChannel(TYPE)) {
            PacketDistributor.sendToPlayer(watcher, new ReadingPayload(seen.getUUID(), READERS.contains(seen.getUUID())));
        }
    }

    public static void forget(UUID who) {
        READERS.remove(who);
    }
}
