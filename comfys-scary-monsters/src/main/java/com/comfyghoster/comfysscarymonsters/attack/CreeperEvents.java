package com.comfyghoster.comfysscarymonsters.attack;

import net.minecraft.world.entity.monster.Creeper;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

// Al aparecer un creeper en el mundo: le añadimos sus tareas nuevas (correr y abalanzarse)
public final class CreeperEvents {
    private CreeperEvents() {
    }

    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Creeper creeper)) {
            return;
        }
        // Si el mismo creeper vuelve a entrar (p. ej. al cambiar de dimensión), ya las tiene
        if (creeper.goalSelector.getAvailableGoals().stream().anyMatch(goal -> goal.getGoal() instanceof CreeperLungeGoal)) {
            return;
        }
        // El mundo se cerró mientras se abalanzaba: recupera su mecha normal
        if (creeper.getPersistentData().contains(CreeperLungeGoal.TAG_FUSE)) {
            ((com.comfyghoster.comfysscarymonsters.mixin.CreeperAccessor) creeper)
                    .comfysscarymonsters$setMaxSwell(Math.max(1, creeper.getPersistentData().getInt(CreeperLungeGoal.TAG_FUSE)));
            creeper.getPersistentData().remove(CreeperLungeGoal.TAG_FUSE);
        }
        // Prioridad 1: por delante de la mecha normal (SwellGoal, 2), así que mientras se abalanza manda este goal
        CreeperLungeGoal lunge = new CreeperLungeGoal(creeper);
        creeper.goalSelector.addGoal(1, lunge);
        creeper.goalSelector.addGoal(0, new CreeperRunGoal(creeper, lunge));
    }
}
