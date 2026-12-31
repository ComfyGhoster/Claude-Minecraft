package com.comfyghoster.comfysatmosphere.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;

// El desenfoque de detrás de los menús (ver post.Resolution)
@Mixin(GameRenderer.class)
public interface GameRendererAccessor {
    @Accessor("blurEffect")
    PostChain comfysatmosphere$blurEffect();
}
