package com.comfyghoster.comfysmonitor.mixin;

import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;

// Para el informe de las recargas: la lista de todas las texturas cargadas (Minecraft la guarda sin dar acceso)
@Mixin(TextureManager.class)
public interface TextureManagerAccessor {
    @Accessor("byPath")
    Map<ResourceLocation, AbstractTexture> comfysmonitor$byPath();
}
