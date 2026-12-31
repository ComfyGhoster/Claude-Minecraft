package com.comfyghoster.comfysatmosphere.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysatmosphere.shadow.EntityShadows;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelReader;

// La sombra redonda de siempre debajo de los mobs: sobra cuando ya hacen su sombra de verdad (Minecraft solo la pone hasta 16 bloques, y
// las sombras de las entidades llegan a 24)
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Inject(method = "renderShadow", at = @At("HEAD"), cancellable = true)
    private static void comfysatmosphere$noBlob(PoseStack poseStack, MultiBufferSource buffer, Entity entity, float weight, float partialTicks,
            LevelReader level, float size, CallbackInfo ci) {
        if (EntityShadows.active()) {
            ci.cancel();
        }
    }
}
