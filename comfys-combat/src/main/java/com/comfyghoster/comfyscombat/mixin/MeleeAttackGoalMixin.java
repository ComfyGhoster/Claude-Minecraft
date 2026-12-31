package com.comfyghoster.comfyscombat.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfyscombat.BladeLock;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Fencing;
import com.comfyghoster.comfyscombat.ModEffects;
import com.comfyghoster.comfyscombat.Parry;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;

// El ataque cuerpo a cuerpo de los mobs de Minecraft (zombis, vindicadores, piglins, esqueletos con espada...), en el servidor:
// - AVISO DEL PARRY: el golpe se anuncia con un destello en su arma justo cuando empieza la ventana del parry (Parry.cue). Si iba a golpear
//   en el mismo instante en que te alcanza (sin aviso posible), espera ese instante primero: así cada golpe se ve venir
// - con las hojas trabadas o aturdido no golpea
// - apunta cuándo golpea (la esgrima: recién atacado, su hoja no para; Fencing.noteAttack)
@Mixin(MeleeAttackGoal.class)
public abstract class MeleeAttackGoalMixin {
    @Shadow
    @Final
    protected PathfinderMob mob;

    @Shadow
    private int ticksUntilNextAttack;

    @Unique
    private int comfyscombat$cuedAt = -1000;

    // Ticks antes del daño en que el mob empieza a mover el brazo (Minecraft hace las dos cosas a la vez: el golpe dolía antes de verse).
    // 3 = la mitad del balanceo: el daño cae con el brazo abajo, y el balanceo de Minecraft de ese momento no lo reinicia
    @Unique
    private static final int comfyscombat$SWING_LEAD = 3;

    @Shadow
    protected abstract boolean canPerformAttack(LivingEntity entity);

    // Minecraft da el ataque por terminado en cuanto el mob llega junto a ti, y tarda hasta un segundo en empezar otro: con un golpe ya
    // avisado, sigue hasta darlo (si no, salía el destello y no pegaba)
    @Inject(method = "canContinueToUse", at = @At("HEAD"), cancellable = true)
    private void comfyscombat$finishAnnounced(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        if (mob.tickCount - comfyscombat$cuedAt <= Parry.cueLead() + 1 && mob.getTarget() instanceof ServerPlayer player && player.isAlive()
                && !player.isCreative() && !player.isSpectator()) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "checkAndPerformAttack", at = @At("HEAD"), cancellable = true)
    private void comfyscombat$beforeAttack(LivingEntity target, CallbackInfo ci) {
        if (BladeLock.involved(mob) || mob.hasEffect(ModEffects.STUNNED)) {
            ci.cancel();
            return;
        }
        if (ticksUntilNextAttack == comfyscombat$SWING_LEAD && mob.isWithinMeleeAttackRange(target) && mob.getSensing().hasLineOfSight(target)) {
            mob.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        }
        if (!(target instanceof ServerPlayer player) || !Config.PARRY_CUE.get()) {
            return;
        }
        int lead = Parry.cueLead();
        // El aviso vale para el golpe de justo después. Si entonces no te alcanzaba, caduca: el siguiente golpe vuelve a avisar (antes llegaba
        // un segundo más tarde y sin destello)
        if (mob.tickCount - comfyscombat$cuedAt <= lead + 1) {
            return;
        }
        if (ticksUntilNextAttack <= lead && mob.isWithinMeleeAttackRange(target) && mob.getSensing().hasLineOfSight(target)) {
            comfyscombat$cuedAt = mob.tickCount;
            ticksUntilNextAttack = lead;
            Parry.cue(mob, player, lead);
            ci.cancel();
        }
    }

    @Inject(method = "checkAndPerformAttack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/PathfinderMob;doHurtTarget(Lnet/minecraft/world/entity/Entity;)Z"))
    private void comfyscombat$attacking(LivingEntity target, CallbackInfo ci) {
        comfyscombat$cuedAt = -1000;
        Fencing.noteAttack(mob);
    }
}
