package com.comfyghoster.comfysmonitor.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysmonitor.core.EntityStats;
import com.comfyghoster.comfysmonitor.core.Monitor;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.world.level.block.entity.BlockEntity;

// Cronómetro del DIBUJO de cada bloque con datos (cofres, carteles, máquinas de otros mods...)
@Mixin(BlockEntityRenderDispatcher.class)
public abstract class BlockEntityRenderDispatcherMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void comfysmonitor$start(BlockEntity blockEntity, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource,
            CallbackInfo ci) {
        if (Monitor.detail) {
            EntityStats.blockRenderStart();
        }
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void comfysmonitor$end(BlockEntity blockEntity, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource,
            CallbackInfo ci) {
        if (Monitor.detail) {
            try {
                EntityStats.blockRenderEnd(blockEntity.getType());
            } catch (Throwable ignored) {
                // (medir nunca debe romper el dibujo)
            }
        }
    }
}
