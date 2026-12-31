package com.comfyghoster.comfystales.client;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.comfyghoster.comfystales.ComfysTales;
import com.comfyghoster.comfystales.Tattoos;

import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

// Los tatuajes de cada jugador que se ve (los cuenta el servidor) y los del maniquí de la pantalla de creación
@EventBusSubscriber(modid = ComfysTales.MODID, value = Dist.CLIENT)
public final class ClientTattoos {
    private static final Map<UUID, Tattoos> TATTOOS = new ConcurrentHashMap<>();

    private ClientTattoos() {
    }

    public static void onSync(UUID player, Tattoos tattoos) {
        TATTOOS.put(player, tattoos);
    }

    public static Tattoos of(Player player) {
        return TATTOOS.getOrDefault(player.getUUID(), Tattoos.NONE);
    }

    static void setPreview(UUID id, Tattoos tattoos) {
        TATTOOS.put(id, tattoos);
    }

    static void clearPreview(UUID id) {
        TATTOOS.remove(id);
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        TATTOOS.clear();
    }
}
