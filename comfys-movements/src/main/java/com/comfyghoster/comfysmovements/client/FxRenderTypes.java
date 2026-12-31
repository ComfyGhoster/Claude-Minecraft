package com.comfyghoster.comfysmovements.client;

import java.util.function.Function;

import org.joml.Matrix4f;

import com.comfyghoster.comfysmovements.ComfysMovements;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.Util;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

// Las "formas de dibujar" de los efectos (un RenderType le dice a Minecraft qué textura usar y cómo mezclar los colores),
// las mismas que en Comfy's Combat:
// - soft: translúcido suave, como niebla o aire (las estelas de viento)
// - glow: suma luz a lo que hay detrás y brilla también de noche (el destello de un golpe)
// Las dos con la textura suavizada (sin píxeles), por las dos caras, sin tapar lo que hay detrás y sin la luz del mundo
final class FxRenderTypes {
    private static final RenderStateShard.ShaderStateShard SHADER = new RenderStateShard.ShaderStateShard(
            GameRenderer::getPositionTexColorShader);
    private static final Function<ResourceLocation, RenderType> SOFT = Util.memoize(
            texture -> create("comfysmovements_soft", texture, RenderStateShard.TRANSLUCENT_TRANSPARENCY));
    private static final Function<ResourceLocation, RenderType> GLOW = Util.memoize(
            texture -> create("comfysmovements_glow", texture, RenderStateShard.LIGHTNING_TRANSPARENCY));
    // ghost: como soft, pero sin dibujar las caras de atrás (los fantasmas del dash: cuerpos translúcidos)
    private static final Function<ResourceLocation, RenderType> GHOST = Util.memoize(texture -> RenderType.create("comfysmovements_ghost",
            DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 4096, false, true, RenderType.CompositeState.builder()
                    .setShaderState(SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(texture, true, false))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setCullState(RenderStateShard.CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setOutputState(RenderStateShard.WEATHER_TARGET)
                    .createCompositeState(false)));

    private FxRenderTypes() {
    }

    static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "textures/fx/" + name + ".png");
    }

    static RenderType soft(ResourceLocation texture) {
        return SOFT.apply(texture);
    }

    static RenderType glow(ResourceLocation texture) {
        return GLOW.apply(texture);
    }

    static RenderType ghost(ResourceLocation texture) {
        return GHOST.apply(texture);
    }

    private static RenderType create(String name, ResourceLocation texture, RenderStateShard.TransparencyStateShard transparency) {
        return RenderType.create(name, DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 4096,
                false, true, RenderType.CompositeState.builder()
                        .setShaderState(SHADER)
                        .setTextureState(new RenderStateShard.TextureStateShard(texture, true, false))
                        .setTransparencyState(transparency)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .setOutputState(RenderStateShard.WEATHER_TARGET)
                        .createCompositeState(false));
    }

    // Lo mismo con color (r, g, b de 0 a 1): el agua es azul claro, no blanca
    static void vertex(VertexConsumer buffer, Matrix4f matrix, double x, double y, double z, float u, float v, float r, float g,
            float b, float alpha) {
        int a = Math.max(0, Math.min(255, (int) (alpha * 255.0f)));
        buffer.addVertex(matrix, (float) x, (float) y, (float) z).setUv(u, v).setColor((int) (r * 255.0f), (int) (g * 255.0f),
                (int) (b * 255.0f), a);
    }

    // Un vértice: posición, coordenadas de la textura (u, v) y opacidad (0 a 1). Siempre blanco: es aire
    static void vertex(VertexConsumer buffer, Matrix4f matrix, double x, double y, double z, float u, float v, float alpha) {
        int a = Math.max(0, Math.min(255, (int) (alpha * 255.0f)));
        buffer.addVertex(matrix, (float) x, (float) y, (float) z).setUv(u, v).setColor(255, 255, 255, a);
    }
}
