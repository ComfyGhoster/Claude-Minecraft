package com.comfyghoster.comfyshud;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

// EL DAÑO QUE HACE UN JUGADOR (servidor -> los que ven al golpeado): cuánto ha sido de verdad, ya con armadura y efectos. El número lo pinta
// client.DamageNumbers. Optativo: con quien no tiene el mod no se usa
public record DamagePayload(int targetId, int attackerId, float amount) implements CustomPacketPayload {
    public static final Type<DamagePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(ComfysHud.MODID, "damage"));
    public static final StreamCodec<ByteBuf, DamagePayload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, DamagePayload::targetId, ByteBufCodecs.VAR_INT,
            DamagePayload::attackerId, ByteBufCodecs.FLOAT, DamagePayload::amount, DamagePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void init(IEventBus modEventBus) {
        modEventBus.addListener(RegisterPayloadHandlersEvent.class, event -> event.registrar("1").optional().playToClient(TYPE, CODEC,
                (payload, context) -> context.enqueueWork(() -> com.comfyghoster.comfyshud.client.DamageNumbers.onPayload(payload))));
        NeoForge.EVENT_BUS.addListener(LivingDamageEvent.Post.class, DamagePayload::onDamage);
    }

    // (getEntity = quien lo causa: también vale con flechas y tridentes lanzados)
    private static void onDamage(LivingDamageEvent.Post event) {
        float amount = event.getNewDamage();
        if (amount <= 0.0f || event.getEntity().level().isClientSide || !(event.getSource().getEntity() instanceof ServerPlayer attacker)
                || attacker == event.getEntity()) {
            return;
        }
        DamagePayload payload = new DamagePayload(event.getEntity().getId(), attacker.getId(), amount);
        for (Player one : event.getEntity().level().players()) {
            // (a quien tenga el mod y esté cerca; el que golpea, siempre)
            if (one instanceof ServerPlayer near && near.connection.hasChannel(TYPE) && (near == attacker || near.distanceToSqr(event.getEntity()) < 48.0 * 48.0)) {
                PacketDistributor.sendToPlayer(near, payload);
            }
        }
    }
}
