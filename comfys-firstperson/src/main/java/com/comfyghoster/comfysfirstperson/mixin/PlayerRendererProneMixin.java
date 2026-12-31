package com.comfyghoster.comfysfirstperson.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysfirstperson.client.FirstPersonLayer;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.Pose;

// NADANDO y GATEANDO en primera persona: Minecraft tumba el cuerpo entero (lo gira 90 grados) y, desde los ojos, los brazos acababan detrás
// o debajo de la cámara. En nuestra pasada de primera persona: 1) no se tumba (los brazos se colocan con nuestro encuadre de nado o de gateo)
// y 2) el cuerpo, ahora de pie, se BAJA lo que bajaron los ojos (tumbado la cámara está a 0,4 bloques del suelo, no a 1,62): si no, los
// hombros quedaban más de un bloque por encima de la cámara y no se veía ninguna mano
@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererProneMixin {
    // (ModifyExpressionValue y no Redirect: así caben también los parches de otros mods en el mismo sitio)
    @ModifyExpressionValue(method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/AbstractClientPlayer;getSwimAmount(F)F"))
    private float comfysfirstperson$noProne(float amount, @Local(argsOnly = true) AbstractClientPlayer player) {
        return amount > 0.0f && FirstPersonLayer.inOurPass(player) ? 0.0f : amount;
    }

    // Planeando con élitros, lo mismo: Minecraft tumba el cuerpo hacia delante y los brazos quedaban fuera de la vista o pegados a la cámara
    @ModifyExpressionValue(method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/AbstractClientPlayer;isFallFlying()Z"))
    private boolean comfysfirstperson$noGlide(boolean gliding, @Local(argsOnly = true) AbstractClientPlayer player) {
        return gliding && !FirstPersonLayer.inOurPass(player);
    }

    @Inject(method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
            at = @At("TAIL"))
    private void comfysfirstperson$lower(AbstractClientPlayer player, PoseStack pose, float bob, float yaw, float partial, float scale,
            CallbackInfo ci) {
        if (!FirstPersonLayer.inOurPass(player)) {
            return;
        }
        float drop = com.comfyghoster.comfysfirstperson.client.CrawlHands.proneDrop(player, partial);
        if (drop > 0.05f) {
            pose.translate(0.0f, -drop, 0.0f);
        }
    }
}
