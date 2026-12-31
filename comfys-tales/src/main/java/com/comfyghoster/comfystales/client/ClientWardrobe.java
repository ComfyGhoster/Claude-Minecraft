package com.comfyghoster.comfystales.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.comfyghoster.comfystales.Garments;
import com.comfyghoster.comfystales.WardrobePayloads;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// Lo que sabe tu ordenador del guardarropa: tus prendas (aprendidas y puestas) y lo que lleva puesto cada jugador que ves
// (por su número de entidad), para dibujarlo
public final class ClientWardrobe {
    private static List<String> learned = List.of();
    private static List<String> mine = List.of();
    private static final Map<Integer, List<String>> WORN = new HashMap<>();

    private ClientWardrobe() {
    }

    // ¿Tiene Comfy's Tales el servidor en el que juegas? Sin él no hay ropa que ponerse: cada uno se ve con su skin de siempre (y no se le manda
    // nada). En los menús, sin servidor, sí. Se pregunta a cada fotograma, así que se guarda la respuesta mientras sea la misma conexión
    private static net.minecraft.network.Connection asked;
    private static boolean answer;

    public static boolean serverHasTales() {
        net.minecraft.client.multiplayer.ClientPacketListener listener = Minecraft.getInstance().getConnection();
        if (listener == null) {
            asked = null;
            return true;
        }
        net.minecraft.network.Connection connection = listener.getConnection();
        if (connection != asked) {
            asked = connection;
            answer = connection.isMemoryConnection() || com.comfyghoster.comfystales.ModNetwork.peerHasTales(connection);
        }
        return answer;
    }

    public static void onMine(List<String> learnedNow, List<String> equippedNow) {
        learned = List.copyOf(learnedNow);
        mine = List.copyOf(equippedNow);
    }

    public static void onWorn(int entityId, List<String> equipped) {
        WORN.put(entityId, List.copyOf(equipped));
    }

    // El servidor pide abrir el guardarropa (al hacer clic derecho en un armario antiguo): ahora la ropa está en el inventario, así que se
    // abre el inventario (Comfy's HUD lo cambia por el suyo, con la barra de ropa junto al personaje)
    public static void open() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
        }
    }

    // La prenda que llevas en ese hueco (null si nada)
    public static Garments.Garment wornIn(Garments.Slot slot) {
        for (String id : mine) {
            Garments.Garment garment = Garments.byId(id);
            if (garment != null && garment.slot() == slot) {
                return garment;
            }
        }
        return null;
    }

    public static boolean knows(String garment) {
        return learned.contains(garment);
    }

    public static List<String> learned() {
        return learned;
    }

    // ¿Llevas puesta esta prenda? (tú)
    public static boolean wearing(String garment) {
        return mine.contains(garment);
    }

    // Lo que lleva puesto este jugador (vacío si no se sabe)
    public static List<String> wornBy(Entity player) {
        return WORN.getOrDefault(player.getId(), List.of());
    }

    public static boolean wears(Entity player, Garments.Garment garment) {
        return wornBy(player).contains(garment.id());
    }

    // Pedirle al servidor que te ponga o te quite una prenda
    static void toggle(Garments.Garment garment) {
        PacketDistributor.sendToServer(new WardrobePayloads.Toggle(garment.id()));
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        learned = List.of();
        mine = List.of();
        WORN.clear();
    }
}
