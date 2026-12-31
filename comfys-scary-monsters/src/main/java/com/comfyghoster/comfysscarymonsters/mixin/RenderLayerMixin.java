package com.comfyghoster.comfysscarymonsters.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysscarymonsters.client.Bends;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.ModList;

// La ropa del ahogado y del stray es otro modelo que Minecraft vuelve a colocar por su cuenta: sin esto se quedaba con la postura normal
// mientras el cuerpo cojeaba, gateaba o corría debajo. Aquí cada pieza copia a la del cuerpo (con su codo o su rodilla doblados)
@Mixin(RenderLayer.class)
public abstract class RenderLayerMixin {
    @Inject(method = "coloredCutoutModelCopyLayerRender", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V", shift = At.Shift.AFTER))
    private static <T extends LivingEntity> void comfysscarymonsters$followBody(EntityModel<T> body, EntityModel<T> clothes, ResourceLocation texture,
            PoseStack pose, MultiBufferSource buffers, int light, T entity, float limbSwing, float limbSwingAmount, float age, float headYaw,
            float headPitch, float partialTick, int color, CallbackInfo ci) {
        if (body instanceof HumanoidModel<?> from && clothes instanceof HumanoidModel<?> to && Bends.isCurrent(entity)
                && !ModList.get().isLoaded("mobplayeranimator")) {
            Bends.dress(from, to, null);
        }
    }
}
