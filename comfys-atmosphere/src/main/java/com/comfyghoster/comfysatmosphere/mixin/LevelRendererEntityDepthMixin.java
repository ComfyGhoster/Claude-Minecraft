package com.comfyghoster.comfysatmosphere.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysatmosphere.post.OpaqueDepth;

import net.minecraft.client.renderer.LevelRenderer;

// LA PROFUNDIDAD CON ENTIDADES (para la niebla de debajo del agua): se copia justo ANTES de dibujar el agua y lo translúcido del terreno.
// En el evento AFTER_ENTITIES no vale: en el modpack (se vio con capturas de depuración) los personajes y mobs aún no han llegado a la
// profundidad en ese momento; se terminan de dibujar justo antes de lo translúcido. Minecraft tiene dos caminos (con gráficos
// "Fabulosos" y sin ellos), cada uno con su llamada a la capa translúcida: ordinal 3 y 5 de renderSectionLayer dentro de renderLevel
// (sólido, recortado con mipmaps, recortado, [translúcido, hilo], [translúcido, hilo]). Si otro mod cambia esto, no pasa nada: esa
// copia simplemente no se hace (require = 0)
@Mixin(LevelRenderer.class)
public abstract class LevelRendererEntityDepthMixin {
    @Inject(method = "renderLevel", require = 0, at = @At(value = "INVOKE", ordinal = 3,
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderSectionLayer(Lnet/minecraft/client/renderer/RenderType;DDDLorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V"))
    private void comfysatmosphere$beforeTranslucentFabulous(CallbackInfo ci) {
        OpaqueDepth.afterEntities();
    }

    @Inject(method = "renderLevel", require = 0, at = @At(value = "INVOKE", ordinal = 5,
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderSectionLayer(Lnet/minecraft/client/renderer/RenderType;DDDLorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V"))
    private void comfysatmosphere$beforeTranslucent(CallbackInfo ci) {
        OpaqueDepth.afterEntities();
    }
}
