package com.comfyghoster.comfysthoughts.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysthoughts.ToolBrokenPayload;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.network.PacketDistributor;

// Un Mixin "engancha" código nuestro al principio de un método de Minecraft.
// onEquippedItemBroken es el método que Minecraft llama en el servidor justo cuando un objeto equipado
// (herramienta, arma, escudo, armadura) llega a 0 de durabilidad y se rompe. El evento oficial de NeoForge
// (PlayerDestroyItemEvent) NO se dispara en estos casos en 1.21.1, por eso usamos este punto.
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "onEquippedItemBroken", at = @At("HEAD"))
    private void comfysthoughts$onItemBroken(Item item, EquipmentSlot slot, CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player) {
            boolean armor = slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR;
            PacketDistributor.sendToPlayer(player, new ToolBrokenPayload(armor));
        }
    }
}
