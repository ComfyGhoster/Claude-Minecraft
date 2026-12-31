package com.comfyghoster.comfyshud.client.mixin;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfyshud.client.FreeHand;

import net.minecraft.client.Minecraft;

// Las teclas 1-9 y el botón central eligen una casilla de verdad: se deja la mano libre (también si era la casilla de antes)
@Mixin(Minecraft.class)
public abstract class MinecraftSlotMixin {
    @Inject(method = { "handleKeybinds", "pickBlock" }, at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER,
            target = "Lnet/minecraft/world/entity/player/Inventory;selected:I"))
    private void comfyshud$realSlot(CallbackInfo ci) {
        FreeHand.release();
    }

    // (el bloque está en el inventario, fuera de la hotbar: el servidor lo trae a una casilla)
    @Inject(method = "pickBlock", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;handlePickItem(I)V"))
    private void comfyshud$fromInventory(CallbackInfo ci) {
        FreeHand.release();
    }
}
