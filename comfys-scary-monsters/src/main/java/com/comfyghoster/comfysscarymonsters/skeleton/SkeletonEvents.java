package com.comfyghoster.comfysscarymonsters.skeleton;

import com.comfyghoster.comfysscarymonsters.BowStatePayload;
import com.comfyghoster.comfysscarymonsters.Config;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

// Esqueletos: al aparecer reciben el combate nuevo (SkeletonCombatGoal, prioridad 2: por delante del arco/espada de
// vanilla, que son prioridad 4, así que mientras pelea los de vanilla no llegan a funcionar)
public final class SkeletonEvents {
    private SkeletonEvents() {
    }

    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof AbstractSkeleton skeleton)
                || !Config.isScarySkeleton(skeleton.getType())) {
            return;
        }
        boolean alreadyHas = skeleton.goalSelector.getAvailableGoals().stream().anyMatch(goal -> goal.getGoal() instanceof SkeletonCombatGoal);
        if (!alreadyHas) {
            skeleton.goalSelector.addGoal(2, new SkeletonCombatGoal(skeleton));
        }
    }

    // Quien empieza a ver a un esqueleto que lleva el arco a la espalda tiene que enterarse
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof Mob mob && SkeletonCombatGoal.isBowOnBack(mob)) {
            BowStatePayload.sendTo(event.getEntity(), mob, true);
        }
    }
}
