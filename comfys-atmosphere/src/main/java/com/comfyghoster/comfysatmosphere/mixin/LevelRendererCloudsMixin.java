package com.comfyghoster.comfysatmosphere.mixin;

import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.comfyghoster.comfysatmosphere.clouds.Clouds;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.LevelRenderer;

// Cuando están las nubes de vóxeles de Atmosphere, Minecraft no dibuja las suyas (ni Sodium, que dibuja las suyas dentro de esa misma
// llamada). Se "envuelve" la llamada en vez de cortarla a la fuerza: así no choca con otros mods que también la toquen
@Mixin(LevelRenderer.class)
public abstract class LevelRendererCloudsMixin {
    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderClouds(Lcom/mojang/blaze3d/vertex/PoseStack;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FDDD)V"),
            require = 0)
    private void comfysatmosphere$voxelClouds(LevelRenderer self, PoseStack pose, Matrix4f frustum, Matrix4f projection, float partialTick,
            double x, double y, double z, Operation<Void> original) {
        if (!Clouds.replacesVanilla()) {
            original.call(self, pose, frustum, projection, partialTick, x, y, z);
        }
    }
}
