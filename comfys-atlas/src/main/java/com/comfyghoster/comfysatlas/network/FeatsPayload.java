package com.comfyghoster.comfysatlas.network;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.comfyghoster.comfysatlas.feat.Feat;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

// Servidor → jugador: los logros que existen, en varios envíos si son muchos (con muchos mods puede haber miles). first = empieza la lista; last = ya están
public record FeatsPayload(boolean first, boolean last, List<Feat> feats) implements CustomPacketPayload {
    public static final Type<FeatsPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "feats"));
    public static final StreamCodec<RegistryFriendlyByteBuf, FeatsPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, FeatsPayload::first,
            ByteBufCodecs.BOOL, FeatsPayload::last,
            Feat.CODEC.apply(ByteBufCodecs.list()), FeatsPayload::feats,
            FeatsPayload::new);
    private static final int PER_PACKET = 200;
    // (para que nadie pueda pedir la lista sin parar)
    private static final int WAIT_TICKS = 40;
    private static final Map<ServerPlayer, Integer> LAST = new WeakHashMap<>();

    static void answer(ServerPlayer player) {
        int now = player.server.getTickCount();
        Integer last = LAST.get(player);
        if (last != null && now - last < WAIT_TICKS) {
            return;
        }
        LAST.put(player, now);
        List<Feat> all = Feat.collect(player.server.getAdvancements().tree());
        for (int from = 0; from < Math.max(1, all.size()); from += PER_PACKET) {
            int to = Math.min(all.size(), from + PER_PACKET);
            PacketDistributor.sendToPlayer(player, new FeatsPayload(from == 0, to == all.size(), List.copyOf(all.subList(from, to))));
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
