package com.comfyghoster.comfyshud.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.comfyghoster.comfyshud.PouchBag;
import com.comfyghoster.comfyshud.client.PackCreativeScreen;

import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.Slot;

// En la pestaña del inventario, el creativo coloca los huecos por su número y pondría los de la mochila encima de la barra rápida: aquí se les
// da su sitio, el del panel de cuero (PackCreativeScreen)
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativePouchSlotMixin {
    @ModifyArg(method = "selectTab", index = 2, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen$SlotWrapper;<init>(Lnet/minecraft/world/inventory/Slot;III)V"))
    private int comfyshud$pouchX(Slot slot, int index, int x, int y) {
        return slot instanceof PouchBag.PouchSlot ? PackCreativeScreen.pouchSlotX(slot.getContainerSlot()) : x;
    }

    @ModifyArg(method = "selectTab", index = 3, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen$SlotWrapper;<init>(Lnet/minecraft/world/inventory/Slot;III)V"))
    private int comfyshud$pouchY(Slot slot, int index, int x, int y) {
        return slot instanceof PouchBag.PouchSlot ? PackCreativeScreen.pouchSlotY(slot.getContainerSlot()) : y;
    }
}
