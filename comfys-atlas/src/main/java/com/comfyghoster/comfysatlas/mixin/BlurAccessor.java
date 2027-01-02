package com.comfyghoster.comfysatlas.mixin;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;

// El desenfoque de los menús de Minecraft, para usarlo con la fuerza que toque en cada momento (AtlasScreen)
@Mixin(GameRenderer.class)
public interface BlurAccessor {
    @Accessor("blurEffect")
    @Nullable
    PostChain comfysatlas$blur();
}
