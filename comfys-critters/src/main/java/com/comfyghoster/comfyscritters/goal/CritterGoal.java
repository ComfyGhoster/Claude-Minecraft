package com.comfyghoster.comfyscritters.goal;

import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.Animal;

// Base común de los comportamientos: reúne las comprobaciones de "¿está el animal tranquilo y libre para esto?"
public abstract class CritterGoal extends Goal {
    protected final PathfinderMob mob;

    protected CritterGoal(PathfinderMob mob) {
        this.mob = mob;
    }

    // true si el animal está en condiciones de empezar un comportamiento (en el suelo, sin peligro, sin otra tarea)
    protected boolean isFree() {
        if (!mob.onGround() || mob.isInWaterOrBubble() || mob.isPassenger() || mob.isVehicle()
                || mob.isLeashed() || mob.isSleeping()) {
            return false;
        }
        if (isUpset()) {
            return false;
        }
        if (mob instanceof TamableAnimal pet && (pet.isOrderedToSit() || pet.isInSittingPose())) {
            return false;
        }
        return !(mob instanceof Animal animal && animal.isInLove());
    }

    // true si le acaban de hacer daño o tiene un objetivo de ataque: no es momento de jugar
    protected boolean isUpset() {
        return mob.getLastHurtByMob() != null || mob.getTarget() != null;
    }

    // Tirada de probabilidad: sale true una vez cada "averageSeconds" segundos de media.
    // canUse() se evalúa cada 2 ticks, de ahí reducedTickDelay (divide entre 2)
    protected boolean roll(int averageSeconds) {
        return mob.getRandom().nextInt(reducedTickDelay(averageSeconds * 20)) == 0;
    }
}
