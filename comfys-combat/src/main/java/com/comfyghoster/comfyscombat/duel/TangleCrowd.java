package com.comfyghoster.comfyscombat.duel;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.comfyghoster.comfyscombat.BladeLock;
import com.comfyghoster.comfyscombat.ComfysCombat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// EL RESPETO DEL DUELO: mientras estás en uno, los demás no se te tiran encima. Vale para los tres tipos de duelo:
//  - 1 VS 1: el intercambio de golpes con un zombi, a clics (Duel)
//  - ESPADA VS ESPADA: las hojas trabadas, a clics (BladeLock, la traba normal)
//  - CONFRONTAMIENTO: el de la cámara de perfil, alternando A y D (BladeLock, el evento)
// Si hay otro jugador cerca, van a por él;
// si no, se reparten en un CÍRCULO alrededor (cada uno en su hueco, moviéndose despacio) esperando a que acabe el duelo
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class TangleCrowd {
    // Hasta dónde se fija en los demás enemigos y a qué distancia busca a otro jugador
    private static final double AREA = 16.0;
    private static final double OTHER_PLAYER = 24.0;

    // Los enemigos que están esperando: su IA de moverse/atacar queda en pausa hasta este tick del mundo
    private record Wait(long until, Vec3 spot, ServerPlayer player, double ring) {
    }

    private static final Map<Mob, Wait> HELD = new WeakHashMap<>();
    // El último tick en que se colocó a los demás de cada jugador
    private static final Map<ServerPlayer, Integer> LAST = new WeakHashMap<>();

    private TangleCrowd() {
    }

    static void clear() {
        HELD.clear();
        LAST.clear();
    }

    // ¿Está el jugador en alguno de los tres duelos?
    public static boolean inDuel(LivingEntity entity) {
        return entity instanceof ServerPlayer && (Duel.playerInTangle(entity) || BladeLock.involved(entity));
    }

    // ¿Lleva una criatura enemiga subida encima? (el zombi que se trepa a la cabeza: Comfy's Scary Monsters)
    public static boolean ridden(LivingEntity entity) {
        for (Entity passenger : entity.getPassengers()) {
            if (passenger instanceof Enemy) {
                return true;
            }
        }
        return false;
    }

    // ¿Puede empezar un duelo ahora? Los tres son distintos y nunca coinciden, ni empiezan con un zombi encima
    public static boolean canStartDuel(LivingEntity entity) {
        return !Duel.isTangled(entity) && !BladeLock.involved(entity) && !ridden(entity);
    }

    // El círculo del 1 vs 1 (en los de espadas es más ancho: la cámara de perfil se pone a 4,6 bloques y no deben taparla)
    static final double TANGLE_RING = 4.2;
    public static final double BLADE_RING = 6.2;

    // Lo llama el duelo cada tick (ringBase: a qué distancia esperan los demás)
    public static void tick(ServerPlayer player, LivingEntity duelist, int now, double ringBase) {
        // (al empezar, enseguida; luego cada 5 ticks)
        Integer last = LAST.get(player);
        if (last != null && now - last >= 0 && now - last < 5) {
            return;
        }
        LAST.put(player, now);
        List<Mob> others = player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(AREA),
                mob -> mob != duelist && mob.isAlive() && !Duel.inTangle(mob) && !BladeLock.involved(mob)
                        && (mob.getTarget() == player || mob instanceof Enemy && mob.distanceToSqr(player) < 64.0));
        if (others.isEmpty()) {
            return;
        }
        // Un hueco del círculo para cada uno, empezando por donde ya está (así no se cruzan) y girando poco a poco
        double base = Math.atan2(duelist.getZ() - player.getZ(), duelist.getX() - player.getX());
        others.sort((a, b) -> Double.compare(angleFrom(player, a, base), angleFrom(player, b, base)));
        int n = others.size();
        double spin = now * 0.004;
        for (int i = 0; i < n; i++) {
            Mob mob = others.get(i);
            // ¿Otro jugador libre cerca? Va a por él
            ServerPlayer other = otherPlayer(player, mob);
            if (other != null) {
                mob.setTarget(other);
                continue;
            }
            // Si no, a rodear: huecos repartidos alrededor, dejando libre el lado del duelo
            double angle = base + spin + (i + 1) * (Math.PI * 2.0 / (n + 1));
            double ring = ringBase + (i % 2) * 0.9 + mob.getBbWidth() * 0.5;
            // Se va al hueco RODEANDO por fuera, poco a poco: en línea recta cruzaban por el centro y se amontonaban encima del duelo
            double own = Math.atan2(mob.getZ() - player.getZ(), mob.getX() - player.getX());
            double turn = Math.IEEEremainder(angle - own, Math.PI * 2.0);
            double far = Math.hypot(mob.getX() - player.getX(), mob.getZ() - player.getZ());
            // (estando demasiado cerca, primero hacia fuera, sin girar)
            double most = far < ring * 0.7 ? 0.0 : Math.toRadians(35.0);
            angle = own + Math.max(-most, Math.min(most, turn));
            Vec3 spot = new Vec3(player.getX() + Math.cos(angle) * ring, player.getY(), player.getZ() + Math.sin(angle) * ring);
            if (mob instanceof Zombie zombie && Duel.hasState(zombie)) {
                // Los duelistas ya saben rodear: se les pone en ese papel
                Duel.State st = Duel.state(zombie);
                st.role = Tactics.CIRCLE;
                st.roleUntil = now + 30;
                st.ring = ring;
                if (st.mode == Duel.STRIKE || st.mode == Duel.POUNCE) {
                    st.mode = Duel.IDLE;
                }
            }
            // Su IA de ir a atacar (andar hacia ti, tensar el arco, hincharse el creeper...) queda en pausa mientras espera
            mob.goalSelector.disableControlFlag(Goal.Flag.MOVE);
            boolean fresh = HELD.put(mob, new Wait(mob.level().getGameTime() + 12, spot, player, ring)) == null;
            if (fresh) {
                leapBack(player, mob, ring);
            }
            if (mob.distanceToSqr(spot) > 1.2) {
                mob.getNavigation().moveTo(spot.x, spot.y, spot.z, 1.0);
            } else {
                mob.getNavigation().stop();
            }
            mob.getLookControl().setLookAt(player, 30.0f, 30.0f);
        }
    }

    // Al empezar el duelo, los que están encima dan un salto atrás para dejar sitio (andando no les daba tiempo en los duelos cortos)
    private static void leapBack(ServerPlayer player, Mob mob, double ring) {
        Vec3 away = new Vec3(mob.getX() - player.getX(), 0.0, mob.getZ() - player.getZ());
        double missing = ring - away.length();
        if (missing < 0.8 || !mob.onGround() || mob.isPassenger()) {
            return;
        }
        away = away.lengthSqr() < 1.0E-4 ? player.getLookAngle().multiply(-1.0, 0.0, -1.0) : away;
        double speed = Math.min(0.75, 0.15 + missing * 0.14);
        away = away.normalize().scale(speed);
        mob.setDeltaMovement(away.x, 0.3, away.z);
        mob.hurtMarked = true;
    }

    // Al acabar el duelo (o al dejar de esperar) vuelven a su IA normal
    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        if (HELD.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<Mob, Wait>> it = HELD.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Mob, Wait> e = it.next();
            Mob mob = e.getKey();
            if (!mob.isAlive() || mob.level().getGameTime() >= e.getValue().until) {
                mob.goalSelector.enableControlFlag(Goal.Flag.MOVE);
                it.remove();
                continue;
            }
            // Cada tick: Minecraft vuelve a encender la IA de moverse cada 5 ticks y, en los duelos largos, se acercaban otra vez
            mob.goalSelector.disableControlFlag(Goal.Flag.MOVE);
            // Y si aun así se mete dentro del círculo, se le aparta con suavidad
            Vec3 out = new Vec3(mob.getX() - e.getValue().player.getX(), 0.0, mob.getZ() - e.getValue().player.getZ());
            if (mob.onGround() && out.length() < e.getValue().ring * 0.6 && out.lengthSqr() > 1.0E-4) {
                Vec3 m = mob.getDeltaMovement();
                Vec3 push = out.normalize().scale(0.22);
                mob.setDeltaMovement(push.x, m.y, push.z);
            }
            // (los piglins y otros piensan con "memorias": se les dice que su sitio es el del círculo)
            var brain = mob.getBrain();
            var walk = net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET;
            if (brain.checkMemory(walk, net.minecraft.world.entity.ai.memory.MemoryStatus.REGISTERED)) {
                brain.setMemory(walk, new net.minecraft.world.entity.ai.memory.WalkTarget(e.getValue().spot, 1.0f, 0));
            }
        }
    }

    private static double angleFrom(ServerPlayer player, Mob mob, double base) {
        double a = Math.atan2(mob.getZ() - player.getZ(), mob.getX() - player.getX()) - base;
        while (a < 0.0) {
            a += Math.PI * 2.0;
        }
        return a % (Math.PI * 2.0);
    }

    // El jugador más cercano al enemigo que no esté ya en un 1 contra 1 (ni en creativo/espectador)
    private static ServerPlayer otherPlayer(ServerPlayer busy, Mob mob) {
        ServerPlayer best = null;
        double bestDist = OTHER_PLAYER * OTHER_PLAYER;
        for (ServerPlayer p : busy.serverLevel().players()) {
            if (p == busy || !p.isAlive() || p.isCreative() || p.isSpectator() || inDuel(p)) {
                continue;
            }
            double d = p.distanceToSqr(mob);
            if (d < bestDist) {
                bestDist = d;
                best = p;
            }
        }
        return best;
    }

    // Mientras dura el duelo, solo el rival te puede hacer daño: los demás (y sus flechas) lo respetan
    @SubscribeEvent
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !inDuel(player)) {
            return;
        }
        Entity attacker = event.getSource().getEntity();
        if (attacker instanceof Mob mob && (mob instanceof Enemy || mob.getTarget() == player) && !Duel.isTangleRival(player, mob)
                && !BladeLock.isRival(player, mob)) {
            event.setCanceled(true);
        }
    }
}
