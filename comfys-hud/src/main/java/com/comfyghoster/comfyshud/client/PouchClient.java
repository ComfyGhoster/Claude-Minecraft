package com.comfyghoster.comfyshud.client;

import com.comfyghoster.comfyshud.ComfysHud;
import com.comfyghoster.comfyshud.PouchBag;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

// Los huecos de la mochila en el cliente. Minecraft crea un jugador nuevo al entrar, al reaparecer y al cambiar de dimensión: cada vez se le
// añaden, antes de que llegue el contenido del servidor, y solo si el servidor también la tiene (ver PouchBag)
@EventBusSubscriber(modid = ComfysHud.MODID, value = Dist.CLIENT)
public final class PouchClient {
    private PouchClient() {
    }

    @SubscribeEvent
    static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        add(event.getPlayer());
    }

    @SubscribeEvent
    static void onClone(ClientPlayerNetworkEvent.Clone event) {
        add(event.getNewPlayer());
    }

    private static void add(LocalPlayer player) {
        if (player.connection.hasChannel(PouchBag.CreativeSet.TYPE)) {
            PouchBag.addSlots(player);
        }
    }

    // La pantalla abierta enseña la mochila (o deja de hacerlo): se apunta aquí y se avisa al servidor
    static void show(boolean visible) {
        if (PouchBag.shown == visible) {
            return;
        }
        PouchBag.shown = visible;
        LocalPlayer player = Minecraft.getInstance().player;
        if (available(player) && player.connection.getConnection().isConnected() && player.connection.hasChannel(PouchBag.Open.TYPE)) {
            PouchBag.of(player).open = visible;
            player.connection.send(new PouchBag.Open(visible));
        }
    }

    static boolean available(LocalPlayer player) {
        return player != null && PouchBag.firstSlot(player.inventoryMenu) >= 0;
    }
}
