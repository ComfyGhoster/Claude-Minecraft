package com.comfyghoster.comfyscritters.goal;

import java.util.EnumSet;

import com.comfyghoster.comfyscritters.Config;

import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.phys.Vec3;

// Saltitos de alegría: varios saltos seguidos mientras camina hacia un punto cercano
public class HappyHopGoal extends CritterGoal {
    // Ticks entre un salto y el siguiente (el juego ya impone 10 de pausa mínima al saltar)
    private static final int TICKS_BETWEEN_HOPS = 12;

    private int hopsLeft;
    private int hopCooldown;

    public HappyHopGoal(PathfinderMob mob) {
        super(mob);
        setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP));
    }

    @Override
    public boolean canUse() {
        // Los conejos ya van a saltos por sí solos, así que no tendría gracia
        return Config.HOP_ENABLED.get() && !(mob instanceof Rabbit) && isFree()
                && roll(Config.HOP_AVERAGE_SECONDS.get());
    }

    @Override
    public boolean canContinueToUse() {
        return hopsLeft > 0 && !mob.isInWaterOrBubble() && !isUpset();
    }

    @Override
    public void start() {
        hopsLeft = 3 + mob.getRandom().nextInt(4);
        hopCooldown = 0;
        walkSomewhere();
    }

    @Override
    public void tick() {
        if (mob.getNavigation().isDone()) {
            walkSomewhere();
        }
        if (hopCooldown > 0) {
            hopCooldown--;
        } else if (mob.onGround()) {
            // JumpControl.jump() solo vale para este tick: el juego hace el salto real en el aiStep del animal
            mob.getJumpControl().jump();
            hopsLeft--;
            hopCooldown = TICKS_BETWEEN_HOPS;
        }
    }

    @Override
    public void stop() {
        hopsLeft = 0;
        mob.getNavigation().stop();
    }

    private void walkSomewhere() {
        Vec3 pos = LandRandomPos.getPos(mob, 6, 3);
        if (pos != null) {
            mob.getNavigation().moveTo(pos.x, pos.y, pos.z, 1.0);
        }
    }
}
