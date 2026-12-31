package com.comfyghoster.comfysscarymonsters.horde;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.comfyghoster.comfysscarymonsters.ComfysScaryMonsters;
import com.comfyghoster.comfysscarymonsters.Config;
import com.comfyghoster.comfysscarymonsters.ModSounds;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// Grupos y hordas de zombis:
// 1) GRUPOS: cuando un zombi aparece de forma natural, a veces trae a otros 2-5 a su alrededor (se mueven por su cuenta)
// 2) HORDA DEL RUGIDO: a veces, el rugido de un zombi hace aparecer 3-6 zombis nuevos, fuera de la vista del jugador, a
//    14-28 bloques; contestan al rugido y van a por él (HordeHunt) aunque no lo vean
// 3) HORDA NOCTURNA: algunas noches, en un momento al azar, aparece una horda grande (8-15) a 40-56 bloques en una
//    dirección al azar; se anuncia con un rugido lejano y caza al jugador unos minutos
// Todo con las reglas de HordeSpawner (oscuridad, posición válida, sin Pacífico, doMobSpawning, tope de zombis cerca)
public final class HordeEvents {
    // Horda del rugido
    private static final double ROAR_MIN_DIST = 14.0;
    private static final double ROAR_MAX_DIST = 28.0;
    private static final int ROAR_HUNT_TICKS = 20 * 60;
    // Horda nocturna
    private static final double NIGHT_MIN_DIST = 40.0;
    private static final double NIGHT_MAX_DIST = 56.0;
    private static final double NIGHT_SPREAD = 5.0;
    private static final int NIGHT_HUNT_TICKS = 20 * 180;
    // Cuándo llega la horda nocturna: entre 3 y 8 minutos después de empezar la noche (o de que se decida)
    private static final int NIGHT_DELAY_MIN = 20 * 60 * 3;
    private static final int NIGHT_DELAY_MAX = 20 * 60 * 8;

    private static final RandomSource RANDOM = RandomSource.create();

    // Grupos pendientes: se hacen aparecer en el siguiente tick (no dentro del evento de aparición)
    private record PendingGroup(ServerLevel level, BlockPos pos, EntityType<?> type, int count) {
    }

    private static final List<PendingGroup> PENDING_GROUPS = new ArrayList<>();
    // Por jugador: cuándo puede volver a haber una horda del rugido, qué noche se decidió ya y cuándo llega la nocturna
    private static final Map<UUID, Long> ROAR_HORDE_READY = new HashMap<>();
    private static final Map<UUID, Long> NIGHT_DECIDED = new HashMap<>();
    private static final Map<UUID, Long> NIGHT_HORDE_AT = new HashMap<>();
    // Las noches en que la horda que viene es la GRAN horda (GreatHorde)
    private static final java.util.Set<UUID> NIGHT_HORDE_GREAT = new java.util.HashSet<>();

    private HordeEvents() {
    }

    // ---- 1) Grupos

    public static void onFinalizeSpawn(FinalizeSpawnEvent event) {
        // (si otro mod ha cancelado esta aparición, tampoco trae grupo)
        if (event.isSpawnCancelled() || event.getSpawnType() != MobSpawnType.NATURAL || !(event.getLevel().getLevel() instanceof ServerLevel level)) {
            return;
        }
        Mob mob = event.getEntity();
        if (!Config.isScaryZombie(mob.getType()) || RANDOM.nextDouble() >= Config.GROUP_CHANCE.get()) {
            return;
        }
        int min = Config.GROUP_MIN.get();
        int max = Math.max(min, Config.GROUP_MAX.get());
        PENDING_GROUPS.add(new PendingGroup(level, BlockPos.containing(event.getX(), event.getY(), event.getZ()), mob.getType(),
                min + RANDOM.nextInt(max - min + 1)));
    }

    private static void spawnPendingGroups() {
        if (PENDING_GROUPS.isEmpty()) {
            return;
        }
        List<PendingGroup> groups = new ArrayList<>(PENDING_GROUPS);
        PENDING_GROUPS.clear();
        for (PendingGroup group : groups) {
            ServerLevel level = group.level();
            Vec3 center = Vec3.atBottomCenterOf(group.pos());
            if (!HordeSpawner.allowed(level)) {
                continue;
            }
            int count = Math.min(group.count(), HordeSpawner.room(level, center));
            for (int i = 0; i < count; i++) {
                BlockPos spot = HordeSpawner.findSpot(level, group.type(), center, 1.5, 6.0, null, RANDOM);
                if (spot != null) {
                    HordeSpawner.spawn(level, group.type(), spot, RANDOM);
                }
            }
        }
    }

    // ---- 2) Horda del rugido (la llama RoarGoal cuando el zombi ruge)

    public static void onRoar(Mob roarer, ServerPlayer player) {
        if (!(roarer.level() instanceof ServerLevel level) || !HordeSpawner.allowed(level)
                || RANDOM.nextDouble() >= Config.ROAR_HORDE_CHANCE.get()) {
            return;
        }
        long now = level.getGameTime();
        Long ready = ROAR_HORDE_READY.get(player.getUUID());
        if (ready != null && now < ready) {
            return;
        }
        int min = Config.ROAR_HORDE_MIN.get();
        int max = Math.max(min, Config.ROAR_HORDE_MAX.get());
        int count = Math.min(min + RANDOM.nextInt(max - min + 1), HordeSpawner.room(level, player.position()));
        int spawned = 0;
        for (int i = 0; i < count; i++) {
            EntityType<?> type = HordeSpawner.pickType(level, player.blockPosition(), RANDOM);
            BlockPos spot = HordeSpawner.findSpot(level, type, player.position(), ROAR_MIN_DIST, ROAR_MAX_DIST, player, RANDOM);
            Mob mob = spot == null ? null : HordeSpawner.spawn(level, type, spot, RANDOM);
            if (mob != null) {
                // Más de la mitad contestan al rugido, cada uno a su ritmo
                HordeHunt.hunt(mob, player, ROAR_HUNT_TICKS, RANDOM.nextFloat() < 0.6F ? 10 + RANDOM.nextInt(40) : -1);
                spawned++;
            }
        }
        if (spawned > 0) {
            ROAR_HORDE_READY.put(player.getUUID(), now + Config.ROAR_HORDE_COOLDOWN_SECONDS.get() * 20L);
            ComfysScaryMonsters.LOGGER.debug("A roar summoned a horde of {} around {}", spawned, player.getName().getString());
        }
    }

