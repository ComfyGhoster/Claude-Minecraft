package com.comfyghoster.comfyscinematics;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// Detecta en el SERVIDOR cuándo un jugador se teletransporta y avisa (TeleportPayload) a él y a los que estaban cerca, para que
// sus pantallas pongan el efecto (TeleportFx). Dos pistas:
// 1. Los eventos de NeoForge que avisan ANTES de teletransportar: comandos (/tp, /teleport, /spreadplayers), perla de ender y
//    fruta coral. Se apunta el tipo y, en el siguiente tick del jugador, se comprueba que de verdad se movió.
// 2. Un salto grande de posición de un tick al siguiente, sin evento pero hecho por el servidor: casi siempre es otro mod
//    (Waystones, mapas...), que mueve al jugador sin avisar.
// No se retrasa ni se toca el teletransporte: pasa como siempre y el efecto se pone DESPUÉS (así no puede fallar ni quedarse a medias)
@EventBusSubscriber(modid = ComfysCinematics.MODID)
public final class TeleportWatcher {
    // Los tipos (van en el mensaje)
    public static final int KIND_OTHER = 0;
    public static final int KIND_COMMAND = 1;
    public static final int KIND_PEARL = 2;
    public static final int KIND_CHORUS = 3;
    // Por debajo de esto no es un viaje (p. ej. "/tp ~ ~0.5 ~")
    private static final double MIN_DISTANCE = 2.5;
    // Un salto sin evento tiene que ser mayor que esto en un solo tick: nadie corre ni vuela tan rápido (ni con élitros y cohetes)
    private static final double JUMP_DISTANCE = 24.0;
    // Hasta dónde ven los demás el efecto (bloques)
    private static final double WITNESS_RANGE = 64.0;
    // Lo que vale el aviso de un evento: si en estos ticks no se movió, es que el teletransporte no llegó a pasar
    private static final int PENDING_TICKS = 4;

    // Dónde estaba cada jugador en su último tick (y cuántas veces lo había movido ya el servidor), y el aviso de un evento que aún no
    // se ha comprobado
    private record Spot(ResourceKey<Level> dimension, Vec3 pos, int serverMoves) {
    }

    private record Pending(int kind, int tick) {
    }

    private static final Map<UUID, Spot> LAST = new HashMap<>();
    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    // El contador de "te he movido yo" del servidor (ServerGamePacketListenerImpl.awaitingTeleport): sube cada vez que EL SERVIDOR
    // coloca al jugador en otro sitio. Es privado, así que se lee por reflexión
    private static Field serverMovesField;
    private static boolean serverMovesResolved;

    private TeleportWatcher() {
    }

    // Cuántas veces ha movido el servidor a este jugador (-1 si no se puede saber). Sirve para no confundir un teletransporte con un
    // salto que hizo el propio jugador: p. ej. al acabar la caída del cielo o una cinemática, su ordenador manda de golpe la posición
    // a la que llegó, y eso parece un salto enorme aunque nadie lo haya teletransportado
    private static int serverMoves(ServerPlayer player) {
        if (!serverMovesResolved) {
            serverMovesResolved = true;
            try {
                serverMovesField = ObfuscationReflectionHelper.findField(ServerGamePacketListenerImpl.class, "awaitingTeleport");
            } catch (RuntimeException e) {
                ComfysCinematics.LOGGER.warn("Could not read the server teleport counter: teleports from other mods are guessed by distance only", e);
            }
        }
        if (serverMovesField == null || player.connection == null) {
            return -1;
        }
        try {
            return serverMovesField.getInt(player.connection);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return -1;
        }
    }

    // Los eventos de teletransporte. Con prioridad LOWEST se escucha el último: si otro mod lo cancela, aquí ni llega
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onTeleport(EntityTeleportEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        int kind = KIND_OTHER;
        if (event instanceof EntityTeleportEvent.EnderPearl) {
            kind = KIND_PEARL;
        } else if (event instanceof EntityTeleportEvent.ChorusFruit) {
            kind = KIND_CHORUS;
        } else if (event instanceof EntityTeleportEvent.TeleportCommand || event instanceof EntityTeleportEvent.SpreadPlayersCommand) {
            kind = KIND_COMMAND;
        }
        PENDING.put(player.getUUID(), new Pending(kind, player.server.getTickCount()));
    }

    // Cada tick de cada jugador: ¿se movió de golpe desde el tick anterior?
    @SubscribeEvent
    static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        UUID id = player.getUUID();
        Spot before = LAST.get(id);
        Spot now = new Spot(player.level().dimension(), player.position(), serverMoves(player));
        LAST.put(id, now);
        Pending pending = PENDING.get(id);
        if (pending != null && player.server.getTickCount() - pending.tick() > PENDING_TICKS) {
            PENDING.remove(id);
            pending = null;
        }
        // (la caída del cielo de la primera vez también sube al jugador de golpe: esa ya es una cinemática)
        if (before == null || !Config.TELEPORT_DETECTION.get() || player.isSpectator() || !player.isAlive()
                || FirstFallServer.isFalling(player)) {
            return;
        }
        boolean otherWorld = before.dimension() != now.dimension();
        double distance = otherWorld ? Double.MAX_VALUE : before.pos().distanceTo(now.pos());
        int kind;
        if (pending != null && distance >= MIN_DISTANCE) {
            kind = pending.kind();
        } else if (pending == null && !otherWorld && distance >= JUMP_DISTANCE && !player.isFallFlying()
                && (now.serverMoves() < 0 || now.serverMoves() != before.serverMoves())) {
            // (solo si lo movió el servidor: si el salto lo hizo el propio jugador, no es un teletransporte)
            kind = KIND_OTHER;
        } else {
            // (un portal también cambia de dimensión, pero sin evento: ese tiene ya su propia animación)
            return;
        }
        PENDING.remove(id);
        announce(player, kind, before, now, otherWorld);
    }

    // Se lo cuenta a él (todo el efecto) y a los que estaban cerca de la salida o de la llegada (solo las hojas y la luz)
    private static void announce(ServerPlayer player, int kind, Spot from, Spot to, boolean otherWorld) {
        int own = TeleportPayload.SELF | TeleportPayload.ARRIVAL | (otherWorld ? TeleportPayload.OTHER_WORLD : TeleportPayload.DEPARTURE);
        PacketDistributor.sendToPlayer(player, new TeleportPayload(player.getId(), kind, own, from.pos(), to.pos()));
        for (ServerPlayer other : player.server.getPlayerList().getPlayers()) {
            if (other == player) {
                continue;
            }
            int parts = 0;
            if (other.level().dimension() == from.dimension() && other.position().distanceTo(from.pos()) <= WITNESS_RANGE) {
                parts |= TeleportPayload.DEPARTURE;
            }
            if (other.level().dimension() == to.dimension() && other.position().distanceTo(to.pos()) <= WITNESS_RANGE) {
                parts |= TeleportPayload.ARRIVAL;
            }
            if (otherWorld) {
                parts |= TeleportPayload.OTHER_WORLD;
            }
            if ((parts & (TeleportPayload.DEPARTURE | TeleportPayload.ARRIVAL)) != 0) {
                PacketDistributor.sendToPlayer(other, new TeleportPayload(player.getId(), kind, parts, from.pos(), to.pos()));
            }
        }
    }

    // Al reaparecer tras morir también "salta" al punto de reaparición: no es un teletransporte, se empieza de cero
    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        forget(event.getEntity().getUUID());
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        forget(event.getEntity().getUUID());
    }

    private static void forget(UUID id) {
        LAST.remove(id);
        PENDING.remove(id);
    }
}
