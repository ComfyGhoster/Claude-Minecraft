package com.comfyghoster.comfyscombat;

import java.util.EnumSet;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;

// Un zombi o un esqueleto a pie que persigue a alguien lejano (más de 8 bloques) y ve un caballo ensillado libre cerca (hasta 10 bloques)
// va hacia él, se sube y lo persigue a caballo. Solo uno por caballo (el primero que lo "reserva"); los que se bajaron para pelear pueden
// volver a subir si el jugador se aleja (pasado un rato desde que bajaron)
public class MountHorseGoal extends Goal {
    private static final double CHASE_DISTANCE = 8.0;
    private static final double SEARCH_RADIUS = 10.0;
    private static final int GIVE_UP_TICKS = 200;

    private final Mob mob;
    private AbstractHorse horse;
    private int nextSearch;
    private int giveUpAt;

    public MountHorseGoal(Mob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    private boolean wantsToRide() {
        if (!Config.MOBS_MOUNT_FREE_HORSES.get() || mob.isPassenger() || mob.isVehicle() || mob.isBaby() || mob.isNoAi()) {
            return false;
        }
        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive() || (target instanceof Player player && (player.isCreative() || player.isSpectator()))) {
            return false;
        }
        return mob.distanceToSqr(target) > CHASE_DISTANCE * CHASE_DISTANCE && Riders.canRemount(mob);
    }

    @Override
    public boolean canUse() {
        // (buscar caballos cuesta algo: solo una vez por segundo, más o menos)
        if (mob.tickCount < nextSearch || !wantsToRide()) {
            return false;
        }
        nextSearch = mob.tickCount + 20 + mob.getRandom().nextInt(10);
        horse = Riders.findFreeHorse(mob, SEARCH_RADIUS);
        return horse != null;
    }

    @Override
    public boolean canContinueToUse() {
        return horse != null && wantsToRide() && Riders.isFree(horse, mob) && mob.tickCount < giveUpAt
                && mob.distanceToSqr(horse) < (SEARCH_RADIUS + 4.0) * (SEARCH_RADIUS + 4.0);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        giveUpAt = mob.tickCount + GIVE_UP_TICKS;
        Riders.claim(horse, mob, GIVE_UP_TICKS + 20);
        mob.getNavigation().moveTo(horse, 1.2);
    }

    @Override
    public void stop() {
        if (horse != null) {
            Riders.release(horse, mob);
        }
        horse = null;
        if (!mob.isPassenger()) {
            mob.getNavigation().stop();
        }
    }

    @Override
    public void tick() {
        if (horse == null) {
            return;
        }
        mob.getLookControl().setLookAt(horse, 30.0f, 30.0f);
        // Al lado del caballo: se sube de un salto
        if (mob.getBoundingBox().inflate(0.7, 0.5, 0.7).intersects(horse.getBoundingBox())) {
            AbstractHorse mount = horse;
            if (mob.startRiding(mount, true)) {
                Riders.noteMounted(mob, mount);
                horse = null;
            }
            return;
        }
        if (mob.tickCount % 8 == 0) {
            mob.getNavigation().moveTo(horse, 1.2);
        }
    }
}
