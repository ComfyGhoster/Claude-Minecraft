package com.comfyghoster.comfyscritters;

import com.comfyghoster.comfyscritters.goal.CritterGoal;
import com.comfyghoster.comfyscritters.goal.CuriousGoal;
import com.comfyghoster.comfyscritters.goal.HappyHopGoal;
import com.comfyghoster.comfyscritters.goal.NightHuddleGoal;
import com.comfyghoster.comfyscritters.goal.ZoomiesGoal;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.PathfinderMob;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

// Cada vez que un animal entra al mundo (aparece o se carga su chunk) le añadimos nuestros goals.
// Los goals no se guardan en el mundo, así que hay que volver a añadirlos en cada carga
@EventBusSubscriber(modid = ComfysCritters.MODID)
public class CritterEvents {

    // Prioridad 4: gana a pasear (5-6) y a mirar alrededor, pero cede ante pánico (1), reproducción (2) y comida (3)
    private static final int PRIORITY = 4;

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        if (!(event.getEntity() instanceof PathfinderMob mob)) {
            return;
        }
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        if (!Config.ANIMALS.get().contains(id.toString())) {
            return;
        }
        // Por si el mismo animal entra dos veces al mundo: no duplicar los goals
        boolean alreadyHasGoals = mob.goalSelector.getAvailableGoals().stream()
                .anyMatch(wrapped -> wrapped.getGoal() instanceof CritterGoal);
        if (alreadyHasGoals) {
            return;
        }
        mob.goalSelector.addGoal(PRIORITY, new HappyHopGoal(mob));
        mob.goalSelector.addGoal(PRIORITY, new ZoomiesGoal(mob));
        mob.goalSelector.addGoal(PRIORITY, new NightHuddleGoal(mob));
        mob.goalSelector.addGoal(PRIORITY, new CuriousGoal(mob));
    }
}
