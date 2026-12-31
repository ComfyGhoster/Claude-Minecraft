package com.comfyghoster.comfysatmosphere.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.blaze3d.pipeline.RenderTarget;

// Para cambiar las imágenes que lleva puestas el lienzo principal (ver post.Resolution)
@Mixin(RenderTarget.class)
public interface RenderTargetAccessor {
    @Accessor("colorTextureId")
    void comfysatmosphere$setColor(int id);

    @Accessor("depthBufferId")
    void comfysatmosphere$setDepth(int id);
}
