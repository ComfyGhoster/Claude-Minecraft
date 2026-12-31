package com.comfyghoster.comfysatmosphere.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysatmosphere.shadow.EntityShadows;

import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.neoforged.fml.ModList;

// Lo mismo que ShadowPassExtrasMixin con las ARMADURAS puestas (Jacaranda también les pone brillos y contornos): con Jacaranda cargado no
// se dibujan en la pasada de sombras (la sombra del cuerpo sigue; solo se pierde el bulto de la armadura en ella)
@Mixin(HumanoidArmorLayer.class)
public abstract class ShadowPassArmorMixin {
    // (se mira una sola vez: esto se llama por cada armadura en cada fotograma de sombras)
    private static Boolean comfysatmosphere$jacaranda;

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void comfysatmosphere$skipInShadowPass(CallbackInfo ci) {
        if (EntityShadows.isRendering() && comfysatmosphere$withJacaranda()) {
            ci.cancel();
        }
    }

    private static boolean comfysatmosphere$withJacaranda() {
        if (comfysatmosphere$jacaranda == null) {
            comfysatmosphere$jacaranda = ModList.get().isLoaded("jacaranda");
        }
        return comfysatmosphere$jacaranda;
    }
}
