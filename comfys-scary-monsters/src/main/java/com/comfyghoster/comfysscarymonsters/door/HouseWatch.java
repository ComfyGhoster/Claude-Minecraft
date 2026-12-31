package com.comfyghoster.comfysscarymonsters.door;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import com.comfyghoster.comfysscarymonsters.Config;
import com.comfyghoster.comfysscarymonsters.stealth.Stealth;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// "Te vieron entrar": si un zombi te ve pasar de estar a la intemperie a estar bajo techo por una puerta de madera, se acuerda
// de esa puerta y va hasta ella él solo, aunque no te estuviera persiguiendo. Allí hace lo que ya hacen los zombis con las
// puertas: llama (toc, toc, toc) y luego la aporrea hasta romperla o hasta que se olvide (houseChaseSeconds). Si la puerta cae o
// la abres, va a por ti. Todo eso lo hace KnockGoal (esta clase solo da la orden con KnockDirector.orderSiege).
//
// Cómo se detecta (cada medio segundo, por jugador):
// - Mientras estás FUERA (ves el cielo) se apuntan los zombis que te están viendo (hasta houseChaseRadius bloques, con línea de
//   visión) y que no persiguen a nadie: son los "testigos". También dónde estás.
// - En cuanto pasas a estar DENTRO (no ves el cielo) y hay una puerta de madera pegada a ti por la que acabas de venir desde
//   fuera, los testigos de los últimos 4 segundos reciben la orden. Los que ya te persiguen no hace falta: ya aporrean puertas
public final class HouseWatch {
    private static final int CHECK_INTERVAL = 10;
    // Un testigo vale solo si te vio hace menos de esto (ticks)
    private static final int WITNESS_TICKS = 80;
    // Puerta buscada alrededor de ti al entrar, y lo lejos que pudo estar el jugador (fuera) de ella un momento antes
    private static final int DOOR_RADIUS = 4;
    private static final double OUTSIDE_TO_DOOR = 8.0;
    // Como mucho tantos zombis acuden a la vez
    private static final int MAX_ZOMBIES = 6;

    // Estado por jugador
    private static final class State {
        boolean wasOutside;
        BlockPos lastOutside = BlockPos.ZERO;
        long lastOutsideTime = Long.MIN_VALUE;
        // Testigo → tick en que te vio por última vez estando tú fuera. WeakHashMap: si el zombi desaparece, se borra solo
        final Map<Mob, Long> witnesses = new WeakHashMap<>();
    }

    private static final Map<UUID, State> STATES = new HashMap<>();

    private HouseWatch() {
    }

