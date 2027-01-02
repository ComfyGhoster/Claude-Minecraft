package com.comfyghoster.comfyscombat.client;

import java.util.function.Function;

import org.joml.Matrix4f;

import com.comfyghoster.comfyscombat.ComfysCombat;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.Util;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

// Las "formas de dibujar" de los efectos (un RenderType le dice a Minecraft qué textura usar y cómo mezclar los colores):
// - soft: translúcido normal, como niebla o aire (las estelas)
// - glow: suma luz a lo que hay detrás, brilla también de noche (los destellos de impacto)
// Las dos con la textura suavizada (sin píxeles), por las dos caras, sin tapar lo que hay detrás y sin luz del mundo
final class FxRenderTypes {
    private static final RenderStateShard.ShaderStateShard SHADER = new RenderStateShard.ShaderStateShard(
            GameRenderer::getPositionTexColorShader);
    private static final Function<ResourceLocation, RenderType> SOFT = Util.memoize(
            texture -> create("comfyscombat_soft", texture, RenderStateShard.TRANSLUCENT_TRANSPARENCY));
    private static final Function<ResourceLocation, RenderType> GLOW = Util.memoize(
            texture -> create("comfyscombat_glow", texture, RenderStateShard.LIGHTNING_TRANSPARENCY));

    // - pixel: suma luz como glow, pero con los píxeles a la vista (el destello del aviso del parry), y por delante de todo: ni tu personaje lo
    //   tapa en tercera persona
    private static final Function<ResourceLocation, RenderType> PIXEL = Util.memoize(
            texture -> create("comfyscombat_pixel", texture, RenderStateShard.LIGHTNING_TRANSPARENCY, false));

    private FxRenderTypes() {
    }

    static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(ComfysCombat.MODID, "textures/fx/" + name + ".png");
    }

    static RenderType soft(ResourceLocation texture) {
        return SOFT.apply(texture);
    }

    static RenderType glow(ResourceLocation texture) {
        return GLOW.apply(texture);
    }

    static RenderType pixel(ResourceLocation texture) {
        return PIXEL.apply(texture);
    }

    // Con las texturas de los bloques (el agua de la ola del tridente): translúcido, con sus píxeles a la vista y tapado por lo que tenga delante
    static RenderType atlas(String name, ResourceLocation atlas) {
        return create(name, atlas, RenderStateShard.TRANSLUCENT_TRANSPARENCY, false, true);
    }

    private static RenderType create(String name, ResourceLocation texture, RenderStateShard.TransparencyStateShard transparency) {
        return create(name, texture, transparency, true);
    }

    private static RenderType create(String name, ResourceLocation texture, RenderStateShard.TransparencyStateShard transparency, boolean smooth) {
        return create(name, texture, transparency, smooth, smooth);
    }

    private static RenderType create(String name, ResourceLocation texture, RenderStateShard.TransparencyStateShard transparency, boolean smooth,
            boolean depth) {
        return RenderType.create(name, DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 4096, false, true,
                RenderType.CompositeState.builder()
                        .setShaderState(SHADER)
                        .setTextureState(new RenderStateShard.TextureStateShard(texture, smooth, false))
                        .setTransparencyState(transparency)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setDepthTestState(depth ? RenderStateShard.LEQUAL_DEPTH_TEST : RenderStateShard.NO_DEPTH_TEST)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .setOutputState(RenderStateShard.WEATHER_TARGET)
                        .createCompositeState(false));
    }

    // La luz que le da a lo que se dibuja ahora (1 = entera). La ponen las estelas de los golpes (SwingTrails) y la devuelven a 1 al acabar
    static float shade = 1.0f;

    // Un vértice: posición, coordenadas de la textura (u, v) y color con opacidad (0 a 255)
    static void vertex(VertexConsumer buffer, Matrix4f matrix, double x, double y, double z, float u, float v, int[] color,
            float alpha) {
        int a = Math.max(0, Math.min(255, (int) (alpha * 255.0f)));
        buffer.addVertex(matrix, (float) x, (float) y, (float) z).setUv(u, v).setColor((int) (color[0] * shade), (int) (color[1] * shade), (int) (color[2] * shade), a);
    }
}
