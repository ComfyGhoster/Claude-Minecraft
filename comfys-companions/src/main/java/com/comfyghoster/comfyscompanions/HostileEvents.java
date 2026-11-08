package com.comfyghoster.comfyscompanions;

import java.lang.reflect.Field;

import javax.annotation.Nullable;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.warden.Warden;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

// Las criaturas hostiles también se fijan en Asha: si la ven antes que a ti, la atacan a ella primero.
// Se hace dándoles un objetivo más de "buscar a Asha" al mismo nivel que el de buscarte a ti: el primero que encuentran
// (el primero que ven) es el que se queda. No se toca a las criaturas neutrales (Enderman, piglins...)
@EventBusSubscriber(modid = ComfysCompanions.MODID)
public final class HostileEvents {
    @Nullable
    private static Field targetSelectorField;
    private static boolean reflectionFailed;

    private HostileEvents() {
    }

    @SubscribeEvent
    static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Mob mob) || !isHostile(mob)) {
            return;
        }
        GoalSelector selector = targetSelector(mob);
        if (selector == null) {
            return;
        }
        selector.addGoal(2, new NearestAttackableTargetGoal<>(mob, CompanionEntity.class, 10, true, false,
                target -> target instanceof CompanionEntity asha && asha.isTargetableByMobs()));
    }

    private static boolean isHostile(Mob mob) {
        return (mob instanceof Monster || mob instanceof Slime || mob instanceof Phantom)
                && !(mob instanceof NeutralMob) && !(mob instanceof AbstractPiglin) && !(mob instanceof Warden);
    }

    // El selector de objetivos de un mob es un campo protegido; se lee por reflexión (una sola vez se busca el campo)
    @Nullable
    private static GoalSelector targetSelector(Mob mob) {
        if (reflectionFailed) {
            return null;
        }
        try {
            if (targetSelectorField == null) {
                targetSelectorField = Mob.class.getDeclaredField("targetSelector");
                targetSelectorField.setAccessible(true);
            }
            return (GoalSelector) targetSelectorField.get(mob);
        } catch (ReflectiveOperationException | RuntimeException error) {
            reflectionFailed = true;
            ComfysCompanions.LOGGER.error("No se pudo acceder al selector de objetivos de los mobs; los enemigos no atacarán primero a Asha", error);
            return null;
        }
    }
}
