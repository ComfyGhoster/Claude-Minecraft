package com.comfyghoster.comfysscarymonsters.door;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import com.comfyghoster.comfysscarymonsters.Config;
import com.comfyghoster.comfysscarymonsters.ModSounds;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// Llamar a la puerta para asustarte. Cada 10 s, de noche, por cada jugador que está DENTRO de algún sitio (sin cielo encima)
// con una puerta de madera cerrada cerca, hay una pequeña probabilidad (y como mucho una vez cada ~knockCooldownNights
// noches) de que:
// - un zombi cercano que no persigue a nadie vaya hasta el lado de FUERA de esa puerta y llame (KnockGoal), o
// - si no hay ningún zombi, una llamada fantasma: suenan los golpes... y al abrir no hay nadie
public final class KnockDirector {
    private static final int CHECK_INTERVAL = 200;
    // Probabilidad en cada comprobación (cada 10 s): ~8 % → de media algo más de 2 minutos de noche hasta que pasa
    private static final float CHANCE_PER_CHECK = 0.08F;
    private static final int DOOR_SEARCH_RADIUS = 10;
    private static final int DOOR_SEARCH_HEIGHT = 3;
    private static final double ZOMBIE_SEARCH_RADIUS = 48.0;
    // Probabilidad de que la llamada fantasma repita una segunda tanda
    private static final float SECOND_ROUND_CHANCE = 0.4F;
    // Separación entre golpes de una tanda y entre tandas (ticks)
    static final int KNOCK_GAP = 8;
    private static final int ROUND_GAP = 90;

    // Una puerta elegida: su mitad de abajo y el bloque de fuera, delante de ella
    // siegePlayer/siegeUntil: si el zombi va por haberte visto entrar a la casa (HouseWatch) en vez de por una llamada
    // nocturna: el jugador al que perseguía y hasta cuándo (tiempo de juego) se acuerda de la puerta. Si no, null y 0
    record Door(BlockPos pos, BlockPos outside, UUID siegePlayer, long siegeUntil) {
        Door(BlockPos pos, BlockPos outside) {
            this(pos, outside, null, 0L);
        }

        boolean isSiege() {
            return siegePlayer != null;
        }
    }

    // Órdenes para los zombis: "ve a llamar a esta puerta"
    private static final Map<Mob, Door> ORDERS = new WeakHashMap<>();
    // Cuándo puede volver a tocarle una llamada a cada jugador
    private static final Map<UUID, Long> NEXT_KNOCK = new HashMap<>();
    // Golpes fantasma pendientes de sonar
    private record PendingKnock(ServerLevel level, BlockPos pos, int atTick) {
    }

    private static final List<PendingKnock> PENDING = new ArrayList<>();
    private static final RandomSource RANDOM = RandomSource.create();

    private KnockDirector() {
    }

    // Al cerrar el mundo
    public static void clear() {
        ORDERS.clear();
        NEXT_KNOCK.clear();
        PENDING.clear();
    }

    static Door orderOf(Mob mob) {
        return ORDERS.get(mob);
    }

    static void clearOrder(Mob mob) {
        ORDERS.remove(mob);
    }

    // Orden para un zombi que te ha visto entrar a una casa: ir a esa puerta, llamar y aporrearla (lo hace KnockGoal).
    // Si ya tiene otra orden de puerta, la nueva la sustituye
    static void orderSiege(Mob mob, Door door) {
        ORDERS.put(mob, door);
    }

