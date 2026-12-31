package com.comfyghoster.comfystales.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfystales.client.FaceSkins;

import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;

// Quien eligió una cara de Minecraft al crear su personaje lleva esa cabeza en su skin (FaceSkins), para todo el que pregunte por ella
@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void comfystales$minecraftFace(CallbackInfoReturnable<PlayerSkin> cir) {
        PlayerSkin skin = cir.getReturnValue();
        PlayerSkin chosen = FaceSkins.of((AbstractClientPlayer) (Object) this, skin);
        if (chosen != skin) {
            cir.setReturnValue(chosen);
        }
    }
}
