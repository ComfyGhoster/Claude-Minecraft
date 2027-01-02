package com.comfyghoster.comfyscombat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfyscombat.StuckTrident;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ThrownTridentRenderer;
import net.minecraft.world.entity.projectile.ThrownTrident;

// El tridente clavado vibra desde la punta (al clavarse y antes de soltarse)
@Mixin(ThrownTridentRenderer.class)
public abstract class ThrownTridentRendererMixin {
    @Inject(method = "render(Lnet/minecraft/world/entity/projectile/ThrownTrident;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/TridentModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V"))
    private void comfyscombat$wobble(ThrownTrident trident, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
            CallbackInfo ci) {
        StuckTrident stuck = (StuckTrident) trident;
        float wobble = stuck.comfyscombat$wobble(partialTick);
        float droop = stuck.comfyscombat$droop(partialTick);
        if (wobble != 0.0f || droop != 0.0f) {
            pose.mulPose(Axis.ZP.rotationDegrees(wobble + droop));
            pose.mulPose(Axis.XP.rotationDegrees(wobble * 0.4f));
        }
    }
}
