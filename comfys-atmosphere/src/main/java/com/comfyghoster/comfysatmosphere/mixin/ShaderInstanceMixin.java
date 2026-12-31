package com.comfyghoster.comfysatmosphere.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysatmosphere.shadow.ShadowUniforms;

import net.minecraft.client.renderer.ShaderInstance;

// Cada vez que Minecraft pone en uso uno de sus shaders: si es de los parcheados (VanillaPatch), se le pasan los datos de las sombras.
// Dónde va cada dato se busca una sola vez por shader
@Mixin(ShaderInstance.class)
public abstract class ShaderInstanceMixin {
    @Shadow
    public abstract int getId();

    @Unique
    private ShadowUniforms.Locations comfysatmosphere$shadows;
    @Unique
    private boolean comfysatmosphere$looked;
    // (los de las luces dinámicas: el color de su luz en las entidades)
    @Unique
    private int[] comfysatmosphere$dynLight;
    // (los de la sombra de las nubes: también oscurece a las entidades y a la mano)
    @Unique
    private int[] comfysatmosphere$cloudShadow;

    @Inject(method = "apply", at = @At("TAIL"))
    private void comfysatmosphere$shadows(CallbackInfo ci) {
        if (!comfysatmosphere$looked) {
            comfysatmosphere$looked = true;
            comfysatmosphere$shadows = ShadowUniforms.Locations.of(getId());
            comfysatmosphere$dynLight = com.comfyghoster.comfysatmosphere.glow.DynamicLights.locate(getId());
            comfysatmosphere$cloudShadow = com.comfyghoster.comfysatmosphere.clouds.CloudShadows.locate(getId());
        }
        ShadowUniforms.upload(comfysatmosphere$shadows);
        com.comfyghoster.comfysatmosphere.glow.DynamicLights.uploadEntity(comfysatmosphere$dynLight,
                com.comfyghoster.comfysatmosphere.shadow.ShadowMap.inLevel());
        com.comfyghoster.comfysatmosphere.clouds.CloudShadows.uploadTo(comfysatmosphere$cloudShadow, true);
    }
}
