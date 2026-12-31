package com.comfyghoster.comfyscombat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Vindicator;
import net.minecraft.world.entity.monster.WitherSkeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.piglin.PiglinBrute;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// LAS HOJAS TRABADAS (en el servidor): cuando dos combatientes se golpean A LA VEZ frente a frente con hoja (Fencing lo detecta), a veces las
// espadas no rebotan: se TRABAN cruzadas y los dos hacen fuerza, cara a cara, sin empujarse ni separarse. Hay dos formas:
//  1) "ESPADA VS ESPADA", la traba normal (unos 1,5 s): gana quien siga atacando con más ritmo (clics de ataque o A/D; el mob empuja solo, con su fuerza). El que
//     pierde queda desequilibrado y abierto un instante (Openings): el ganador puede castigarle
//  2) "CONFRONTAMIENTO", el forcejeo (el evento, de 3 a bladeLockEventSeconds): la cámara se pone de perfil y sale una barra; alternar A y D rápido
//     empuja la barra hacia tu lado. Se gana llevándola al final: el ganador rompe la guardia con un tajo (daño notable) y el perdedor queda
//     aturdido y abierto. Si nadie gana a tiempo, gana el que vaya claramente por delante o se separan los dos
// SON DOS DUELOS DISTINTOS: al trabarse se tira una vez bladeLockEventChance (x1,5 contra otro jugador, x2 contra un jefe) y sale uno o el
// otro, de principio a fin; nunca se convierte uno en otro. Tampoco empiezan durante otro duelo ni con un zombi encima (canStartDuel)
// Las pulsaciones llegan por la red (BladeLockInputPayload) y aquí se cuentan con límites: en el forcejeo solo vale ALTERNAR (A, D, A...) y
// no más de 14 por segundo; en la traba normal, no más de 8 por segundo
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class BladeLock {
    static final int LOCK_TICKS = 30;
    static final int COOLDOWN_TICKS = 80;
    // Lo que mueve la barra cada pulsación válida (forcejeo / traba normal) y lo que empuja un mob de fuerza 1 cada tick
    static final float EVENT_PRESS = 0.045f;
    static final float LOCK_PRESS = 0.035f;
    static final float MOB_EVENT_PUSH = 0.0115f;
    static final float MOB_LOCK_PUSH = 0.0055f;
    // Pulsaciones como mucho por segundo que cuentan
    static final int EVENT_MAX_PER_SECOND = 14;
    static final int LOCK_MAX_PER_SECOND = 8;

    static final class Side {
        final LivingEntity entity;
        final float strength;
        int lastKey = -1;
        final int[] recent = new int[EVENT_MAX_PER_SECOND];
        int recentIndex;
        int presses;

        Side(LivingEntity entity) {
            this.entity = entity;
            this.strength = entity instanceof ServerPlayer ? 1.0f : mobStrength(entity);
            java.util.Arrays.fill(recent, -1000);
        }
    }

    static final class Lock {
        final Side a;
        final Side b;
        final int start;
        boolean event;
        int eventStart;
        float bar = 0.5f;
        final Vec3 posA;
        final Vec3 posB;

        Lock(LivingEntity a, LivingEntity b, int start) {
            this.a = new Side(a);
            this.b = new Side(b);
            this.start = start;
            this.posA = a.position();
            this.posB = b.position();
        }

        Side sideOf(LivingEntity entity) {
            return a.entity == entity ? a : b.entity == entity ? b : null;
        }
    }

    private static final List<Lock> LOCKS = new ArrayList<>();
    private static final Map<LivingEntity, Integer> COOLDOWN = new WeakHashMap<>();
    // Para las pruebas: {trabas, forcejeos, gana un jugador, gana un mob, se separan} y el último resultado
    public static final int[] STATS = new int[5];
    public static volatile String lastResult = "";

    private BladeLock() {
    }

    static int now(LivingEntity entity) {
        return entity.getServer() != null ? entity.getServer().getTickCount() : 0;
    }

    public static boolean involved(LivingEntity entity) {
        if (LOCKS.isEmpty()) {
            return false;
        }
        for (Lock lock : LOCKS) {
            if (lock.a.entity == entity || lock.b.entity == entity) {
                return true;
            }
        }
        return false;
    }

    // ¿Están estos dos trabados el uno con el otro?
    public static boolean isRival(LivingEntity one, LivingEntity other) {
        for (Lock lock : LOCKS) {
            if (lock.a.entity == one && lock.b.entity == other || lock.b.entity == one && lock.a.entity == other) {
                return true;
            }
        }
        return false;
    }

    // La fuerza con la que empuja un mob: su tipo, su vida y la dificultad (y bladeLockMobStrength)
    static float mobStrength(LivingEntity mob) {
        double type;
        if (mob.getType().is(Tags.EntityTypes.BOSSES)) {
            type = 1.6;
        } else if (mob instanceof PiglinBrute) {
            type = 1.35;
        } else if (mob instanceof WitherSkeleton) {
            type = 1.2;
        } else if (mob instanceof Vindicator) {
            type = 1.15;
        } else if (mob instanceof Piglin) {
            type = 0.9;
        } else if (mob instanceof Zombie) {
            type = 0.9;
        } else if (mob instanceof AbstractSkeleton) {
            type = 0.85;
        } else {
            type = 1.0;
        }
        double health = 0.55 + 0.45 * mob.getHealth() / Math.max(1.0f, mob.getMaxHealth());
        double difficulty = switch (mob.level().getDifficulty()) {
            case PEACEFUL, EASY -> 0.8;
            case NORMAL -> 1.0;
            case HARD -> 1.2;
        };
        return (float) (type * health * difficulty * Config.BLADE_LOCK_MOB_STRENGTH.get());
    }

    // Intenta trabar las hojas de los dos (Fencing: los golpes llegaron a la vez). true = se trabaron (el golpe no hace daño)
    public static boolean tryStart(LivingEntity attacker, LivingEntity defender) {
        if (!Config.BLADE_LOCK.get() || attacker.getRandom().nextDouble() >= Config.BLADE_LOCK_CHANCE.get()) {
            return false;
        }
        return start(attacker, defender, null);
    }

    // Para las pruebas: empieza una traba ya (event = true: será forcejeo; false: traba normal)
    public static boolean devStart(LivingEntity a, LivingEntity b, boolean event) {
        COOLDOWN.remove(a);
        COOLDOWN.remove(b);
        return start(a, b, event);
    }

    private static boolean start(LivingEntity a, LivingEntity b, Boolean forceEvent) {
        if (!(a.level() instanceof ServerLevel level) || a.level() != b.level() || !a.isAlive() || !b.isAlive()
                || involved(a) || involved(b) || a.isPassenger() || b.isPassenger() || a.distanceTo(b) > 4.0f) {
            return false;
        }
        // (con un jugador de por medio; uno que esté a mitad del forcejeo de los zombis, no)
        if (!(a instanceof ServerPlayer) && !(b instanceof ServerPlayer)) {
            return false;
        }
        if (!com.comfyghoster.comfyscombat.duel.TangleCrowd.canStartDuel(a)
                || !com.comfyghoster.comfyscombat.duel.TangleCrowd.canStartDuel(b)) {
            return false;
        }
        int now = now(a);
        Integer cdA = COOLDOWN.get(a);
        Integer cdB = COOLDOWN.get(b);
        if (forceEvent == null && ((cdA != null && now < cdA) || (cdB != null && now < cdB))) {
            return false;
        }
        boolean rollEvent;
        if (forceEvent != null) {
            rollEvent = forceEvent;
        } else {
            double chance = Config.BLADE_LOCK_EVENT_CHANCE.get();
            boolean pvp = a instanceof ServerPlayer && b instanceof ServerPlayer;
            boolean boss = a.getType().is(Tags.EntityTypes.BOSSES) || b.getType().is(Tags.EntityTypes.BOSSES);
            chance *= boss ? 2.0 : pvp ? 1.5 : 1.0;
            rollEvent = Config.BLADE_LOCK_EVENT.get() && a.getRandom().nextDouble() < chance;
        }
        // Cara a cara, a un paso: si hay un mob, es él quien se coloca (al jugador no se le mueve)
        LivingEntity anchor = a instanceof ServerPlayer ? a : b;
        LivingEntity other = anchor == a ? b : a;
        Vec3 axis = new Vec3(other.getX() - anchor.getX(), 0.0, other.getZ() - anchor.getZ());
        if (axis.lengthSqr() < 1.0E-4) {
            axis = anchor.getLookAngle().multiply(1.0, 0.0, 1.0);
        }
        axis = axis.normalize();
        if (other instanceof Mob) {
            moveIfFree(other, anchor.getX() + axis.x * 1.45, anchor.getZ() + axis.z * 1.45);
        }
        for (LivingEntity side : new LivingEntity[] { a, b }) {
            side.setDeltaMovement(Vec3.ZERO);
            side.hurtMarked = true;
            if (side instanceof ServerPlayer player) {
                ServerFists.cancelPending(player);
                ServerGuard.stopGuard(player);
            } else if (side instanceof Mob mob) {
                mob.getNavigation().stop();
            }
        }
        Lock lock = new Lock(a, b, now);
        LOCKS.add(lock);
        STATS[0]++;
        Vec3 mid = mid(lock);
        CombatFx.clash(level, mid, a, b);
        level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 1.0f, 0.75f);
        log("TRABA " + a.getName().getString() + " vs " + b.getName().getString());
        if (rollEvent) {
            beginEvent(lock, now);
        } else {
            send(lock, BladeLockPayload.LOCK, -1);
        }
        return true;
    }

    // Coloca a un mob en ese sitio (a su misma altura) solo si cabe: dentro de una pared se asfixiaba
    public static void moveIfFree(LivingEntity mob, double x, double z) {
        if (mob.level().noCollision(mob, mob.getBoundingBox().move(x - mob.getX(), 0.0, z - mob.getZ()).deflate(0.05))) {
            mob.teleportTo(x, mob.getY(), z);
        }
    }

    // Se cerró el servidor (o el mundo de un jugador): FightCleanup
    static void clear() {
        LOCKS.clear();
    }

    static Vec3 mid(Lock lock) {
        LivingEntity a = lock.a.entity;
        LivingEntity b = lock.b.entity;
        return a.position().add(b.position()).scale(0.5).add(0.0, Math.min(a.getBbHeight(), b.getBbHeight()) * 0.7, 0.0);
    }

    // Una pulsación del jugador (red): solo cuenta si va trabado, con los límites de ritmo y, en el forcejeo, alternando
    public static void onPress(ServerPlayer player, int key) {
        for (Lock lock : LOCKS) {
            Side side = lock.sideOf(player);
            if (side == null) {
                continue;
            }
            int now = now(player);
            if (lock.event) {
                if (key != BladeLockInputPayload.LEFT && key != BladeLockInputPayload.RIGHT || key == side.lastKey) {
                    return;
                }
            } else if (key < 0 || key > 2) {
                return;
            }
            int limit = lock.event ? EVENT_MAX_PER_SECOND : LOCK_MAX_PER_SECOND;
            // (la pulsación más vieja de las últimas "limit" tiene que tener más de un segundo)
            int oldest = side.recent[(side.recentIndex + side.recent.length - limit) % side.recent.length];
            if (now - oldest < 20) {
                return;
            }
            side.recent[side.recentIndex] = now;
            side.recentIndex = (side.recentIndex + 1) % side.recent.length;
            side.lastKey = key;
            side.presses++;
            float push = lock.event ? EVENT_PRESS : LOCK_PRESS;
            lock.bar += side == lock.a ? push : -push;
            return;
        }
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        if (LOCKS.isEmpty()) {
            return;
        }
        for (Lock lock : new ArrayList<>(LOCKS)) {
            tick(lock);
        }
    }

    private static void tick(Lock lock) {
        LivingEntity a = lock.a.entity;
        LivingEntity b = lock.b.entity;
        if (!a.isAlive() || !b.isAlive() || a.level() != b.level() || a.distanceTo(b) > 5.0f || !Fencing.isBlade(a.getMainHandItem())
                || !Fencing.isBlade(b.getMainHandItem())) {
            finish(lock, null, false);
            return;
        }
        ServerLevel level = (ServerLevel) a.level();
        int now = now(a);
        int age = now - lock.start;
        // Quietos, cara a cara (los mobs en su sitio; a los jugadores los sujeta su ordenador)
        hold(lock.a.entity, lock.posA, b);
        hold(lock.b.entity, lock.posB, a);
        // Los demás enemigos respetan el duelo: esperan alrededor, igual que en el 1 vs 1
        if (a instanceof ServerPlayer player) {
            com.comfyghoster.comfyscombat.duel.TangleCrowd.tick(player, b, now, com.comfyghoster.comfyscombat.duel.TangleCrowd.BLADE_RING);
        }
        if (b instanceof ServerPlayer player) {
            com.comfyghoster.comfyscombat.duel.TangleCrowd.tick(player, a, now, com.comfyghoster.comfyscombat.duel.TangleCrowd.BLADE_RING);
        }
        // El mob empuja solo (en el forcejeo, más y a arreones)
        for (Side side : new Side[] { lock.a, lock.b }) {
            if (side.entity instanceof ServerPlayer) {
                continue;
            }
            float push = (lock.event ? MOB_EVENT_PUSH : MOB_LOCK_PUSH) * side.strength;
            if (lock.event && now % 15 == 0 && side.entity.getRandom().nextFloat() < 0.35f) {
                push += 0.04f * side.strength;
            }
            push *= 0.75f + 0.5f * side.entity.getRandom().nextFloat();
            lock.bar += side == lock.a ? push : -push;
        }
        lock.bar = Math.max(0.0f, Math.min(1.0f, lock.bar));
        Vec3 mid = mid(lock);
        // Chispas en el punto de contacto y el chirrido del metal
        if (now % 3 == 0) {
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, mid.x, mid.y, mid.z, lock.event ? 4 : 2, 0.08, 0.08, 0.08, 0.15);
        }
        if (now % 8 == 0) {
            level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, lock.event ? 0.7f : 0.45f,
                    0.8f + level.random.nextFloat() * 0.25f);
        }
        if (!lock.event) {
            if (age % 2 == 0) {
                send(lock, BladeLockPayload.LOCK, LOCK_TICKS - age);
            }
            if (age >= LOCK_TICKS) {
                LivingEntity winner = lock.bar > 0.5f ? a : lock.bar < 0.5f ? b
                        : a.getRandom().nextFloat() * (lock.a.strength + lock.b.strength) < lock.a.strength ? a : b;
                finish(lock, winner, false);
            }
            return;
        }
        int eventTicks = Config.BLADE_LOCK_EVENT_SECONDS.get() * 20;
        int left = eventTicks - (now - lock.eventStart);
        if (now % 2 == 0) {
            send(lock, BladeLockPayload.EVENT, left);
        }
        if (lock.bar >= 1.0f) {
            finish(lock, a, true);
        } else if (lock.bar <= 0.0f) {
            finish(lock, b, true);
        } else if (left <= 0) {
            LivingEntity winner = lock.bar >= 0.7f ? a : lock.bar <= 0.3f ? b : null;
            finish(lock, winner, true);
        }
    }

    private static void beginEvent(Lock lock, int now) {
        lock.event = true;
        lock.eventStart = now;
        lock.bar = 0.5f;
        lock.a.lastKey = -1;
        lock.b.lastKey = -1;
        STATS[1]++;
        ServerLevel level = (ServerLevel) lock.a.entity.level();
        Vec3 mid = mid(lock);
        level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.9f, 0.6f);
        level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.BELL_RESONATE, SoundSource.PLAYERS, 0.5f, 1.4f);
        send(lock, BladeLockPayload.EVENT, Config.BLADE_LOCK_EVENT_SECONDS.get() * 20);
        log("FORCEJEO 1 contra 1");
    }

    private static void hold(LivingEntity entity, Vec3 at, LivingEntity rival) {
        if (entity instanceof Mob mob) {
            mob.getNavigation().stop();
            if (mob.position().distanceToSqr(at) > 0.04) {
                mob.teleportTo(at.x, mob.getY(), at.z);
            }
            mob.setDeltaMovement(0.0, Math.min(0.0, mob.getDeltaMovement().y), 0.0);
            mob.getLookControl().setLookAt(rival, 90.0f, 90.0f);
            float yaw = (float) Math.toDegrees(Math.atan2(-(rival.getX() - mob.getX()), rival.getZ() - mob.getZ()));
            mob.setYRot(yaw);
            mob.setYHeadRot(yaw);
            mob.setYBodyRot(yaw);
            com.comfyghoster.comfyscombat.duel.Duel.openUp(mob, 4);
        }
    }

    // Se acaba: winner = el ganador (null = se separan). event = era el forcejeo 1 contra 1
    private static void finish(Lock lock, LivingEntity winner, boolean event) {
        LOCKS.remove(lock);
        LivingEntity a = lock.a.entity;
        LivingEntity b = lock.b.entity;
        int now = now(a);
        COOLDOWN.put(a, now + COOLDOWN_TICKS);
        COOLDOWN.put(b, now + COOLDOWN_TICKS);
        send(lock, BladeLockPayload.END, winner != null ? winner.getId() : -1);
        if (!(a.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 mid = mid(lock);
        if (winner == null) {
            STATS[4]++;
            // Nadie gana: se separan los dos, con un empujón corto cada uno
            if (a.isAlive() && b.isAlive()) {
                a.knockback(0.45f, b.getX() - a.getX(), b.getZ() - a.getZ());
                b.knockback(0.45f, a.getX() - b.getX(), a.getZ() - b.getZ());
                a.hurtMarked = true;
                b.hurtMarked = true;
                level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.0f, 0.8f);
            }
            lastResult = "se separan";
            log("se separan (barra " + String.format("%.2f", lock.bar) + ")");
            return;
        }
        LivingEntity loser = winner == a ? b : a;
        STATS[winner instanceof ServerPlayer ? 2 : 3]++;
        if (!loser.isAlive()) {
            return;
        }
        // El ganador rompe la guardia: un tajo (el forcejeo) o un empujón de la hoja (la traba normal). El perdedor queda abierto
        CombatFx.guardBreak(level, mid, winner, loser, true);
        float damage = 0.0f;
        if (event) {
            damage = (float) (Fencing.attackDamage(winner, 2.0) * Config.BLADE_LOCK_EVENT_DAMAGE.get());
            loser.invulnerableTime = 0;
            ENDING = true;
            try {
                loser.hurt(winner instanceof ServerPlayer player ? player.damageSources().playerAttack(player)
                        : winner.damageSources().mobAttack(winner), damage);
            } finally {
                ENDING = false;
            }
            loser.knockback(0.6f, winner.getX() - loser.getX(), winner.getZ() - loser.getZ());
            loser.hurtMarked = true;
            level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 0.7f);
            level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 1.0f, 0.8f);
            Openings.open(loser, winner, 30, 1.25f, Openings.LOCK);
        } else {
            Openings.open(loser, winner, 20, 1.4f, Openings.LOCK);
        }
        lastResult = String.format("gana %s (barra %.2f, pulsaciones %d/%d, daño %.1f)", winner.getName().getString(), lock.bar,
                lock.a.presses, lock.b.presses, damage);
        log((event ? "fin del FORCEJEO: " : "fin de la traba: ") + lastResult);
    }

    // El tajo final del forcejeo sí hace daño (Fencing no lo para)
    static boolean ENDING;

    private static void send(Lock lock, int state, int value) {
        LivingEntity a = lock.a.entity;
        int winner = state == BladeLockPayload.END ? value : -1;
        int ticks = state == BladeLockPayload.END ? 0 : value;
        BladeLockPayload payload = new BladeLockPayload(state, a.getId(), lock.b.entity.getId(), winner, ticks, lock.bar);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(a, payload);
        // (el otro también, por si alguien le ve a él y no al primero)
        if (lock.b.entity instanceof ServerPlayer player && !player.hasDisconnected()) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    private static void log(String what) {
        if (!net.neoforged.fml.loading.FMLEnvironment.production) {
            ComfysCombat.LOGGER.debug("[traba] {}", what);
        }
    }
}
