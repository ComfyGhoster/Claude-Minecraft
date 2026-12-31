package com.comfyghoster.comfysmonitor.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysmonitor.core.EntityStats;
import com.comfyghoster.comfysmonitor.core.Monitor;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;

// Cronómetro del DIBUJO de cada entidad: se pone en marcha al empezar (HEAD) y se para al acabar (RETURN).
// Si el monitor no mira con detalle, no hace nada (solo una comprobación)
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void comfysmonitor$start(Entity entity, double x, double y, double z, float rotationYaw, float partialTicks, PoseStack poseStack,
            MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        if (Monitor.detail) {
            EntityStats.entityRenderStart();
        }
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void comfysmonitor$end(Entity entity, double x, double y, double z, float rotationYaw, float partialTicks, PoseStack poseStack,
            MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        if (Monitor.detail) {
            try {
                EntityStats.entityRenderEnd(entity.getType());
            } catch (Throwable ignored) {
                // (medir nunca debe romper el dibujo)
            }
        }
    }
}
