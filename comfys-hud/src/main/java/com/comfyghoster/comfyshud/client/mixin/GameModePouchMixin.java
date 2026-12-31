package com.comfyghoster.comfyshud.client.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfyshud.PouchBag;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

// En creativo, los cambios en los huecos de la mochila van con nuestro propio aviso (PouchBag.CreativeSet): el de Minecraft no los admite
@Mixin(MultiPlayerGameMode.class)
public abstract class GameModePouchMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(method = "handleCreativeModeItemAdd", at = @At("HEAD"), cancellable = true)
    private void comfyshud$pouch(ItemStack stack, int slotId, CallbackInfo ci) {
        if (slotId < 46 || minecraft.player == null) {
            return;
        }
        int first = PouchBag.firstSlot(minecraft.player.inventoryMenu);
        if (first < 0 || slotId < first || slotId >= first + PouchBag.SIZE) {
            return;
        }
        if (minecraft.player.isCreative()) {
            PacketDistributor.sendToServer(new PouchBag.CreativeSet(slotId - first, stack.copy()));
        }
        ci.cancel();
    }
}
