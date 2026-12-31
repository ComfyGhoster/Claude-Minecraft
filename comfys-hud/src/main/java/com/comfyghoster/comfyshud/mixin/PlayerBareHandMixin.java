package com.comfyghoster.comfyshud.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfyshud.BareHand;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

// En la mano libre no se puede poner nada. Si algo intenta darle un objeto (quitarle la armadura a un soporte, un comando...), va al
// inventario: si se dejara pasar, machacaría el objeto de la casilla elegida, que está escondido
@Mixin(Player.class)
public abstract class PlayerBareHandMixin {
    @Inject(method = "setItemSlot", at = @At("HEAD"), cancellable = true)
    private void comfyshud$nothingInFreeHand(EquipmentSlot slot, ItemStack stack, CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (slot != EquipmentSlot.MAINHAND || !BareHand.is(self)) {
            return;
        }
        ci.cancel();
        if (!stack.isEmpty() && !self.level().isClientSide()) {
            self.getInventory().placeItemBackInInventory(stack.copy());
        }
    }
}
