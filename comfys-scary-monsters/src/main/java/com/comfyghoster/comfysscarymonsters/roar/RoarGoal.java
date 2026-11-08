package com.comfyghoster.comfysscarymonsters.roar;

import java.util.EnumSet;

import com.comfyghoster.comfysscarymonsters.Config;
import com.comfyghoster.comfysscarymonsters.ModSounds;
import com.comfyghoster.comfysscarymonsters.MobAnim;
import com.comfyghoster.comfysscarymonsters.MobAnimPayload;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

// Tarea de IA: cuando el zombi te descubre, se para, echa la cabeza atrás y ruge (y llama a los zombis de alrededor).
// Bloquea moverse y mirar (flags MOVE, LOOK, JUMP) y va por delante del ataque, así que mientras ruge no te persigue.
// La animación la hace el cliente (RoarClient) al recibir un MobAnimPayload
public class RoarGoal extends Goal {
    // Duración total: ~1/3 s encogiéndose + ~1 s rugiendo (en ticks, 20 = 1 segundo)
    public static final int DURATION = 30;
    // Momento en que suena el rugido y en que se oye la llamada
    private static final int SOUND_TICK = 7;
    private static final int CALL_TICK = 10;
    // Tras perder a su presa este tiempo, si la vuelve a ver cuenta como "descubrirla" otra vez
    private static final int FORGET_TICKS = 200;
    // Si no consigue rugir en este tiempo desde que te descubrió (no te ve, estás lejos...), se le pasa
    private static final int PENDING_TICKS = 60;
    // Distancias: más cerca que esto ya no ruge (ataca); más lejos no ruge todavía
    private static final double MIN_DIST = 3.0;
    private static final double MAX_DIST = 24.0;

    private final Mob mob;
    private LivingEntity lastTarget;
    private long lastHadTarget;
    private boolean pending;
    private long pendingSince;
    private long nextAllowed;
    private LivingEntity prey;
    private int ticks;
    private boolean running;

    public RoarGoal(Mob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.JUMP));
    }

    public boolean isRoaring() {
        return running;
    }

    @Override
    public boolean canUse() {
        if (!Config.ROAR_ENABLED.get()) {
            return false;
        }
        long now = mob.level().getGameTime();
        LivingEntity target = mob.getTarget();
        if (target == null) {
            if (lastTarget != null && now - lastHadTarget > FORGET_TICKS) {
                lastTarget = null;
            }
            pending = false;
            return false;
        }
        lastHadTarget = now;
        if (target != lastTarget) {
            // Acaba de fijarse en alguien nuevo: ¿rugirá? (solo a jugadores, sin repetir pronto, sin venir de una llamada)
            lastTarget = target;
            pendingSince = now;
            pending = target instanceof Player && now >= nextAllowed && !ZombieCalls.recentlyCalled(mob, now)
                    && mob.getRandom().nextDouble() < Config.ROAR_CHANCE.get();
        }
        if (!pending) {
            return false;
        }
        if (now - pendingSince > PENDING_TICKS || !target.isAlive() || target.isSpectator()
                || (target instanceof Player player && player.isCreative())) {
            pending = false;
            return false;
        }
        double distSqr = mob.distanceToSqr(target);
        if (distSqr < MIN_DIST * MIN_DIST || ZombieCalls.roaredNearby(mob, now)) {
            pending = false; // demasiado cerca, o ya rugió otro aquí al lado: directamente a por ti
            return false;
        }
        return distSqr <= MAX_DIST * MAX_DIST && !mob.isInWater() && !mob.isPassenger()
                && mob.getSensing().hasLineOfSight(target);
    }

    @Override
    public boolean canContinueToUse() {
        return ticks < DURATION && mob.isAlive() && prey != null && prey.isAlive();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        pending = false;
        running = true;
        prey = mob.getTarget();
        ticks = 0;
        freeze();
        ZombieCalls.recordRoar(mob, mob.level().getGameTime());
        MobAnimPayload.send(mob, MobAnim.ROAR, DURATION);
    }

    @Override
    public void tick() {
        ticks++;
        mob.getLookControl().setLookAt(prey, 30.0F, 30.0F);
        freeze();
        if (ticks == SOUND_TICK && !mob.isSilent()) {
            float pitch = 0.9F + mob.getRandom().nextFloat() * 0.2F;
            // Rugido (devastador más agudo) + un gemido de zombi muy grave por debajo, para que suene a zombi
            mob.playSound(ModSounds.ZOMBIE_ROAR.get(), 3.0F, pitch);
            mob.playSound(SoundEvents.ZOMBIE_AMBIENT, 2.0F, 0.5F);
        }
        if (ticks == CALL_TICK) {
            ZombieCalls.callNearby(mob, prey);
            // Y a veces el rugido trae una horda nueva de fuera de la vista
            if (prey instanceof net.minecraft.server.level.ServerPlayer player) {
                com.comfyghoster.comfysscarymonsters.horde.HordeEvents.onRoar(mob, player);
            }
        }
    }

    @Override
    public void stop() {
        running = false;
        nextAllowed = mob.level().getGameTime() + Config.ROAR_COOLDOWN_SECONDS.get() * 20L;
        if (ticks < DURATION) {
            // Cortado antes de tiempo (murió, etc.): que los clientes dejen de animarlo
            MobAnimPayload.send(mob, MobAnim.NONE, 0);
        }
        prey = null;
    }

    // Quieto en el sitio (parar el camino no basta: el control de movimiento seguiría hacia su último destino)
    private void freeze() {
        mob.getNavigation().stop();
        mob.getMoveControl().setWantedPosition(mob.getX(), mob.getY(), mob.getZ(), 0.0);
    }
}
