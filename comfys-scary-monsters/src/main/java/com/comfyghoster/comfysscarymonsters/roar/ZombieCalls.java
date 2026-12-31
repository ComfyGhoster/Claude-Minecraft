package com.comfyghoster.comfysscarymonsters.roar;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.comfyghoster.comfysscarymonsters.Config;
import com.comfyghoster.comfysscarymonsters.ModSounds;
import com.comfyghoster.comfysscarymonsters.attack.LungeGoal;
import com.comfyghoster.comfysscarymonsters.door.DoorBashGoal;
import com.comfyghoster.comfysscarymonsters.door.KnockGoal;
import com.comfyghoster.comfysscarymonsters.horde.HordeHunt;

import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.monster.Zombie;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

// El rugido como "llamada": cuando un zombi ruge, los zombis de alrededor que no están cazando a nadie van hacia donde estaba
// la presa. Aquí se guarda quién ha rugido y dónde (para que no rujan todos a la vez) y a quién se ha llamado.
// También se les añaden a los zombis las tareas de IA de esta parte del mod al aparecer en el mundo
public final class ZombieCalls {
    // Dos rugidos a menos de esta distancia y tiempo = un coro: el segundo zombi no ruge, solo ataca
    private static final double CHORUS_RADIUS = 12.0;
    private static final int CHORUS_TICKS = 100;
    // Un zombi que vino por una llamada no ruge durante este tiempo (si no, cada uno que llega llamaría a más y más)
    private static final int CALLED_NO_ROAR_TICKS = 600;
    // Probabilidad de que un zombi llamado conteste con un gruñido
    private static final float ANSWER_CHANCE = 0.4F;

    private record RecentRoar(ResourceKey<Level> dimension, Vec3 pos, long time) {
    }

    private static final List<RecentRoar> RECENT_ROARS = new ArrayList<>();

    // Una llamada recibida por un zombi
    static final class Call {
        Vec3 pos;
        long calledAt;
        long until;
        long answerAt = -1;
        boolean arrived;
    }

    // WeakHashMap: si el zombi desaparece, su entrada se borra sola
    private static final Map<Mob, Call> CALLS = new WeakHashMap<>();

    private ZombieCalls() {
    }

    // Al cerrar el mundo
    public static void clear() {
        RECENT_ROARS.clear();
        CALLS.clear();
    }

