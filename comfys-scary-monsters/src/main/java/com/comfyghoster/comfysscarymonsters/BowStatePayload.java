package com.comfyghoster.comfysscarymonsters;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

// Mensaje servidor -> clientes: "el esqueleto con este id lleva el arco a la espalda (true) o en la mano (false)".
// En el servidor el arco nunca sale de su mano (así se guarda y se suelta al morir como siempre); los clientes lo dibujan
// a la espalda y la mano vacía
public record BowStatePayload(int entityId, boolean onBack) implements CustomPacketPayload {
    public static final Type<BowStatePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysScaryMonsters.MODID, "bow_state"));
    public static final StreamCodec<ByteBuf, BowStatePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, BowStatePayload::entityId,
            ByteBufCodecs.BOOL, BowStatePayload::onBack,
            BowStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void send(Entity skeleton, boolean onBack) {
        PacketDistributor.sendToPlayersTrackingEntity(skeleton, new BowStatePayload(skeleton.getId(), onBack));
    }

    public static void sendTo(Player player, Entity skeleton, boolean onBack) {
        if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
            PacketDistributor.sendToPlayer(serverPlayer, new BowStatePayload(skeleton.getId(), onBack));
        }
    }
}
