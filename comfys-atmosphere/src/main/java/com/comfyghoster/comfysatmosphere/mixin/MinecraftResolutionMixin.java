package com.comfyghoster.comfysatmosphere.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysatmosphere.post.Resolution;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;

import net.minecraft.client.Minecraft;

// LA RESOLUCIÓN 3D con las interfaces incluidas: el fotograma entero se dibuja más pequeño y se amplía al llevarlo a la ventana. Y avisa
// cuando la ventana cambia de tamaño. Ver post.Resolution
@Mixin(Minecraft.class)
public abstract class MinecraftResolutionMixin {
    @Inject(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;bindWrite(Z)V", ordinal = 0))
    private void comfysatmosphere$beginFrame(CallbackInfo ci) {
        Resolution.beginFrame((Minecraft) (Object) this);
    }

    @WrapOperation(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;blitToScreen(II)V"))
    private void comfysatmosphere$endFrame(RenderTarget main, int width, int height, Operation<Void> original) {
        if (!Resolution.endFrame((Minecraft) (Object) this)) {
            original.call(main, width, height);
        }
    }

    @Inject(method = "resizeDisplay", at = @At("HEAD"))
    private void comfysatmosphere$beforeResize(CallbackInfo ci) {
        Resolution.beforeResize((Minecraft) (Object) this);
    }

    @Inject(method = "resizeDisplay", at = @At("TAIL"))
    private void comfysatmosphere$afterResize(CallbackInfo ci) {
        Resolution.afterResize((Minecraft) (Object) this);
    }
}
