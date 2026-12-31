package com.comfyghoster.comfysmovements;

import java.util.Map;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;

// REMO RÁPIDO: ¿cuánto más rápido rema el que conduce esta barca? Lo pregunta BoatRowMixin en cada tick de la barca, tanto en el cliente
// (velocidad de la barca y de los remos que se ven) como en el servidor (ritmo del chapoteo de los remos).
// - En el cliente: el jugador de este ordenador (client/FastRow) y los demás que avisó el servidor (FAST_ROW_START/END)
// - En el servidor: los que avisaron que reman rápido (ExtraExhaustion, que además les gasta comida)
// No usa clases del cliente, para que también funcione en un servidor dedicado
public final class BoatRowing {
    // Cliente: el jugador de este ordenador si ahora rema rápido (null = no)
    private static volatile Player localRower;
    // Cliente: los demás jugadores que reman rápido
    private static final Map<Player, Boolean> REMOTE = PlayerMaps.create();

    private BoatRowing() {
    }

    // 1 = remo normal; más de 1 = cuánto más rápido (Config.FAST_ROW_MULTIPLIER)
    public static double scale(Boat boat) {
        if (!Config.FAST_ROW.get()) {
            return 1.0;
        }
        Entity driver = boat.getControllingPassenger();
        if (!(driver instanceof Player player)) {
            return 1.0;
        }
        boolean fast;
        if (boat.level().isClientSide) {
            fast = player == localRower || REMOTE.containsKey(player);
        } else {
            fast = player instanceof ServerPlayer serverPlayer && ExtraExhaustion.isRowingFast(serverPlayer);
        }
        return fast ? Config.FAST_ROW_MULTIPLIER.get() : 1.0;
    }

    // Cliente: el jugador de este ordenador empieza (player) o deja (null) de remar rápido
    public static void setLocal(Player player) {
        localRower = player;
    }

    // Cliente: el servidor avisa de que otro jugador empieza o deja de remar rápido
    public static void setRemote(Player player, boolean on) {
        if (on) {
            REMOTE.put(player, true);
        } else {
            REMOTE.remove(player);
        }
    }

    // Cliente: al cambiar de mundo o reaparecer (los demás no se borran: el servidor puede haber avisado ya de los del mundo nuevo)
    public static void reset() {
        localRower = null;
    }
}
