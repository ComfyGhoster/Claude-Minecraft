package com.comfyghoster.comfysatmosphere.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.blaze3d.platform.Window;

// La escala de la interfaz sin recalcular su tamaño (ver post.Resolution)
@Mixin(Window.class)
public interface WindowAccessor {
    @Accessor("guiScale")
    void comfysatmosphere$setGuiScale(double scale);
}