    // Al aparecer un zombi en el mundo: sus tareas nuevas (rugir, acudir a llamadas, gruñir mientras persigue)
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Mob mob) || !Config.isScaryZombie(mob.getType())) {
            return;
        }
        // Si el mismo zombi vuelve a entrar (p. ej. al cambiar de dimensión), ya las tiene
        boolean alreadyHas = mob.goalSelector.getAvailableGoals().stream().anyMatch(goal -> goal.getGoal() instanceof RoarGoal);
        if (alreadyHas) {
            return;
        }
        RoarGoal roar = new RoarGoal(mob);
        // Prioridad 1: por delante del ataque de los zombis (2), así el rugido lo para un momento
        mob.goalSelector.addGoal(1, roar);
        // Prioridad 3: por detrás del ataque (si ve a alguien, ataca) pero por delante de pasear (7)
        mob.goalSelector.addGoal(3, new AnswerCallGoal(mob));
        // Sin "flags": nunca bloquea a otras tareas, corre a la vez que todo
        mob.goalSelector.addGoal(0, new ChaseGrowlGoal(mob, roar));
        // Abalanzarse (y agarrar): misma prioridad que el rugido; el que empiece primero bloquea al otro
        mob.goalSelector.addGoal(1, new LungeGoal(mob));
        // Puertas: aporrear las que le cortan el paso cuando persigue a alguien (por delante de su ataque normal) e ir a
        // llamar a una puerta cuando se lo pide KnockDirector (por detrás de acudir a un rugido, por delante de pasear)
        if (Config.DOOR_BREAKING.get()) {
            // Fuera el "rompepuertas" de vanilla (solo en difícil y con suerte): aquí rompen todos, con nuestro sistema
            if (mob instanceof Zombie zombie) {
                zombie.setCanBreakDoors(false);
            }
            // Que planeen caminos A TRAVÉS de las puertas de madera (si no, una puerta cerrada es una pared y nunca
            // llegarían a golpearla)
            if (mob.getNavigation() instanceof GroundPathNavigation navigation) {
                navigation.setCanOpenDoors(true);
            }
            mob.goalSelector.addGoal(1, new DoorBashGoal(mob));
        }
        mob.goalSelector.addGoal(4, new KnockGoal(mob));
        // Hordas: cazar al jugador aunque no lo vea (misma prioridad que acudir a un rugido)
        mob.goalSelector.addGoal(3, new HordeHunt.HuntGoal(mob));
    }

    // ---- Rugidos recientes

    static void recordRoar(Mob mob, long now) {
        RECENT_ROARS.add(new RecentRoar(mob.level().dimension(), mob.position(), now));
    }

    // ¿Ha rugido otro zombi aquí cerca hace muy poco?
    static boolean roaredNearby(Mob mob, long now) {
        boolean found = false;
        Iterator<RecentRoar> it = RECENT_ROARS.iterator();
        while (it.hasNext()) {
            RecentRoar roar = it.next();
            // Limpieza de los viejos (o de otro mundo: el tiempo de juego no coincide)
            if (now - roar.time() > CHORUS_TICKS || now < roar.time()) {
                it.remove();
            } else if (roar.dimension() == mob.level().dimension() && roar.pos().distanceToSqr(mob.position()) < CHORUS_RADIUS * CHORUS_RADIUS) {
                found = true;
            }
        }
        return found;
    }

    // ---- Llamadas

    // El zombi que ruge llama a los de alrededor hacia donde está su presa
    static void callNearby(Mob roarer, LivingEntity prey) {
        int radius = Config.CALL_RADIUS.get();
        if (radius <= 0) {
            return;
        }
        long now = roarer.level().getGameTime();
        Vec3 where = prey.position();
        List<Mob> others = roarer.level().getEntitiesOfClass(Mob.class, roarer.getBoundingBox().inflate(radius),
                other -> other != roarer && other.isAlive() && other.getTarget() == null
                        && Config.isScaryZombie(other.getType()) && other.distanceToSqr(roarer) <= radius * radius);
        for (Mob other : others) {
            Call call = new Call();
            call.pos = where;
            call.calledAt = now;
            call.until = now + Config.CALL_SECONDS.get() * 20L;
            if (other.getRandom().nextFloat() < ANSWER_CHANCE) {
                // Contestan con un poco de retraso y cada uno a su ritmo
                call.answerAt = now + 8 + other.getRandom().nextInt(30);
            }
            CALLS.put(other, call);
        }
    }

    static Call callOf(Mob mob) {
        return CALLS.get(mob);
    }

    // ¿Vino hace poco por una llamada?
    static boolean recentlyCalled(Mob mob, long now) {
        Call call = CALLS.get(mob);
        return call != null && now - call.calledAt < CALLED_NO_ROAR_TICKS;
    }

    // ---- Tarea: acudir a la llamada

    // Camina hacia donde rugió el otro zombi (donde estaba su presa) hasta llegar, encontrar a alguien o cansarse
    static final class AnswerCallGoal extends Goal {
        private final Mob mob;
        private Call call;
        private int repathTicks;

        AnswerCallGoal(Mob mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        private boolean active(Call c) {
            return c != null && !c.arrived && mob.level().getGameTime() < c.until && mob.getTarget() == null;
        }

        @Override
        public boolean canUse() {
            return active(CALLS.get(mob));
        }

        @Override
        public boolean canContinueToUse() {
            return active(call) && CALLS.get(mob) == call;
        }

        @Override
        public void start() {
            call = CALLS.get(mob);
            repathTicks = 0;
            mob.getLookControl().setLookAt(call.pos.x, call.pos.y + 1.5, call.pos.z);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            long now = mob.level().getGameTime();
            if (call.answerAt > 0 && now >= call.answerAt) {
                call.answerAt = -1;
                if (!mob.isSilent()) {
                    mob.playSound(ModSounds.ZOMBIE_ANSWER.get(), 1.6F, 0.9F + mob.getRandom().nextFloat() * 0.2F);
                }
            }
            if (mob.position().distanceToSqr(call.pos) < 3.0 * 3.0) {
                call.arrived = true; // ya está: a partir de aquí, sus paseos normales por la zona
                return;
            }
            if (--repathTicks <= 0) {
                repathTicks = 20;
                if (mob.getNavigation().isDone()) {
                    mob.getNavigation().moveTo(call.pos.x, call.pos.y, call.pos.z, 1.0);
                }
            }
        }

        @Override
        public void stop() {
            mob.getNavigation().stop();
            call = null;
        }
    }
}
