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

// La caída del cielo de quien entra POR PRIMERA VEZ a un mundo (o servidor), en el servidor para que todos lo vean en tiempo real:
// al entrar por primera vez se le sube a lo más alto del mundo (por encima de las nubes) y se le hace invulnerable; su cliente
// ya sabe dónde aterrizará (StartFallPayload) y lleva la cinemática. El servidor difunde su pose a los demás, hace que grite
// (Comfy's Voice) mientras cae y le quita la invulnerabilidad cuando acaba. Quien ya jugó antes (o un mundo ya empezado) no la ve
@EventBusSubscriber(modid = ComfysCinematics.MODID)
public final class FirstFallServer {
    private static final String KEY = "comfyscinematics_first_fall";
    private static final String KEY_ACTIVE = "comfyscinematics_falling";
    // Dónde estaba en el suelo antes de subirlo
    private static final String KEY_X = "comfyscinematics_fall_x";
    private static final String KEY_Y = "comfyscinematics_fall_y";
    private static final String KEY_Z = "comfyscinematics_fall_z";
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
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        CompoundTag data = player.getPersistentData();
        if (data.getBoolean(KEY_ACTIVE)) {
            // (el servidor se cerró de golpe en plena caída)
            protect(player, false);
            player.teleportTo(data.getDouble(KEY_X), data.getDouble(KEY_Y), data.getDouble(KEY_Z));
            player.resetFallDistance();
        }
        // (sin el mod en su juego no hay cinemática: no se le sube al cielo)
        if (!Config.FIRST_FALL.get() || !player.connection.hasChannel(StartFallPayload.TYPE)) {
            return;
        }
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

    // Mientras cae (y espera arriba a que cargue su terreno): ni recibe daño ni tiene gravedad. Lo segundo, porque el servidor expulsa a
    // quien lleva 4 segundos en el aire creyendo que vuela con trampas. Se apunta en sus datos por si el servidor se cierra de golpe a
    // media caída: al volver a entrar se le quita
    private static void protect(ServerPlayer player, boolean on) {
        player.setInvulnerable(on);
        player.setNoGravity(on);
        player.getPersistentData().putBoolean(KEY_ACTIVE, on);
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
        CompoundTag data = player.getPersistentData();
        data.putDouble(KEY_X, x);
        data.putDouble(KEY_Y, y);
        data.putDouble(KEY_Z, z);
        protect(player, true);
        player.teleportTo(level, x, top, z, yaw, pitch);
        player.resetFallDistance();
        FALLING.put(player.getUUID(), new Fall(player.server.getTickCount()));
        FirstFallNetwork.send(player, new StartFallPayload(x, y, z, yaw, pitch));
    }

    // ¿Está en plena caída? (TeleportWatcher no debe tomar su subida al cielo por un teletransporte)
    static boolean isFalling(ServerPlayer player) {
        return FALLING.containsKey(player.getUUID());
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        WAITING.remove(event.getEntity().getUUID());
        if (event.getEntity() instanceof ServerPlayer player && FALLING.remove(player.getUUID()) != null) {
            protect(player, false);
            // Sale en plena caída: se le guarda en el suelo (si no, al volver caería de verdad desde el cielo). Este aviso llega antes de que
            // Minecraft guarde al jugador
            CompoundTag data = player.getPersistentData();
            player.setPos(data.getDouble(KEY_X), data.getDouble(KEY_Y), data.getDouble(KEY_Z));
            player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            player.resetFallDistance();
        }
    }

    // Quien empieza a ver a alguien que está cayendo (o tumbado, o levantándose) lo ve ya en esa pose
    @SubscribeEvent
    static void onTrack(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer watcher) {
            Fall fall = FALLING.get(target.getUUID());
            if (fall != null && fall.mode != 0) {
                FirstFallNetwork.send(watcher, new FallPosePayload(target.getId(), fall.mode));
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
        // Lo que hace su personaje en otra cinemática (entrar, reaparecer, despertar, llegar): solo se cuenta a los demás
        if (mode >= 4) {
            if (mode <= 7) {
                FirstFallNetwork.sendToOthers(player, new FallPosePayload(player.getId(), mode));
            }
            return;
        }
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
        if (mode >= 2) {
            // Ya está en el suelo: vuelve a pesar
            player.setNoGravity(false);
        }
        fall.mode = mode;
        FirstFallNetwork.sendToOthers(player, new FallPosePayload(player.getId(), mode));
    }

    private static void finish(ServerPlayer player) {
        if (FALLING.remove(player.getUUID()) != null) {
            protect(player, false);
            FirstFallNetwork.sendToOthers(player, new FallPosePayload(player.getId(), 0));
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