    // ---- 3) Horda nocturna

    private static void tickNightHordes(ServerTickEvent.Post event) {
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            ServerLevel level = player.serverLevel();
            if (!level.dimensionType().hasSkyLight() || player.isCreative() || player.isSpectator()) {
                continue;
            }
            UUID id = player.getUUID();
            long now = level.getGameTime();
            if (!level.isNight()) {
                NIGHT_HORDE_AT.remove(id);
                continue;
            }
            // Una decisión por noche (la noche se cuenta por días del mundo)
            long night = level.getDayTime() / 24000L;
            Long decided = NIGHT_DECIDED.get(id);
            if (decided == null || decided != night) {
                NIGHT_DECIDED.put(id, night);
                NIGHT_HORDE_GREAT.remove(id);
                if (RANDOM.nextDouble() < Config.NIGHT_HORDE_CHANCE.get()) {
                    NIGHT_HORDE_AT.put(id, now + NIGHT_DELAY_MIN + RANDOM.nextInt(NIGHT_DELAY_MAX - NIGHT_DELAY_MIN));
                    // De vez en cuando, la de esta noche es la gran horda
                    if (GreatHorde.rollTonight(player, night)) {
                        NIGHT_HORDE_GREAT.add(id);
                    }
                }
            }
            Long at = NIGHT_HORDE_AT.get(id);
            if (at != null && now >= at) {
                NIGHT_HORDE_AT.remove(id);
                if (NIGHT_HORDE_GREAT.remove(id)) {
                    GreatHorde.start(level, player);
                } else {
                    nightHorde(level, player);
                }
            }
        }
    }

    // Para probar (/scarymonsters horde): una horda nocturna YA. Devuelve cuántos zombis aparecieron
    public static int forceNightHorde(ServerPlayer player) {
        return nightHorde(player.serverLevel(), player);
    }

    private static int nightHorde(ServerLevel level, ServerPlayer player) {
        if (!HordeSpawner.allowed(level)) {
            return 0;
        }
        EntityType<?> leaderType = HordeSpawner.pickType(level, player.blockPosition(), RANDOM);
        // Primero, dónde se reúne la horda (lejos, en una dirección al azar); luego cada zombi alrededor de ese punto
        BlockPos camp = HordeSpawner.findSpot(level, leaderType, player.position(), NIGHT_MIN_DIST, NIGHT_MAX_DIST, null, RANDOM);
        if (camp == null) {
            return 0;
        }
        Vec3 campCenter = Vec3.atBottomCenterOf(camp);
        int min = Config.NIGHT_HORDE_MIN.get();
        int max = Math.max(min, Config.NIGHT_HORDE_MAX.get());
        int count = Math.min(min + RANDOM.nextInt(max - min + 1), HordeSpawner.room(level, campCenter));
        int spawned = 0;
        for (int i = 0; i < count; i++) {
            EntityType<?> type = HordeSpawner.pickType(level, camp, RANDOM);
            BlockPos spot = i == 0 ? camp : HordeSpawner.findSpot(level, type, campCenter, 0.0, NIGHT_SPREAD, null, RANDOM);
            Mob mob = spot == null ? null : HordeSpawner.spawn(level, i == 0 ? leaderType : type, spot, RANDOM);
            if (mob != null) {
                HordeHunt.hunt(mob, player, NIGHT_HUNT_TICKS, RANDOM.nextFloat() < 0.3F ? 40 + RANDOM.nextInt(100) : -1);
                spawned++;
            }
        }
        if (spawned > 0) {
            // El rugido de la horda, a lo lejos (se oye a mucha distancia)
            level.playSound(null, campCenter.x, campCenter.y + 1.0, campCenter.z, ModSounds.ZOMBIE_ROAR.get(), SoundSource.HOSTILE,
                    6.0F, 0.75F);
            ComfysScaryMonsters.LOGGER.debug("A night horde of {} appeared near {}", spawned, player.getName().getString());
        }
        return spawned;
    }

    // ---- Tick y limpieza

    public static void onServerTick(ServerTickEvent.Post event) {
        spawnPendingGroups();
        if (event.getServer().getTickCount() % 20 == 0) {
            tickNightHordes(event);
            GreatHorde.tick(event.getServer());
        }
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        ROAR_HORDE_READY.remove(id);
        NIGHT_DECIDED.remove(id);
        NIGHT_HORDE_AT.remove(id);
        NIGHT_HORDE_GREAT.remove(id);
    }

    // Al cerrar el mundo
    public static void clear() {
        PENDING_GROUPS.clear();
        ROAR_HORDE_READY.clear();
        NIGHT_DECIDED.clear();
        NIGHT_HORDE_AT.clear();
        NIGHT_HORDE_GREAT.clear();
        GreatHorde.clear();
        HordeHunt.clear();
    }
}
