package com.comfyghoster.comfysscarymonsters.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.comfyghoster.comfysscarymonsters.client.Bends;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;

// La armadura de los mobs con codos y rodillas doblados: la misma postura que el cuerpo, sin rehacer los dobleces de las piezas que no se ven
// (con una horda armada costaba más que dibujarla). Los jugadores, como siempre. Si otro mod cambia esto, se queda la copia de Minecraft
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixin {
    @WrapOperation(method = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;FFFFFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/HumanoidModel;copyPropertiesTo(Lnet/minecraft/client/model/HumanoidModel;)V"),
            require = 0)
    private void comfysscarymonsters$dress(HumanoidModel<?> body, HumanoidModel<?> armor, Operation<Void> original,
            @Local(argsOnly = true) LivingEntity entity, @Local(argsOnly = true) EquipmentSlot slot) {
        // (con Mob Player Animator, los dobleces de los mobs los pone él: la copia de siempre)
        if (entity instanceof Player || !Bends.isCurrent(entity) || ModList.get().isLoaded("mobplayeranimator")) {
            original.call(body, armor);
            return;
        }
        armor.attackTime = body.attackTime;
        armor.riding = body.riding;
        armor.young = body.young;
        armor.leftArmPose = body.leftArmPose;
        armor.rightArmPose = body.rightArmPose;
        armor.crouching = body.crouching;
        Bends.dress(body, armor, slot);
    }
}
