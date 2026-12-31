package com.comfyghoster.comfyscinematics;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.SleepFinishedTimeEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

// Dormir, en el SERVIDOR: aquí NO se cambia nada. Minecraft salta la noche como siempre (la hora, el clima, las estadísticas, el punto de
// reaparición, los fantasmas y los mods que escuchan SleepFinishedTimeEvent quedan igual que sin el mod) y, cuando ya ha pasado, se cuenta
// a los jugadores de ese mundo de qué hora a qué hora se ha saltado, en UN solo mensaje. Lo de ver correr la noche es cosa de la pantalla
// de cada uno (NightClock y SleepShot). Con doDaylightCycle apagado no hay evento ni salto: nadie ve nada, como debe ser
@EventBusSubscriber(modid = ComfysCinematics.MODID)
public final class NightSkipServer {
    private record Skip(long from, Set<UUID> sleepers) {
    }

    private static final Map<ResourceKey<Level>, Skip> PENDING = new HashMap<>();

    private NightSkipServer() {
    }

    // Justo antes del salto: todavía es de noche y los que duermen siguen en la cama
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onSleepFinished(SleepFinishedTimeEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            Set<UUID> sleepers = new HashSet<>();
            for (ServerPlayer player : level.players()) {
                if (player.isSleeping()) {
                    sleepers.add(player.getUUID());
                }
            }
            PENDING.put(level.dimension(), new Skip(level.getDayTime(), sleepers));
        }
    }

    // Al acabar ese mismo tick: la hora que ha quedado DE VERDAD (otro mod pudo cambiarla)
    @SubscribeEvent
    static void onLevelTick(LevelTickEvent.Post event) {
        if (PENDING.isEmpty() || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Skip skip = PENDING.remove(level.dimension());
        if (skip == null || level.getDayTime() - skip.from() < NightClock.MIN_SKIP) {
            return;
        }
        for (ServerPlayer player : level.players()) {
            FirstFallNetwork.send(player, new NightSkipPayload(skip.from(), level.getDayTime(), skip.sleepers().contains(player.getUUID())));
        }
    }

    @SubscribeEvent
    static void onStopped(ServerStoppedEvent event) {
        PENDING.clear();
    }
}
