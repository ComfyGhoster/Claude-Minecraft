package com.comfyghoster.comfysatlas.client.map;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.player.LocalPlayer;

// CUÁNDO SE BORRA UN PUNTO DE MUERTE: ya cumplió su función en cuanto llegas a él, andando o con el viaje del menú
public final class DeathMarks {
    // A esta distancia (bloques) se da por alcanzado
    private static final double NEAR = 6.0;
    // El viaje te deja en el sitio seguro más cercano, que puede no estar pegado: vale llegar a esta distancia, y en este tiempo (ticks)
    private static final double TRAVEL_NEAR = 48.0;
    private static final int TRAVEL_TICKS = 200;

    @Nullable
    private static MapStore.Marker travelTo;
    private static int travelLeft;

    private DeathMarks() {
    }

    // Se acaba de pedir el viaje a este punto. No se borra ya: si el servidor lo rechaza, el punto sigue haciendo falta
    public static void travelling(MapStore.Marker death) {
        travelTo = death;
        travelLeft = TRAVEL_TICKS;
    }

    // Cada tick, con el jugador vivo
    public static void tick(LocalPlayer player) {
        if (travelTo != null) {
            if (near(player, travelTo, TRAVEL_NEAR)) {
                MapStore.removeMarker(travelTo);
                travelTo = null;
            } else if (--travelLeft <= 0) {
                travelTo = null;
            }
        }
        if (player.tickCount % 10 != 0) {
            return;
        }
        for (MapStore.Marker marker : List.copyOf(MapStore.markers())) {
            if (marker.isDeath() && near(player, marker, NEAR)) {
                MapStore.removeMarker(marker);
            }
        }
    }

    private static boolean near(LocalPlayer player, MapStore.Marker marker, double distance) {
        return player.level().dimension().location().toString().equals(marker.dimension())
                && player.distanceToSqr(marker.x() + 0.5, marker.y(), marker.z() + 0.5) < distance * distance;
    }
}
