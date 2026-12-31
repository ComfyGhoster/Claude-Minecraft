package com.comfyghoster.comfyscombat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfyscombat.ParryCueAttack;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.MeleeAttack;
import net.minecraft.world.entity.ai.behavior.OneShot;

// El ataque de los piglins, hoglins y demás mobs con "cerebro": se envuelve para que avise antes de golpear (ParryCueAttack)
@Mixin(MeleeAttack.class)
public abstract class MeleeAttackMixin {
    @Inject(method = "create", at = @At("RETURN"), cancellable = true)
    private static void comfyscombat$announce(int cooldown, CallbackInfoReturnable<OneShot<Mob>> cir) {
        cir.setReturnValue(new ParryCueAttack(cir.getReturnValue()));
    }
}
