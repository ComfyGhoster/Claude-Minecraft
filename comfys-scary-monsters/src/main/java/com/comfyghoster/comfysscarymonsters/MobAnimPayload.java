package com.comfyghoster.comfysscarymonsters;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;

// Mensaje servidor -> clientes: "el mob con este id empieza la animación X (ver MobAnim) durante tantos ticks".
// Con duración 0 (o MobAnim.NONE) la corta
public record MobAnimPayload(int entityId, int anim, int durationTicks) implements CustomPacketPayload {
    public static final Type<MobAnimPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysScaryMonsters.MODID, "mob_anim"));
    public static final StreamCodec<ByteBuf, MobAnimPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, MobAnimPayload::entityId,
            ByteBufCodecs.VAR_INT, MobAnimPayload::anim,
            ByteBufCodecs.VAR_INT, MobAnimPayload::durationTicks,
            MobAnimPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    // Lo envía a todos los jugadores que ven a ese mob (si es un jugador, también a él mismo)
    public static void send(Entity mob, int anim, int durationTicks) {
        // (subido encima de alguien solo hace el agarre: otra tarea no se lo puede cortar y dejarlo sentado sin más)
        if (anim != MobAnim.GRAB && mob instanceof net.minecraft.world.entity.Mob grabber
                && com.comfyghoster.comfysscarymonsters.attack.GrabManager.isGrabbing(grabber)) {
            return;
        }
        MobAnimPayload payload = new MobAnimPayload(mob.getId(), anim, durationTicks);
        if (mob instanceof net.minecraft.server.level.ServerPlayer) {
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(mob, payload);
        } else {
            PacketDistributor.sendToPlayersTrackingEntity(mob, payload);
        }
    }
}
