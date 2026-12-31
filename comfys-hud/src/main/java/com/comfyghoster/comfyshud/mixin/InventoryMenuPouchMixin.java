package com.comfyghoster.comfyshud.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfyshud.PouchBag;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

// Mayúsculas + clic: de la mochila al inventario ya lo hace Minecraft. Al revés, lo que no cabe donde iría siempre (la barra rápida o la parte
// de arriba están llenas) se guarda en la mochila, si está a la vista (PouchBag.open)
@Mixin(InventoryMenu.class)
public abstract class InventoryMenuPouchMixin extends AbstractContainerMenu {
    protected InventoryMenuPouchMixin(MenuType<?> type, int containerId) {
        super(type, containerId);
    }

    @Inject(method = "quickMoveStack", at = @At("RETURN"), cancellable = true)
    private void comfyshud$intoPouch(Player player, int index, CallbackInfoReturnable<ItemStack> cir) {
        if (index < 9 || index > 44 || !cir.getReturnValue().isEmpty()) {
            return;
        }
        Slot slot = slots.get(index);
        int first = PouchBag.firstSlot((InventoryMenu) (Object) this);
        if (first < 0 || !slot.hasItem() || !PouchBag.of(player).open) {
            return;
        }
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        if (!moveItemStackTo(stack, first, first + PouchBag.SIZE, false)) {
            return;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY, before);
        } else {
            slot.setChanged();
        }
        slot.onTake(player, stack);
        cir.setReturnValue(before);
    }
}
