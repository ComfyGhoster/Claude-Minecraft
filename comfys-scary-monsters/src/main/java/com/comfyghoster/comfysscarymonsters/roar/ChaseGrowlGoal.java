package com.comfyghoster.comfysscarymonsters.roar;

import com.comfyghoster.comfysscarymonsters.Config;
import com.comfyghoster.comfysscarymonsters.ModSounds;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

// Tarea de IA sin "flags" (no bloquea a ninguna otra, corre a la vez): mientras persigue a un jugador, gruñe cada 4-9 s
public class ChaseGrowlGoal extends Goal {
    private final Mob mob;
    private final RoarGoal roar;
    private long nextGrowl;

    public ChaseGrowlGoal(Mob mob, RoarGoal roar) {
        this.mob = mob;
        this.roar = roar;
    }

    @Override
    public boolean canUse() {
        return Config.CHASE_GROWLS.get() && mob.getTarget() instanceof Player player && player.isAlive() && !mob.isSilent();
    }

    @Override
    public void start() {
        // El primer gruñido no justo al empezar (ahí suele ir el rugido)
        nextGrowl = mob.level().getGameTime() + 40 + mob.getRandom().nextInt(80);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        long now = mob.level().getGameTime();
        if (now >= nextGrowl) {
            nextGrowl = now + 80 + mob.getRandom().nextInt(100);
            if (!roar.isRoaring()) {
                mob.playSound(ModSounds.ZOMBIE_GROWL.get(), 1.3F, 0.85F + mob.getRandom().nextFloat() * 0.25F);
            }
        }
    }
}
