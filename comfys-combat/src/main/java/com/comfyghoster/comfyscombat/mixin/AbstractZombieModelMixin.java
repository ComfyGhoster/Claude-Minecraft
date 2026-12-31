package com.comfyghoster.comfyscombat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfyscombat.client.DuelClient;

import net.minecraft.client.model.AbstractZombieModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.monster.Monster;

// El duelo con los zombis: al acabar de colocar sus piezas, se les pone encima la pose del golpe, la guardia o el esquive que lleven (DuelClient)
@Mixin(AbstractZombieModel.class)
public abstract class AbstractZombieModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/monster/Monster;FFFFF)V", at = @At("TAIL"))
    private void comfyscombat$duelPose(Monster entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
            float headPitch, CallbackInfo ci) {
        DuelClient.apply((HumanoidModel<?>) (Object) this, entity.getId());
    }
}
