package com.comfyghoster.comfysatmosphere.mixin;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import com.comfyghoster.comfysatmosphere.sky.NightSky;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.VertexBuffer;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ShaderInstance;

// EL CIELO NOCTURNO: al dibujar el cielo, Minecraft dibuja tres mallas (el color del cielo, las estrellas y el "suelo" oscuro). Aquí se
// cambia SOLO la de las estrellas por el cielo de Comfy's Atmosphere (ver sky/NightSky); si está apagado o aún no está listo, se dibujan
// las de siempre. Lo demás (el sol, la luna, el amanecer) no se toca, así que no choca con otros mods
@Mixin(LevelRenderer.class)
public abstract class LevelRendererSkyMixin {
    @Shadow
    @Nullable
    private VertexBuffer starBuffer;

    @WrapOperation(method = "renderSky", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/VertexBuffer;drawWithShader(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;Lnet/minecraft/client/renderer/ShaderInstance;)V"),
            require = 0)
    private void comfysatmosphere$nightSky(VertexBuffer buffer, Matrix4f modelView, Matrix4f projection, ShaderInstance shader,
            Operation<Void> original) {
        if (buffer == this.starBuffer && buffer != null && NightSky.render(modelView, projection)) {
            return;
        }
        original.call(buffer, modelView, projection, shader);
    }

    // LA LUNA-CUBO: si está activa, la luna de Minecraft no se dibuja (se reconoce porque su textura es la que está puesta)
    @WrapOperation(method = "renderSky", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/BufferUploader;drawWithShader(Lcom/mojang/blaze3d/vertex/MeshData;)V"), require = 0)
    private void comfysatmosphere$cubeMoon(com.mojang.blaze3d.vertex.MeshData mesh, Operation<Void> original) {
        // (lo mismo con el sol-cubo: el sol de Minecraft no se dibuja)
        if (com.comfyghoster.comfysatmosphere.sky.SkyExtras.sunActive()) {
            int sun = net.minecraft.client.Minecraft.getInstance().getTextureManager()
                    .getTexture(net.minecraft.resources.ResourceLocation.withDefaultNamespace("textures/environment/sun.png")).getId();
            if (com.mojang.blaze3d.systems.RenderSystem.getShaderTexture(0) == sun) {
                mesh.close();
                return;
            }
        }
        if (com.comfyghoster.comfysatmosphere.sky.SkyExtras.moonActive()) {
            int moon = net.minecraft.client.Minecraft.getInstance().getTextureManager()
                    .getTexture(net.minecraft.resources.ResourceLocation.withDefaultNamespace("textures/environment/moon_phases.png")).getId();
            if (com.mojang.blaze3d.systems.RenderSystem.getShaderTexture(0) == moon) {
                mesh.close();
                return;
            }
        }
        original.call(mesh);
    }

    // Al acabar el cielo: auroras, planetas del cielo fantasioso, cometas, estrellas fugaces y la luna de sangre (ver sky/SkyExtras)
    @org.spongepowered.asm.mixin.injection.Inject(method = "renderSky", at = @At("RETURN"), require = 0)
    private void comfysatmosphere$skyExtras(Matrix4f frustumMatrix, Matrix4f projectionMatrix, float partialTick, net.minecraft.client.Camera camera,
            boolean isFoggy, Runnable skyFogSetup, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        // (con la niebla de un jefe Minecraft no dibuja el cielo: nosotros tampoco)
        if (isFoggy) {
            return;
        }
        com.comfyghoster.comfysatmosphere.sky.SkyExtras.render(frustumMatrix, projectionMatrix, partialTick, camera);
    }
}
