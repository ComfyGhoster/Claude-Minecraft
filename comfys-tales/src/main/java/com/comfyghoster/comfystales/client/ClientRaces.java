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

    // Cuándo se cerró la pantalla de creación (en milisegundos): un momento después aún cuenta como "creando" (ver creatingCharacter)
    private static long creatorClosedAt = Long.MIN_VALUE / 2;
    private static final long CREATOR_GRACE_MS = 1000L;

    private ClientRaces() {
    }

    // Para Comfy's Cinematics (por reflexión: NO renombrar): ¿está la creación de personaje pendiente o abierta? Su cinemática de entrada
    // espera a que no lo esté. Tras cerrarla, aún un segundo: así llega antes el aviso de la caída del cielo, que va primero
    public static boolean creatingCharacter() {
        return pendingOpen || Minecraft.getInstance().screen instanceof CharacterScreen
                || System.currentTimeMillis() - creatorClosedAt < CREATOR_GRACE_MS;
    }

    static void creatorClosed() {
        creatorClosedAt = System.currentTimeMillis();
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

    // ¿Hay una creación de primera vez pendiente de abrirse? (CreatorHold)
    static boolean firstTimePending() {
        return pendingOpen && pendingFirstTime;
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
            // La creación de personaje (raza y apariencia). La pantalla antigua de solo raza (RaceScreen) ya no se abre
            minecraft.setScreen(new CharacterScreen(pendingFirstTime));
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        PlayerRaces.clearKnown();
        pendingOpen = false;
    }
}
