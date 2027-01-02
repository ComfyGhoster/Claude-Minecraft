package com.comfyghoster.comfysatlas.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfysatlas.client.BookReading;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

// Mientras un jugador lee el Atlas, "lo que lleva en la mano" es el libro, y la otra está libre: así lo siguen Minecraft y los demás mods (posturas, primera
// persona, retrato). Solo en el cliente, que es quien dibuja: el inventario y el servidor siguen con lo que lleva de verdad
@Mixin(Player.class)
public abstract class ReaderHandMixin {
    @Inject(method = "getItemBySlot", at = @At("HEAD"), cancellable = true)
    private void comfysatlas$readingHand(EquipmentSlot slot, CallbackInfoReturnable<ItemStack> info) {
        if (slot != EquipmentSlot.MAINHAND && slot != EquipmentSlot.OFFHAND) {
            return;
        }
        Player self = (Player) (Object) this;
        if (self.level() == null || !self.level().isClientSide()) {
            return;
        }
        ItemStack shown = BookReading.shown(self, slot);
        if (shown != null) {
            info.setReturnValue(shown);
        }
    }
}
