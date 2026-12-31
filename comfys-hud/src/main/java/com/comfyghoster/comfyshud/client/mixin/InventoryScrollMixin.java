package com.comfyghoster.comfyshud.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfyshud.client.FreeHand;

import net.minecraft.world.entity.player.Inventory;

// La rueda pasa también por la mano libre (client/FreeHand)
@Mixin(Inventory.class)
public abstract class InventoryScrollMixin {
    @Inject(method = "swapPaint", at = @At("HEAD"), cancellable = true)
    private void comfyshud$freeHand(double step, CallbackInfo ci) {
        if (FreeHand.scroll((Inventory) (Object) this, step)) {
            ci.cancel();
        }
    }
}
