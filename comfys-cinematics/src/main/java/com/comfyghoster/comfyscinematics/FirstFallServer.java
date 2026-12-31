package com.comfyghoster.comfyscinematics;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// La caída del cielo de quien entra POR PRIMERA VEZ a un mundo (o servidor), en el servidor para que todos lo vean en tiempo real:
// al entrar por primera vez se le sube a lo más alto del mundo (por encima de las nubes) y se le hace invulnerable; su cliente
// ya sabe dónde aterrizará (StartFallPayload) y lleva la cinemática. El servidor difunde su pose a los demás, hace que grite
// (Comfy's Voice) mientras cae y le quita la invulnerabilidad cuando acaba. Quien ya jugó antes (o un mundo ya empezado) no la ve
@EventBusSubscriber(modid = ComfysCinematics.MODID)
public final class FirstFallServer {
    private static final String KEY = "comfyscinematics_first_fall";
    // Si la caída no acaba en este tiempo (se cayó la conexión...), se le devuelve la normalidad
    private static final int MAX_TICKS = 20 * 120;
    // Cada cuántos ticks vuelve a gritar mientras cae
    private static final int SCREAM_GAP_TICKS = 55;
    private static final int SCREAMS = 3;

    private static final class Fall {
        int mode;
        final int startTick;
        int nextScream = Integer.MAX_VALUE;
        int screams;

        Fall(int startTick) {
            this.startTick = startTick;
        }
    }

    private static final Map<UUID, Fall> FALLING = new HashMap<>();
    private static boolean voiceResolved;
    private static Method scream;

    private FirstFallServer() {
    }

    // Los que entraron por primera vez pero aún están creando su personaje (Comfy's Tales): su caída espera a que lo terminen
    private static final java.util.Set<UUID> WAITING = new java.util.HashSet<>();

    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !Config.FIRST_FALL.get()) {
            return;
        }
        CompoundTag data = player.getPersistentData();
        boolean already = data.getBoolean(KEY);
        long played = player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME));
        ServerLevel level = player.serverLevel();
        if (already || played >= 400L || level.dimension() != Level.OVERWORLD || player.isSpectator() || player.isDeadOrDying()) {
            // (se marca a todos la primera vez que los ve este mod: los que ya jugaban no la verán nunca)
            data.putBoolean(KEY, true);
            return;
        }
        // Primero se crea el personaje; la caída, después (la marca se pone al empezarla: si sale sin crearlo, la verá al volver)
        if (TalesCompat.needsCharacter(player)) {
            WAITING.add(player.getUUID());
            return;
        }
        startFall(player);
    }

    // Cada poco: los que esperaban y ya tienen personaje, a caer
    @SubscribeEvent
    static void onWaitingTick(PlayerTickEvent.Post event) {
        if (WAITING.isEmpty() || !(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 5 != 0
                || !WAITING.contains(player.getUUID())) {
            return;
        }
        if (!TalesCompat.needsCharacter(player)) {
            WAITING.remove(player.getUUID());
            if (player.level().dimension() == Level.OVERWORLD && !player.isSpectator() && !player.isDeadOrDying()) {
                startFall(player);
            }
        }
    }

    private static void startFall(ServerPlayer player) {
        player.getPersistentData().putBoolean(KEY, true);
        ServerLevel level = player.serverLevel();
        double top = level.getMaxBuildHeight() - 8;
        float yaw = player.getYRot();
        float pitch = player.getXRot();
        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();
        player.setInvulnerable(true);
        player.teleportTo(level, x, top, z, yaw, pitch);
        player.resetFallDistance();
        FALLING.put(player.getUUID(), new Fall(player.server.getTickCount()));
        PacketDistributor.sendToPlayer(player, new StartFallPayload(x, y, z, yaw, pitch));
    }

    // ¿Está en plena caída? (TeleportWatcher no debe tomar su subida al cielo por un teletransporte)
    static boolean isFalling(ServerPlayer player) {
        return FALLING.containsKey(player.getUUID());
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        WAITING.remove(event.getEntity().getUUID());
        if (event.getEntity() instanceof ServerPlayer player && FALLING.remove(player.getUUID()) != null) {
            player.setInvulnerable(false);
        }
    }

    // Quien empieza a ver a alguien que está cayendo (o tumbado, o levantándose) lo ve ya en esa pose
    @SubscribeEvent
    static void onTrack(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer watcher) {
            Fall fall = FALLING.get(target.getUUID());
            if (fall != null && fall.mode != 0) {
                PacketDistributor.sendToPlayer(watcher, new FallPosePayload(target.getId(), fall.mode));
            }
        }
    }

    @SubscribeEvent
    static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || FALLING.isEmpty()) {
            return;
        }
        Fall fall = FALLING.get(player.getUUID());
        if (fall == null) {
            return;
        }
        int now = player.server.getTickCount();
        if (now - fall.startTick > MAX_TICKS) {
            finish(player);
            return;
        }
        // Gritos mientras cae
        if (fall.mode == 1 && now >= fall.nextScream && fall.screams < SCREAMS) {
            fall.screams++;
            fall.nextScream = now + SCREAM_GAP_TICKS;
            scream(player);
        }
    }

    // El jugador cuenta en qué fase de la caída está
    static void onStage(ServerPlayer player, int mode) {
        Fall fall = FALLING.get(player.getUUID());
        if (fall == null) {
            return;
        }
        if (mode == 0) {
            finish(player);
            return;
        }
        if (mode == 1 && fall.mode != 1) {
            // Empieza a caer: el primer grito enseguida
            fall.nextScream = player.server.getTickCount() + 12;
        }
        fall.mode = mode;
        PacketDistributor.sendToPlayersTrackingEntity(player, new FallPosePayload(player.getId(), mode));
    }

    private static void finish(ServerPlayer player) {
        if (FALLING.remove(player.getUUID()) != null) {
            player.setInvulnerable(false);
            PacketDistributor.sendToPlayersTrackingEntity(player, new FallPosePayload(player.getId(), 0));
        }
    }

    // El grito, con la voz del jugador (Comfy's Voice, por reflexión: sin ella, no grita)
    private static void scream(ServerPlayer player) {
        if (!voiceResolved) {
            voiceResolved = true;
            if (ModList.get().isLoaded("comfysvoice")) {
                try {
                    scream = Class.forName("com.comfyghoster.comfysvoice.VoiceApi").getMethod("fallScream", ServerPlayer.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    ComfysCinematics.LOGGER.warn("Comfy's Voice is installed but fallScream was not found (old version?)", e);
                }
            }
        }
        if (scream != null) {
            try {
                scream.invoke(null, player);
            } catch (ReflectiveOperationException | RuntimeException e) {
                scream = null;
            }
        }
    }
}