package com.comfyghoster.comfyshud.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

// "addSlot" es un método protegido (solo lo pueden usar los propios menús): esto nos deja llamarlo para añadir los huecos de la mochila
@Mixin(AbstractContainerMenu.class)
public interface MenuAccessor {
    @Invoker("addSlot")
    Slot comfyshud$addSlot(Slot slot);
}
