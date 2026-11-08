package com.comfyghoster.comfyscritters.goal;

import java.util.EnumSet;

import com.comfyghoster.comfyscritters.Config;

import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;

// Curiosidad: se acerca a un jugador cercano que no corre, lo mira unos segundos y luego sigue a lo suyo
public class CuriousGoal extends CritterGoal {
    // A esta distancia (en bloques) se queda parado mirando
    private static final double CLOSE_ENOUGH_SQ = 3.0 * 3.0;

    private Player player;
    private int ticksLeft;
    private int repathIn;

    public CuriousGoal(PathfinderMob mob) {
        super(mob);
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!Config.CURIOSITY_ENABLED.get() || !isFree() || !roll(Config.CURIOSITY_AVERAGE_SECONDS.get())) {
            return false;
        }
        Player nearest = mob.level().getNearestPlayer(mob, Config.CURIOSITY_RADIUS.get());
        if (nearest == null || !isInteresting(nearest) || !mob.hasLineOfSight(nearest)) {
            return false;
        }
        player = nearest;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return ticksLeft > 0 && player != null && isInteresting(player)
                && mob.distanceToSqr(player) < 20.0 * 20.0 && !mob.isInWaterOrBubble() && !isUpset();
    }

    @Override
    public void start() {
        // Entre 5 y 9 segundos
        ticksLeft = 100 + mob.getRandom().nextInt(80);
        repathIn = 0;
    }

    @Override
    public void tick() {
        ticksLeft--;
        repathIn--;
        mob.getLookControl().setLookAt(player, 30.0F, 30.0F);
        if (mob.distanceToSqr(player) > CLOSE_ENOUGH_SQ) {
            if (repathIn <= 0) {
                repathIn = 10;
                mob.getNavigation().moveTo(player, 0.9);
            }
        } else {
            mob.getNavigation().stop();
        }
    }

    @Override
    public void stop() {
        player = null;
        ticksLeft = 0;
        mob.getNavigation().stop();
    }

    // Un jugador que corre los asusta; los espectadores ni se ven
    private boolean isInteresting(Player p) {
        return p.isAlive() && !p.isSpectator() && !p.isSprinting();
    }
}
