package com.comfyghoster.comfysfirstperson.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysfirstperson.client.FirstPersonLayer;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;

// La pasada de primera persona de Player Animator dibuja tu cuerpo desde los ojos con solo los brazos visibles y sin capas (ni las de Tales).
// Al empezar a dibujarte: las piernas visibles en las patadas y, con el cuerpo de Tales, fuera las mangas de la skin. Antes de cerrar la
// pose del modelo: el cuerpo y la ropa de Tales en esas piezas y, con el cuerpo entero, la armadura y los accesorios
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    // (todas las capas del jugador: Player Animator solo deja la de la mano en primera persona; con el cuerpo entero dibujamos las demás)
    @org.spongepowered.asm.mixin.Shadow
    @org.spongepowered.asm.mixin.Final
    protected java.util.List<?> layers;

    // Propulsado con el tridente, Minecraft tumba el cuerpo y lo hace girar como un trompo: desde los ojos los brazos daban vueltas alrededor de
    // la cámara. En nuestra pasada no gira (los demás te ven girar igual)
    @ModifyExpressionValue(method = "setupRotations(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isAutoSpinAttack()Z"))
    private boolean comfysfirstperson$noSpin(boolean spinning, @Local(argsOnly = true) LivingEntity entity) {
        return spinning && !FirstPersonLayer.inOurPass(entity);
    }

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"))
    private void comfysfirstperson$parts(LivingEntity entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light,
            CallbackInfo ci) {
        FirstPersonLayer.beforeRender((LivingEntityRenderer<?, ?>) (Object) this, entity);
    }

    @Inject(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
    private void comfysfirstperson$talesBody(LivingEntity entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light,
            CallbackInfo ci) {
        FirstPersonLayer.afterModel((LivingEntityRenderer<?, ?>) (Object) this, entity, pose, buffers, light, partial, layers);
    }
}
