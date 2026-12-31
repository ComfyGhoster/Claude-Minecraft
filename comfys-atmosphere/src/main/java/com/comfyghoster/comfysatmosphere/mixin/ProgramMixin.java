package com.comfyghoster.comfysatmosphere.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.comfyghoster.comfysatmosphere.shadow.VanillaPatch;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.shaders.Program;

// Minecraft compila aquí cada shader suyo: justo antes de dárselo a la tarjeta gráfica, a los de las entidades se les añaden las sombras
// (VanillaPatch). Es un @ModifyArg, que se encadena con lo que hagan otros mods en el mismo sitio (Shine, Colored Light, Firelight)
@Mixin(Program.class)
public abstract class ProgramMixin {
    @ModifyArg(method = "compileShaderInternal", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/platform/GlStateManager;glShaderSource(ILjava/util/List;)V"), index = 1)
    private static List<String> comfysatmosphere$shadows(List<String> source, @Local(argsOnly = true) Program.Type type,
            @Local(argsOnly = true, ordinal = 0) String name) {
        return VanillaPatch.patch(type, name, source);
    }
}
