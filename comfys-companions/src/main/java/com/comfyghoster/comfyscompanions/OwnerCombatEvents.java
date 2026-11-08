package com.comfyghoster.comfyscompanions;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

// Avisa a Asha en el mismo instante en que pasa algo con su dueño, sin esperar a que ella lo descubra mirando:
// - Su dueño golpea a algo (con la espada, un arco, un hacha de Better Combat...): si es un enemigo, se une al combate.
// - Algo golpea a su dueño: se lanza contra el que lo ataca.
// - Un enemigo pone la mira en su dueño (todavía sin golpearlo): se adelanta a él.
// Se escucha con prioridad baja y aunque otro mod cancele el evento después: lo que cuenta es que lo atacaste o lo intentaron
@EventBusSubscriber(modid = ComfysCompanions.MODID)
public final class OwnerCombatEvents {
    private OwnerCombatEvents() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }
        LivingEntity victim = event.getEntity();
        if (victim instanceof ServerPlayer owner) {
            // Algo ataca a un jugador: si su compañera está con él, lo defiende
            if (event.getSource().getEntity() instanceof LivingEntity attacker && !(attacker instanceof Player)) {
                CompanionManager.onOwnerThreatened(owner, attacker);
            }
            return;
        }
        if (event.getSource().getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
            CompanionManager.onOwnerAttacked(player, victim);
        }
    }

    // El dueño salta: si salta varias veces seguidas sin moverse, Asha lo imita
    @SubscribeEvent
    static void onJump(LivingEvent.LivingJumpEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
            CompanionManager.onOwnerJumped(player);
        }
    }

    // Asha mata a un enemigo: lo celebra (a veces)
    @SubscribeEvent
    static void onDeath(LivingDeathEvent event) {
        if (!event.getEntity().level().isClientSide() && event.getEntity() instanceof Enemy
                && event.getSource().getEntity() instanceof CompanionEntity asha) {
            asha.onKill();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onTarget(LivingChangeTargetEvent event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }
        if (event.getEntity() instanceof Mob mob && event.getNewAboutToBeSetTarget() instanceof ServerPlayer owner) {
            CompanionManager.onOwnerThreatened(owner, mob);
        }
    }
}
