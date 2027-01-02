package com.comfyghoster.comfyscombat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfyscombat.client.OutlineOcclusion;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;

// Las manos ya están dibujadas y el contorno de los enemigos aún no se ha pegado encima: se borra donde haya mano u objeto (OutlineOcclusion)
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderItemInHand(Lnet/minecraft/client/Camera;FLorg/joml/Matrix4f;)V", shift = At.Shift.AFTER))
    private void comfyscombat$handsOverOutline(DeltaTracker delta, CallbackInfo ci) {
        OutlineOcclusion.behindHands();
    }
}
