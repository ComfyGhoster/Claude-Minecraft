package com.comfyghoster.comfysatmosphere.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysatmosphere.shadow.EntityShadows;
import com.comfyghoster.comfysatmosphere.water.Swell;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelReader;

// La sombra redonda de siempre debajo de los mobs: sobra cuando ya hacen su sombra de verdad (Minecraft solo la pone hasta 16 bloques, y
// las sombras de las entidades llegan a 24)
// Y el oleaje: lo que flota se dibuja a la altura de la ola (Swell)
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/EntityRenderer;render(Lnet/minecraft/world/entity/Entity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private <E extends Entity> void comfysatmosphere$swell(E entity, double x, double y, double z, float yaw, float partialTicks, PoseStack poseStack,
            MultiBufferSource buffer, int light, CallbackInfo ci) {
        // (los muñecos de las interfaces se dibujan justo en 0, 0, 0)
        if (x != 0.0 || y != 0.0 || z != 0.0) {
            Swell.place(entity, partialTicks, poseStack);
        }
    }

    @Inject(method = "renderShadow", at = @At("HEAD"), cancellable = true)
    private static void comfysatmosphere$noBlob(PoseStack poseStack, MultiBufferSource buffer, Entity entity, float weight, float partialTicks,
            LevelReader level, float size, CallbackInfo ci) {
        if (EntityShadows.active()) {
            ci.cancel();
        }
    }
}