    // Suena un golpe en la puerta (lo usan el zombi que llama y las llamadas fantasma)
    static void knockSound(ServerLevel level, BlockPos door) {
        level.playSound(null, door.getX() + 0.5, door.getY() + 1.0, door.getZ() + 0.5, ModSounds.DOOR_KNOCK.get(), SoundSource.BLOCKS,
                1.2F, 0.9F + RANDOM.nextFloat() * 0.15F);
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        int tick = event.getServer().getTickCount();
        playPending(tick);
        if (tick % CHECK_INTERVAL != 0 || !Config.DOOR_KNOCKING.get()) {
            return;
        }
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            tryKnock(player, tick);
        }
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        NEXT_KNOCK.remove(event.getEntity().getUUID());
    }

    // Para probar (/scarymonsters knock): una llamada YA en la puerta más cercana, sin esperar a la noche ni al azar.
    // Devuelve: 2 = va un zombi, 1 = llamada fantasma, 0 = no hay puerta de madera cerrada cerca
    public static int forceKnock(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Door door = findDoor(level, player);
        if (door == null) {
            return 0;
        }
        Mob zombie = findZombie(level, door);
        if (zombie != null) {
            ORDERS.put(zombie, door);
            return 2;
        }
        phantomKnock(level, door.pos(), player.server.getTickCount());
        return 1;
    }

    private static void tryKnock(ServerPlayer player, int tick) {
        ServerLevel level = player.serverLevel();
        if (!level.dimensionType().hasSkyLight() || !level.isNight() || player.isCreative() || player.isSpectator()
                || player.isSleeping() || !player.isAlive()) {
            return;
        }
        long now = level.getGameTime();
        Long next = NEXT_KNOCK.get(player.getUUID());
        if (next != null && now < next) {
            return;
        }
        // Tiene que estar dentro de algún sitio (sin cielo encima)
        if (RANDOM.nextFloat() >= CHANCE_PER_CHECK || level.canSeeSky(player.blockPosition().above())) {
            return;
        }
        Door door = findDoor(level, player);
        if (door == null) {
            return;
        }
        // Entre el 60 % y el 100 % del tiempo de espera configurado, para que no sea predecible
        double nights = Config.KNOCK_COOLDOWN_NIGHTS.get() * (0.6 + RANDOM.nextDouble() * 0.4);
        NEXT_KNOCK.put(player.getUUID(), now + (long) (nights * 24000.0));
        Mob zombie = findZombie(level, door);
        if (zombie != null) {
            ORDERS.put(zombie, door);
        } else if (Config.PHANTOM_KNOCKS.get()) {
            phantomKnock(level, door.pos(), tick);
        }
    }

    // La puerta de madera cerrada más cercana al jugador cuyo lado de fuera se pueda saber
    private static Door findDoor(ServerLevel level, ServerPlayer player) {
        BlockPos center = player.blockPosition();
        Door best = null;
        double bestDist = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-DOOR_SEARCH_RADIUS, -DOOR_SEARCH_HEIGHT, -DOOR_SEARCH_RADIUS),
                center.offset(DOOR_SEARCH_RADIUS, DOOR_SEARCH_HEIGHT, DOOR_SEARCH_RADIUS))) {
            BlockState state = level.getBlockState(pos);
            if (!DoorBlock.isWoodenDoor(state) || state.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER || state.getValue(DoorBlock.OPEN)) {
                continue;
            }
            double dist = pos.distSqr(center);
            if (dist >= bestDist) {
                continue;
            }
            BlockPos outside = outsideOf(level, pos.immutable(), state, center);
            if (outside != null) {
                best = new Door(pos.immutable(), outside);
                bestDist = dist;
            }
        }
        return best;
    }

    // De los dos lados de la puerta, el de fuera: el que ve el cielo (si los dos o ninguno lo ven, el más lejano del jugador)
    static BlockPos outsideOf(ServerLevel level, BlockPos door, BlockState state, BlockPos player) {
        Direction facing = state.getValue(DoorBlock.FACING);
        BlockPos a = door.relative(facing);
        BlockPos b = door.relative(facing.getOpposite());
        boolean skyA = level.canSeeSky(a);
        boolean skyB = level.canSeeSky(b);
        if (skyA != skyB) {
            return skyA ? a : b;
        }
        return a.distSqr(player) > b.distSqr(player) ? a : b;
    }

    // El zombi más cercano a la puerta que no esté ocupado (persiguiendo, montado, gateando, con otra orden...)
    private static Mob findZombie(ServerLevel level, Door door) {
        AABB area = new AABB(door.outside()).inflate(ZOMBIE_SEARCH_RADIUS);
        Mob best = null;
        double bestDist = Double.MAX_VALUE;
        for (Mob mob : level.getEntitiesOfClass(Mob.class, area, m -> m.isAlive() && Config.isScaryZombie(m.getType())
                && m.getTarget() == null && !m.isPassenger() && m.getPose() != Pose.SWIMMING && !ORDERS.containsKey(m))) {
            double dist = mob.distanceToSqr(door.outside().getX() + 0.5, door.outside().getY(), door.outside().getZ() + 0.5);
            if (dist < bestDist) {
                best = mob;
                bestDist = dist;
            }
        }
        return best;
    }

    // Golpes sin nadie detrás: una tanda de 3 y, a veces, otra un poco después
    private static void phantomKnock(ServerLevel level, BlockPos door, int tick) {
        int start = tick + 20;
        for (int i = 0; i < 3; i++) {
            PENDING.add(new PendingKnock(level, door, start + i * KNOCK_GAP));
        }
        if (RANDOM.nextFloat() < SECOND_ROUND_CHANCE) {
            for (int i = 0; i < 3; i++) {
                PENDING.add(new PendingKnock(level, door, start + ROUND_GAP + i * KNOCK_GAP));
            }
        }
    }

    private static void playPending(int tick) {
        Iterator<PendingKnock> it = PENDING.iterator();
        while (it.hasNext()) {
            PendingKnock knock = it.next();
            if (tick >= knock.atTick()) {
                it.remove();
                // (isLoaded: mirar un bloque de una zona descargada obligaría a cargarla de golpe)
                if (knock.level().isLoaded(knock.pos()) && DoorBlock.isWoodenDoor(knock.level().getBlockState(knock.pos()))) {
                    knockSound(knock.level(), knock.pos());
                }
            }
        }
    }
}
