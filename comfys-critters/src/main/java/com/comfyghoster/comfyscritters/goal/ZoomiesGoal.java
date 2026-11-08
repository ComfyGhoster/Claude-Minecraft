package com.comfyghoster.comfyscritters.goal;

import java.util.EnumSet;

import com.comfyghoster.comfyscritters.Config;

import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.phys.Vec3;

// Zoomies: el animal corre a toda velocidad cambiando de dirección cada poco, durante unos segundos
public class ZoomiesGoal extends CritterGoal {
    // Multiplicador de velocidad sobre la normal del animal (el pánico de la vaca ronda 1.25)
    private static final double SPEED = 1.7;

    private int ticksLeft;
    private int repathIn;

    public ZoomiesGoal(PathfinderMob mob) {
        super(mob);
        setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        return Config.ZOOMIES_ENABLED.get() && isFree() && roll(Config.ZOOMIES_AVERAGE_SECONDS.get());
    }

    @Override
    public boolean canContinueToUse() {
        return ticksLeft > 0 && !mob.isInWaterOrBubble() && !isUpset();
    }

    @Override
    public void start() {
        // Entre 3 y 5 segundos
        ticksLeft = 60 + mob.getRandom().nextInt(40);
        repathIn = 0;
    }

    @Override
    public void tick() {
        ticksLeft--;
        repathIn--;
        if (repathIn <= 0 || mob.getNavigation().isDone()) {
            repathIn = 10 + mob.getRandom().nextInt(10);
            Vec3 pos = LandRandomPos.getPos(mob, 8, 4);
            if (pos != null) {
                mob.getNavigation().moveTo(pos.x, pos.y, pos.z, SPEED);
            }
        }
    }

    @Override
    public void stop() {
        ticksLeft = 0;
        mob.getNavigation().stop();
    }
}
