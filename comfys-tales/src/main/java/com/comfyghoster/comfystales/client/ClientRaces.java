package com.comfyghoster.comfystales.client;

import java.util.UUID;

import com.comfyghoster.comfystales.PlayerRaces;

import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// Lo que el cliente sabe de las razas (la suya y la de los jugadores cercanos), y la apertura de la pantalla de elección
public final class ClientRaces {
    private static boolean pendingOpen;
    private static boolean pendingFirstTime;

    private ClientRaces() {
    }

    // La raza del propio jugador ("" = ninguna)
    public static String race() {
        Minecraft minecraft = Minecraft.getInstance();
        UUID self = minecraft.player != null ? minecraft.player.getUUID() : minecraft.getUser().getProfileId();
        return self == null ? "" : PlayerRaces.known(self);
    }

    public static void onSync(UUID player, String race) {
        PlayerRaces.setKnown(player, race);
        // La raza propia se recuerda para enseñar tu personaje en el menú principal (allí aún no hay mundo)
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.player.getUUID().equals(player)) {
            String stored = race.isEmpty() ? "human" : race;
            if (!stored.equals(TalesClientConfig.LAST_RACE.get())) {
                TalesClientConfig.LAST_RACE.set(stored);
                TalesClientConfig.SPEC.save();
            }
        }
    }

    // El servidor pide abrir la pantalla. No se abre en el acto: al entrar al mundo aún está la pantalla de carga, así
    // que se espera a que no haya ninguna otra pantalla delante
    public static void requestScreen(boolean firstTime) {
        pendingOpen = true;
        pendingFirstTime = firstTime;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (pendingOpen && minecraft.player != null && minecraft.level != null && minecraft.screen == null) {
            pendingOpen = false;
            minecraft.setScreen(new RaceScreen(pendingFirstTime));
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        PlayerRaces.clearKnown();
        pendingOpen = false;
    }
}
