package com.comfyghoster.comfyscombat;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// Qué estilo de combate a mano lleva cada jugador (Strike.Style). Lo decide otro mod (Comfy's Tales, según la raza) con
// CombatApi.setFightingStyle; Comfy's Combat solo lo guarda:
// - en el servidor, el de cada jugador (no se guarda en disco: el mod que lo manda lo vuelve a mandar al entrar)
// - en el cliente, solo el tuyo (el servidor te lo cuenta): con él eliges los combos
// Los demás jugadores no necesitan saber el estilo de otros: sus golpes llegan ya con el número de combo
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class Styles {
    private static final Map<UUID, Strike.Style> SERVER = new ConcurrentHashMap<>();
    private static volatile Strike.Style local = Strike.Style.DEFAULT;

    private Styles() {
    }

    // Servidor: el estilo de este jugador
    public static Strike.Style of(Player player) {
        return SERVER.getOrDefault(player.getUUID(), Strike.Style.DEFAULT);
    }

    // Servidor: cambia el estilo y se lo cuenta al jugador
    public static void set(ServerPlayer player, Strike.Style style) {
        Strike.Style old = SERVER.put(player.getUUID(), style);
        if (old != style) {
            PacketDistributor.sendToPlayer(player, new StylePayload(style.ordinal()));
        }
    }

    // Cliente: tu estilo
    public static Strike.Style local() {
        return local;
    }

    public static void setLocal(Strike.Style style) {
        local = style;
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SERVER.remove(player.getUUID());
        }
    }

    // Cliente: al salir del mundo se olvida
    @EventBusSubscriber(modid = ComfysCombat.MODID, value = Dist.CLIENT)
    static final class ClientReset {
        private ClientReset() {
        }

        @SubscribeEvent
        static void onLogout(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
            local = Strike.Style.DEFAULT;
        }
    }
}
