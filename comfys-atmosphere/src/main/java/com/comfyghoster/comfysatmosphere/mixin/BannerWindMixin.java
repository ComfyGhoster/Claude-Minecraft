package com.comfyghoster.comfysatmosphere.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysatmosphere.GameClock;
import com.comfyghoster.comfysatmosphere.wind.WindField;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BannerRenderer;
import net.minecraft.world.level.block.entity.BannerBlockEntity;

// LAS BANDERAS ondean con el viento de verdad: justo antes de pintar la tela, se levanta lo que empuje el aire en ese sitio
@Mixin(BannerRenderer.class)
public abstract class BannerWindMixin {
    @Shadow
    @Final
    private ModelPart flag;

    @Inject(method = "render(Lnet/minecraft/world/level/block/entity/BannerBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/blockentity/BannerRenderer;renderPatterns(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/client/model/geom/ModelPart;Lnet/minecraft/client/resources/model/Material;ZLnet/minecraft/world/item/DyeColor;Lnet/minecraft/world/level/block/entity/BannerPatternLayers;)V"),
            require = 0)
    private void comfysatmosphere$wave(BannerBlockEntity banner, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay,
            CallbackInfo ci) {
        if (banner.getLevel() != null) {
            flag.xRot -= WindField.bannerLift(banner.getBlockPos(), GameClock.millis() % 3_600_000L / 1000.0f);
        }
    }
}
