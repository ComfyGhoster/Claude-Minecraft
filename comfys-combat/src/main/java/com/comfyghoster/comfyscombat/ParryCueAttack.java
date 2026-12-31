package com.comfyghoster.comfyscombat;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.item.ProjectileWeaponItem;

// El golpe cuerpo a cuerpo de los mobs con "cerebro" (piglins, brutos, hoglins, warden...), envuelto para AVISARLO: cuando puede golpear a un
// jugador saca el destello, y el golpe de siempre ("attack") llega Parry.cueLead() ticks después. Los demás mobs: MeleeAttackGoalMixin
public final class ParryCueAttack extends OneShot<Mob> {
    // El brazo se empieza a mover esto antes del daño (como en MeleeAttackGoalMixin)
    private static final int SWING_LEAD = 3;
    private final OneShot<Mob> attack;
    // Cuándo llega el golpe avisado (-1 = ninguno)
    private long hitAt = -1L;

    public ParryCueAttack(OneShot<Mob> attack) {
        this.attack = attack;
    }

    @Override
    public boolean trigger(ServerLevel level, Mob mob, long time) {
        LivingEntity target = mob.getBrain().getMemoryInternal(MemoryModuleType.ATTACK_TARGET) instanceof java.util.Optional<LivingEntity> memory
                ? memory.orElse(null) : null;
        if (!(target instanceof ServerPlayer) || !Config.PARRY_CUE.get()) {
            hitAt = -1L;
            return attack.trigger(level, mob, time);
        }
        int lead = Parry.cueLead();
        if (hitAt >= 0L && time <= hitAt + 1L && hitAt - time <= lead) {
            if (time < hitAt) {
                if (hitAt - time == SWING_LEAD && mob.isWithinMeleeAttackRange(target)) {
                    mob.swing(InteractionHand.MAIN_HAND);
                }
                return false;
            }
            hitAt = -1L;
            return attack.trigger(level, mob, time);
        }
        // (se avisa ya durante el final de su espera entre golpes: así no ataca más despacio que antes)
        if (mob.getBrain().getTimeUntilExpiry(MemoryModuleType.ATTACK_COOLING_DOWN) < lead && mob.isWithinMeleeAttackRange(target)
                && mob.getSensing().hasLineOfSight(target) && !mob.isHolding(stack -> stack.getItem() instanceof ProjectileWeaponItem)) {
            hitAt = time + Parry.announce(mob, target, 0);
        }
        return false;
    }
}
