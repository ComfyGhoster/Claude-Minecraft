package com.comfyghoster.comfyshud.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfyshud.PouchBag;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.GameRules;

// Al morir, lo de la mochila cae al suelo con el resto del inventario (y con las mismas reglas: keepInventory lo conserva, y lo que tiene la
// maldición de desaparición se pierde)
@Mixin(Player.class)
public abstract class PlayerPouchMixin {
    @Inject(method = "dropEquipment", at = @At("TAIL"))
    private void comfyshud$dropPouch(CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (self.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY)) {
            return;
        }
        for (ItemStack stack : PouchBag.of(self).removeAllItems()) {
            if (!EnchantmentHelper.has(stack, EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP)) {
                self.drop(stack, true, false);
            }
        }
    }
}
