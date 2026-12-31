package com.comfyghoster.comfysatmosphere.mixin.sodium;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.comfyghoster.comfysatmosphere.shadow.SodiumPatch;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.resources.ResourceLocation;

// Sodium carga aquí cada shader suyo: lee su código (getShaderSource) y se lo pasa a su "parser". Las sombras se añaden JUSTO en ese paso
// (SodiumPatch), cuando el código ya trae lo que le hayan metido otros mods.
// Por qué aquí y no al final de getShaderSource, como hacen Shine, Firelight, Colored Light o Chunks Fade In: allí, en cuanto un mod
// cambia el resultado, la función termina y los demás ya no llegan a ejecutarse (solo "gana" uno). Un @ModifyArg en cambio se encadena con
// los de otros mods. @Pseudo = si esa clase no existe (otra versión de Sodium la movió), este parche simplemente no se aplica y las
// sombras se quedan apagadas (SodiumPatch.ready). Sodium es obligatorio desde 2026-12-22 (neoforge.mods.toml)
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.gl.shader.ShaderLoader", remap = false)
public abstract class ShaderLoaderMixin {
    @ModifyArg(method = "loadShader", at = @At(value = "INVOKE",
            target = "Lnet/caffeinemc/mods/sodium/client/gl/shader/ShaderParser;parseShader(Ljava/lang/String;Lnet/caffeinemc/mods/sodium/client/gl/shader/ShaderConstants;)Lnet/caffeinemc/mods/sodium/client/gl/shader/ShaderParser$ParsedShader;"),
            index = 0, require = 0)
    private static String comfysatmosphere$patch(String source, @Local(argsOnly = true) ResourceLocation name) {
        String patched = SodiumPatch.patch(name, source);
        return patched != null ? patched : source;
    }
}
