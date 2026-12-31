package com.comfyghoster.comfystales.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfystales.client.CreatorHold;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;

// Detrás del creador de personaje (la primera vez) no se dibuja el mundo: el salón lo tapa todo y así la pantalla va ligera. Ver CreatorHold
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"), cancellable = true)
    private void comfystales$skipWorldWhileCreating(DeltaTracker deltaTracker, CallbackInfo ci) {
        if (CreatorHold.skipWorldRender()) {
            ci.cancel();
        }
    }
}
