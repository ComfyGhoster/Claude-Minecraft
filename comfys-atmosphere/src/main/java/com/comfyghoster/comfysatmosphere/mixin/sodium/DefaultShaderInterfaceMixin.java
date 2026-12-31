package com.comfyghoster.comfysatmosphere.mixin.sodium;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysatmosphere.shadow.SodiumPatch;

// Justo después de que Sodium prepare su shader del terreno para dibujar, se le pasan el mapa de sombras y sus datos
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.shader.DefaultShaderInterface", remap = false)
public abstract class DefaultShaderInterfaceMixin {
    @Inject(method = "setupState", at = @At("RETURN"), require = 0)
    private void comfysatmosphere$shadows(CallbackInfo ci) {
        SodiumPatch.applyUniforms();
    }
}
