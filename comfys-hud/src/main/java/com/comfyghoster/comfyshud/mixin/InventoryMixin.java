package com.comfyghoster.comfyshud.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfyshud.BareHand;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

// Con la mano libre (BareHand), la mano principal está vacía para todo: atacar, picar, usar, tirar...
@Mixin(Inventory.class)
public abstract class InventoryMixin implements BareHand {
    @Unique
    private boolean comfyshud$bare;

    @Override
    public boolean comfyshud$isBare() {
        return comfyshud$bare;
    }

    @Override
    public void comfyshud$setBare(boolean bare) {
        comfyshud$bare = bare;
    }

    @Inject(method = "getSelected", at = @At("HEAD"), cancellable = true)
    private void comfyshud$emptyHand(CallbackInfoReturnable<ItemStack> cir) {
        if (comfyshud$bare) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }

    // (Minecraft mira aquí la casilla directamente, sin pasar por getSelected)
    @Inject(method = "getDestroySpeed", at = @At("HEAD"), cancellable = true)
    private void comfyshud$emptyHandSpeed(BlockState state, CallbackInfoReturnable<Float> cir) {
        if (comfyshud$bare) {
            cir.setReturnValue(1.0f);
        }
    }

    // El objeto de la casilla elegida no se entera de que "está en la mano"
    @ModifyArg(method = "tick", index = 3, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;inventoryTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;IZ)V"))
    private boolean comfyshud$notHeld(boolean held) {
        return held && !comfyshud$bare;
    }

    // Coger un bloque con el botón central elige una casilla de verdad
    @Inject(method = { "setPickedItem", "pickSlot" }, at = @At("HEAD"))
    private void comfyshud$pick(CallbackInfo ci) {
        comfyshud$bare = false;
    }
}
