package com.comfyghoster.comfysmovements.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysmovements.client.PunchyCompat;
import com.comfyghoster.comfysmovements.client.SwimAnimator;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;

// Punchy Moves pone a 0 la "cantidad de nado" al dibujar a quien nada rápido (para tumbarlo él con su propia animación). Si la animación
// de nado de Comfy's Movements es la que lo anima, nadie lo tumba y se dibuja de pie. Aquí se le pone el mismo giro que haría Minecraft
// (tumbado boca abajo, siguiendo hacia donde mira). Solo cuando Punchy lo habría anulado, para no girarlo dos veces
@Mixin(PlayerRenderer.class)
public abstract class PunchySwimLeanMixin {
    @Inject(method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
            at = @At("RETURN"))
    private void comfysmovements$lean(AbstractClientPlayer player, PoseStack pose, float ageInTicks, float yaw, float partialTick,
            float scale, CallbackInfo ci) {
        if (!PunchyCompat.zeroesSwimLean() || player.isFallFlying() || !player.isVisuallySwimming() || !player.isInWater()
                || !SwimAnimator.isAnimating(player)) {
            return;
        }
        float amount = player.getSwimAmount(partialTick);
        if (amount <= 0.0F) {
            return;
        }
        float target = -90.0F - player.getViewXRot(partialTick);
        pose.mulPose(Axis.XP.rotationDegrees(net.minecraft.util.Mth.lerp(amount, 0.0F, target)));
        pose.translate(0.0F, -1.0F, 0.3F);
    }
}
