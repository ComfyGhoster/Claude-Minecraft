package com.comfyghoster.comfyscamera.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfyscamera.client.CameraHandoff;
import com.comfyghoster.comfyscamera.client.ShoulderCamera;
import com.comfyghoster.comfyscamera.client.ViewTransition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;

// Con la cámara al hombro muy cerca del personaje (contra una pared), su cuerpo se dibuja semitransparente
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Unique
    private static final String RENDER = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    @Unique
    private static boolean comfyscamera$fading;

    // Lo visible del cuerpo ahora: al hombro, según lo cerca que está la cámara; en el vuelo del traspaso, según lo que queda hasta la cabeza
    @Unique
    private static float comfyscamera$alphaNow() {
        float a = ShoulderCamera.isManaged() ? ShoulderCamera.alpha() : 1.0f;
        return Math.min(Math.min(a, CameraHandoff.bodyAlpha()), ViewTransition.bodyAlpha());
    }

    @Inject(method = RENDER, at = @At("HEAD"))
    private void comfyscamera$start(LivingEntity entity, float yaw, float partialTicks, PoseStack pose, MultiBufferSource buffer, int light,
            CallbackInfo ci) {
        // (también durante el vuelo del traspaso hacia la primera persona: el cuerpo se desvanece al llegar a la cabeza)
        comfyscamera$fading = ShoulderCamera.inLevel() && entity == Minecraft.getInstance().player && comfyscamera$alphaNow() < 0.99f
                && !entity.isInvisible();
    }

    @SuppressWarnings({ "rawtypes", "unchecked" })
    @WrapOperation(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;getRenderType(Lnet/minecraft/world/entity/LivingEntity;ZZZ)Lnet/minecraft/client/renderer/RenderType;"))
    private RenderType comfyscamera$renderType(LivingEntityRenderer renderer, LivingEntity entity, boolean bodyVisible, boolean translucent,
            boolean glowing, Operation<RenderType> original) {
        if (comfyscamera$fading && bodyVisible) {
            return RenderType.itemEntityTranslucentCull(renderer.getTextureLocation(entity));
        }
        return original.call(renderer, entity, bodyVisible, translucent, glowing);
    }

    @ModifyArg(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"),
            index = 4)
    private int comfyscamera$alpha(int color) {
        if (!comfyscamera$fading) {
            return color;
        }
        int a = Math.round(comfyscamera$alphaNow() * 255.0f);
        return (a << 24) | (color & 0x00FFFFFF);
    }
}
