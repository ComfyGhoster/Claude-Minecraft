package com.comfyghoster.comfysmovements.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysmovements.client.TridentJump;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

// Justo antes de dibujar lo que lleva en la mano: si está saltando con el tridente clavado, lo orienta hacia el punto donde se clavó (TridentJump.aim).
// (priority alta: después de lo que le hagan las animaciones al objeto)
@Mixin(value = ItemInHandLayer.class, priority = 2000)
public class TridentPlantMixin {
    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void comfysmovements$aimTrident(LivingEntity entity, ItemStack stack, ItemDisplayContext context, HumanoidArm arm, PoseStack poseStack,
            MultiBufferSource buffers, int light, CallbackInfo ci) {
        TridentJump.aim(entity, arm, poseStack);
    }
}
