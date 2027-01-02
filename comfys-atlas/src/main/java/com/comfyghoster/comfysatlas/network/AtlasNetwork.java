package com.comfyghoster.comfysatlas.network;

import java.util.function.Consumer;

import com.comfyghoster.comfysatlas.death.DeathPoints;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

// Los mensajes de red de Comfy's Atlas. Un "payload" es un paquete de datos que viaja entre el servidor y el cliente
public final class AtlasNetwork {
    // Los pone el cliente al arrancar (así este código común no carga clases de cliente en un servidor)
    public static Consumer<QuestSyncPayload> onSync = payload -> {
    };
    public static Consumer<QuestNotifyPayload> onNotify = payload -> {
    };
    public static Consumer<FeatsPayload> onFeats = payload -> {
    };

    public static Consumer<ReadingPayload> onReading = payload -> {
    };

    private AtlasNetwork() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        // Versión "1": cliente y servidor tienen que llevar la misma
        PayloadRegistrar registrar = event.registrar("1").optional();
        registrar.playToClient(QuestSyncPayload.TYPE, QuestSyncPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> onSync.accept(payload)));
        registrar.playToClient(QuestNotifyPayload.TYPE, QuestNotifyPayload.CODEC,
                (payload, context) -> context.enqueueWork(() -> onNotify.accept(payload)));
        registrar.playToClient(FeatsPayload.TYPE, FeatsPayload.CODEC, (payload, context) -> context.enqueueWork(() -> onFeats.accept(payload)));
        registrar.playBidirectional(ReadingPayload.TYPE, ReadingPayload.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                ReadingPayload.onServer(player, payload.reading());
            } else {
                onReading.accept(payload);
            }
        }));
        registrar.playToServer(FeatsRequestPayload.TYPE, FeatsRequestPayload.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                FeatsPayload.answer(player);
            }
        }));
        registrar.playToServer(DeathTeleportPayload.TYPE, DeathTeleportPayload.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                DeathPoints.teleport(player, payload.pos());
            }
        }));
        registrar.playToServer(MapTeleportPayload.TYPE, MapTeleportPayload.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                DeathPoints.teleportToMap(player, payload.x(), payload.z());
            }
        }));
    }
}
