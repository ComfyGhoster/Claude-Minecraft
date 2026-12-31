package com.comfyghoster.comfysmonitor.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.renderer.texture.TextureAtlas;

// Para el informe de las recargas: el tamaño de cada atlas de texturas (ancho, alto y niveles de mipmap)
@Mixin(TextureAtlas.class)
public interface TextureAtlasAccessor {
    @Accessor("width")
    int comfysmonitor$width();

    @Accessor("height")
    int comfysmonitor$height();

    @Accessor("mipLevel")
    int comfysmonitor$mipLevel();
}
