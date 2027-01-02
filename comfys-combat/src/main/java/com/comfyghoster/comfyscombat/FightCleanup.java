package com.comfyghoster.comfyscombat;

import com.comfyghoster.comfyscombat.duel.Duel;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

// OLVIDAR LO QUE YA NO VALE (en el servidor). Cada parte del combate recuerda cosas de cada jugador en su mapa. Al reaparecer, Minecraft crea
// un jugador NUEVO con el mismo número que el de antes, y para esos mapas los dos son el mismo: la guardia levantada, la carga del giro o un
// golpe a medias seguían ahí después de morir (y desaparecían en cualquier momento, al borrar Java el jugador viejo). Aquí se borran al
// reaparecer y al salir; y al cerrar el mundo, las listas que guardan jugadores o mobs de ese mundo
@EventBusSubscriber(modid = ComfysCombat.MODID)
final class FightCleanup {
    private FightCleanup() {
    }

    private static void forget(ServerPlayer player, boolean online) {
        FightState.forget(player);
        ServerFists.forget(player);
        ServerSpin.forget(player);
        ServerRush.forget(player);
        ServerShield.forget(player);
        MaceThrow.forget(player);
        MaceToss.forget(player);
        Tide.forget(player);
        TideRide.forget(player);
        StabAim.setSweeping(player, false);
        UpFlurry.forget(player);
        RunSlash.forget(player);
        AirRising.forget(player);
        Duel.forget(player, online);
    }

    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            forget(player, true);
            ParryCharges.respawned(player, event.isEndConquered());
        }
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            forget(player, false);
        }
    }

    @SubscribeEvent
    static void onServerStopped(ServerStoppedEvent event) {
        ServerFists.clear();
        BladeLock.clear();
        Duel.clear();
        MaceSlam.clear();
        Tide.clear();
        ServerRush.clear();
        Riders.clear();
    }
}
