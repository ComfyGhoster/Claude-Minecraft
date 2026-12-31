package com.comfyghoster.comfysmovements.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfysmovements.client.CrawlAnimator;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;

// Solo en el cliente. Minecraft dibuja tumbado boca abajo a quien "nada" (getSwimAmount > 0), y gatear en tierra cuenta
// como nadar. Mientras un jugador gatea en tierra, al preguntar cuánto está nadando le decimos 0: así no lo tumba ni le
// mueve los brazos como al nadar, y CrawlAnimator lo pone a cuatro patas. Solo cambia el dibujo: su tamaño, su velocidad
// y todo lo demás siguen siendo los de gatear
@Mixin(LivingEntity.class)
public abstract class LivingEntitySwimMixin {
    @Inject(method = "getSwimAmount", at = @At("HEAD"), cancellable = true)
    private void comfysmovements$allFours(float partialTick, CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof AbstractClientPlayer player && CrawlAnimator.hidesProne(player)) {
            cir.setReturnValue(0.0f);
        }
    }
}
