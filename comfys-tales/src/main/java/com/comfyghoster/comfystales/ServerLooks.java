package com.comfyghoster.comfystales;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.Util;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// EN EL SERVIDOR: recuerda el aspecto de cada jugador mientras está conectado (lo manda él al entrar y cada vez que lo cambia) y se lo cuenta a quien le ve
@EventBusSubscriber(modid = ComfysTales.MODID)
public final class ServerLooks {
    // Entre un cambio y el siguiente (que un cliente modificado no inunde a los demás de imágenes)
    private static final long EVERY_MS = 400L;
    private static final Map<UUID, Look> LOOKS = new HashMap<>();
    private static final Map<UUID, Long> LAST = new HashMap<>();

    private ServerLooks() {
    }

    public static void set(ServerPlayer player, Look look) {
        long now = Util.getMillis();
        Long last = LAST.put(player.getUUID(), now);
        if (last != null && now - last < EVERY_MS) {
            return;
        }
        Look clean = look.sanitized();
        LOOKS.put(player.getUUID(), clean);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, new Look.Sync(player.getUUID(), clean));
    }

    @SubscribeEvent
    static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer watcher && LOOKS.containsKey(target.getUUID())) {
            PacketDistributor.sendToPlayer(watcher, new Look.Sync(target.getUUID(), LOOKS.get(target.getUUID())));
        }
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        LOOKS.remove(event.getEntity().getUUID());
        LAST.remove(event.getEntity().getUUID());
    }
}
