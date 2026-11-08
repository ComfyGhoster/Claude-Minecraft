package com.comfyghoster.comfystales;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.player.Player;

// ¿De qué raza es este jugador? Funciona en los dos lados:
// - en el servidor, se mira lo guardado en el jugador (ModAttachments.RACE)
// - en el cliente, lo que el servidor le ha contado (de sí mismo y de los jugadores que tiene cerca)
public final class PlayerRaces {
    // Lo que sabe el cliente: jugador -> raza. (Es un simple mapa; lo rellena el cliente al recibir RacePayloads.Sync)
    private static final Map<UUID, String> KNOWN_ON_CLIENT = new ConcurrentHashMap<>();

    private PlayerRaces() {
    }

    public static String raceIdOf(Player player) {
        if (player.level().isClientSide) {
            return KNOWN_ON_CLIENT.getOrDefault(player.getUUID(), "");
        }
        return player.getData(ModAttachments.RACE);
    }

    @Nullable
    public static Race raceOf(Player player) {
        return Races.byId(raceIdOf(player));
    }

    public static boolean is(Player player, Race race) {
        return race.id().equals(raceIdOf(player));
    }

    // Solo el cliente
    public static void setKnown(UUID player, String race) {
        if (race.isEmpty()) {
            KNOWN_ON_CLIENT.remove(player);
        } else {
            KNOWN_ON_CLIENT.put(player, race);
        }
    }

    public static String known(UUID player) {
        return KNOWN_ON_CLIENT.getOrDefault(player, "");
    }

    public static void clearKnown() {
        KNOWN_ON_CLIENT.clear();
    }
}
