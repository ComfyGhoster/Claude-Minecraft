package com.comfyghoster.comfysatmosphere.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysatmosphere.shadow.EntityShadows;

import net.minecraft.client.renderer.entity.ItemRenderer;
import net.neoforged.fml.ModList;

// LOS OBJETOS EN LA PASADA DE SOMBRAS: para hacer las sombras de las entidades se las vuelve a dibujar desde el sol. Mods como Jacaranda
// (brillos, estelas y halos de objetos y armaduras) enganchan sus efectos al dibujo de los objetos y los guardan para dibujarlos después
// con la cámara normal: los que se apuntaban durante la pasada de sombras salían colocados según el sol y se veían FLOTANDO al lado de la
// espada o la armadura. Con Jacaranda cargado, los objetos (los de la mano, los del suelo...) no se dibujan en esa pasada: solo se pierde su
// sombrita, y sus efectos quedan pegados a ellos
@Mixin(ItemRenderer.class)
public abstract class ShadowPassExtrasMixin {
    private static Boolean comfysatmosphere$jacaranda;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0)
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
