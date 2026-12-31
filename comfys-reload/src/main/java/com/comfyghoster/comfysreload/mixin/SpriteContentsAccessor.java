package com.comfyghoster.comfysreload.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.renderer.texture.SpriteContents;

// La imagen original de un sprite es "final" (no se puede cambiar); @Mutable lo permite. Hace falta porque al cambiar la textura
// de un sprite se cierra la imagen vieja, y la original tiene que apuntar a la nueva (se usa para saber si un píxel es transparente)
@Mixin(SpriteContents.class)
public interface SpriteContentsAccessor {
    @Mutable
    @Accessor("originalImage")
    void comfysreload$setOriginalImage(NativeImage image);
}
