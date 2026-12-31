package com.comfyghoster.comfysatmosphere.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.PostChain;

// Los efectos de Minecraft que trabajan al tamaño del mundo (ver post.Resolution)
@Mixin(LevelRenderer.class)
public interface LevelRendererAccessor {
    @Accessor("entityEffect")
    PostChain comfysatmosphere$entityEffect();

    @Accessor("transparencyChain")
    PostChain comfysatmosphere$transparencyChain();
}
