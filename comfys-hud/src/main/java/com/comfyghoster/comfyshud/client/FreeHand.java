package com.comfyghoster.comfyshud.client;

import com.comfyghoster.comfyshud.BareHand;
import com.comfyghoster.comfyshud.BareHandPayload;
import com.comfyghoster.comfyshud.ComfysHud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// Cómo se llega a la mano libre (BareHand) y cómo se sale: girando la rueda. Va después de la casilla 9 y antes de la 1, como si fuera la
// décima. Elegir una casilla de otra forma (teclas 1-9, botón central) también la deja
@EventBusSubscriber(modid = ComfysHud.MODID, value = Dist.CLIENT)
public final class FreeHand {
    // Lo último que se le contó al servidor
    private static boolean sent;

    private FreeHand() {
    }

    // Solo con nuestra hotbar (la de Minecraft no tiene dónde dibujarla) y si el servidor también tiene Comfy's HUD
    public static boolean available() {
        Minecraft mc = Minecraft.getInstance();
        return Hotbar.active() && mc.getConnection() != null && mc.getConnection().hasChannel(BareHandPayload.TYPE);
    }

    public static boolean active() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && BareHand.is(player);
    }

    // Un paso de la rueda (positivo = hacia arriba = hacia la izquierda). true = ya está hecho; false = que lo haga Minecraft
    public static boolean scroll(Inventory inventory, double step) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || player.getInventory() != inventory || step == 0.0) {
            return false;
        }
        boolean left = step > 0.0;
        if (BareHand.is(player)) {
            inventory.selected = left ? 8 : 0;
            set(player, false);
            return true;
        }
        if (available() && inventory.selected == (left ? 0 : 8)) {
            set(player, true);
            return true;
        }
        return false;
    }

    // Se ha elegido una casilla de verdad
    public static void release() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            set(player, false);
        }
    }

    private static void set(LocalPlayer player, boolean bare) {
        BareHand.set(player, bare);
        sync(player);
    }

    private static void sync(LocalPlayer player) {
        boolean bare = BareHand.is(player);
        if (bare != sent && Minecraft.getInstance().getConnection() != null) {
            sent = bare;
            if (Minecraft.getInstance().getConnection().hasChannel(BareHandPayload.TYPE)) {
                PacketDistributor.sendToServer(new BareHandPayload(bare));
            }
        }
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        // (se apagó nuestra hotbar, o pasó a espectador)
        if (BareHand.is(player) && !available()) {
            BareHand.set(player, false);
        }
        sync(player);
    }

    @SubscribeEvent
    static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        sent = false;
    }

    // Al cambiar de dimensión o reaparecer, Minecraft crea un jugador nuevo en el cliente: sigue con la mano libre
    @SubscribeEvent
    static void onClone(ClientPlayerNetworkEvent.Clone event) {
        boolean bare = BareHand.is(event.getOldPlayer());
        BareHand.set(event.getNewPlayer(), bare);
        // (al reaparecer, el servidor también tiene un jugador nuevo: hay que volver a contárselo)
        sent = !bare;
    }
}