    // Al cerrar el mundo
    public static void clear() {
        STATES.clear();
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        if (!Config.HOUSE_CHASE.get() || event.getServer().getTickCount() % CHECK_INTERVAL != 0) {
            return;
        }
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            check(player);
        }
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        STATES.remove(event.getEntity().getUUID());
    }

    private static void check(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        if (!level.dimensionType().hasSkyLight() || !player.isAlive() || player.isCreative() || player.isSpectator()) {
            STATES.remove(player.getUUID());
            return;
        }
        State state = STATES.computeIfAbsent(player.getUUID(), id -> new State());
        long now = level.getGameTime();
        boolean outside = level.canSeeSky(player.blockPosition().above());
        if (outside) {
            state.wasOutside = true;
            state.lastOutside = player.blockPosition();
            state.lastOutsideTime = now;
            noteWitnesses(state, level, player, now);
            return;
        }
        // Dentro. Solo importa el momento de entrar: venías de fuera hace nada
        if (!state.wasOutside) {
            return;
        }
        state.wasOutside = false;
        if (now - state.lastOutsideTime > CHECK_INTERVAL * 3L) {
            return; // llevabas rato dentro (una cueva, un túnel...), no acabas de entrar
        }
        KnockDirector.Door door = findEntryDoor(level, player, state.lastOutside);
        if (door == null) {
            return;
        }
        int sent = 0;
        long until = now + Config.HOUSE_CHASE_SECONDS.get() * 20L;
        for (Map.Entry<Mob, Long> witness : state.witnesses.entrySet()) {
            Mob mob = witness.getKey();
            if (mob == null || !mob.isAlive() || now - witness.getValue() > WITNESS_TICKS || mob.level() != level
                    || mob.getTarget() != null || mob.isPassenger() || mob.getPose() == Pose.SWIMMING) {
                continue;
            }
            KnockDirector.orderSiege(mob, new KnockDirector.Door(door.pos(), door.outside(), player.getUUID(), until));
            if (++sent >= MAX_ZOMBIES) {
                break;
            }
        }
        state.witnesses.clear();
    }

    // Apunta los zombis que te ven ahora mismo (estando tú a la intemperie)
    private static void noteWitnesses(State state, ServerLevel level, ServerPlayer player, long now) {
        double radius = Config.HOUSE_CHASE_RADIUS.get();
        AABB area = player.getBoundingBox().inflate(radius);
        for (Mob mob : level.getEntitiesOfClass(Mob.class, area, m -> m.isAlive() && Config.isScaryZombie(m.getType())
                && m.getTarget() == null && !m.isPassenger() && m.distanceToSqr(player) <= radius * radius)) {
            // (con el sigilo, solo si de verdad te ve: dentro de su cono y sin que estés escondido)
            if (Stealth.canSee(mob, player)) {
                state.witnesses.put(mob, now);
            }
        }
    }

    // Para las pruebas: ¿tiene orden de ir a una puerta?
    public static boolean hasDoorOrder(Mob mob) {
        return KnockDirector.orderOf(mob) != null;
    }

    // Para la búsqueda del sigilo (Stealth): un zombi que te buscaba llegó a donde te vio por última vez, junto a una casa en la que estás
    // dentro. Si hay una puerta de madera cerca de él, va a ella: llamar y aporrearla (KnockGoal). Devuelve si dio la orden
    public static boolean siegeNearDoor(Mob mob, ServerPlayer player, BlockPos around) {
        ServerLevel level = player.serverLevel();
        if (mob.level() != level || level.canSeeSky(player.blockPosition().above())) {
            return false;
        }
        BlockPos inside = player.blockPosition();
        KnockDirector.Door best = null;
        double bestDist = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(around.offset(-3, -1, -3), around.offset(3, 2, 3))) {
            BlockState state = level.getBlockState(pos);
            if (!DoorBlock.isWoodenDoor(state) || state.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER) {
                continue;
            }
            double dist = pos.distSqr(around);
            if (dist >= bestDist) {
                continue;
            }
            BlockPos outside = KnockDirector.outsideOf(level, pos.immutable(), state, inside);
            if (outside != null) {
                best = new KnockDirector.Door(pos.immutable(), outside);
                bestDist = dist;
            }
        }
        if (best == null) {
            return false;
        }
        long until = level.getGameTime() + Config.HOUSE_CHASE_SECONDS.get() * 20L;
        KnockDirector.orderSiege(mob, new KnockDirector.Door(best.pos(), best.outside(), player.getUUID(), until));
        return true;
    }

    // La puerta de madera (su mitad de abajo) más cercana a ti por la que acabas de pasar: cerca de ti ahora y cuyo lado de fuera
    // está cerca de donde estabas hace un momento. Puede estar abierta (la acabas de cruzar) o cerrada (ya la cerraste)
    private static KnockDirector.Door findEntryDoor(ServerLevel level, ServerPlayer player, BlockPos outsideSpot) {
        BlockPos center = player.blockPosition();
        KnockDirector.Door best = null;
        double bestDist = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-DOOR_RADIUS, -1, -DOOR_RADIUS), center.offset(DOOR_RADIUS, 2, DOOR_RADIUS))) {
            BlockState state = level.getBlockState(pos);
            if (!DoorBlock.isWoodenDoor(state) || state.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER) {
                continue;
            }
            double dist = pos.distSqr(center);
            if (dist >= bestDist) {
                continue;
            }
            BlockPos outside = KnockDirector.outsideOf(level, pos.immutable(), state, center);
            if (outside != null && outside.distSqr(outsideSpot) <= OUTSIDE_TO_DOOR * OUTSIDE_TO_DOOR) {
                best = new KnockDirector.Door(pos.immutable(), outside);
                bestDist = dist;
            }
        }
        return best;
    }
}
