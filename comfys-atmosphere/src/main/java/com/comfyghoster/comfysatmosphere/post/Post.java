package com.comfyghoster.comfysatmosphere.post;

import java.nio.IntBuffer;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;

// Lo que comparten los efectos de pantalla (luz cinemática, desenfoque de movimiento): dibujar un rectángulo que tapa toda la pantalla con
// un shader, crear las imágenes intermedias y copiar el resultado encima de la imagen del mundo
public final class Post {
    private Post() {
    }

    // Una imagen intermedia de ese tamaño (la crea o la cambia de tamaño). linear = que se lea suavizada (para los pasos borrosos)
    public static TextureTarget target(TextureTarget current, int width, int height, boolean linear) {
        width = Math.max(1, width);
        height = Math.max(1, height);
        if (current == null) {
            current = new TextureTarget(width, height, false, Minecraft.ON_OSX);
            current.setFilterMode(linear ? GL11.GL_LINEAR : GL11.GL_NEAREST);
        } else if (current.width != width || current.height != height) {
            current.resize(width, height, Minecraft.ON_OSX);
            current.setFilterMode(linear ? GL11.GL_LINEAR : GL11.GL_NEAREST);
        }
        return current;
    }

    // Los nombres de las texturas de un shader, escritos una sola vez. (Minecraft los vuelve a "pegar", "Sampler" + número, cada vez que
    // dibuja algo: eso crea textos nuevos en cada fotograma, basura que luego Java tiene que limpiar)
    static final String[] SAMPLERS = new String[12];
    static {
        for (int i = 0; i < SAMPLERS.length; i++) {
            SAMPLERS[i] = "Sampler" + i;
        }
    }

    // El shader que alisa los efectos calculados a menor resolución (lo pone ComfysAtmosphere)
    public static ShaderInstance smooth;

    // Alisa "from" (un efecto a menor resolución) en "into" y lo devuelve; divisor = píxeles de la pantalla por cada píxel suyo; edges = sin
    // mezclar superficies distintas. Si el shader no se pudo cargar, devuelve "from" tal cual
    public static TextureTarget smooth(TextureTarget from, TextureTarget into, RenderTarget main, org.joml.Matrix4f projection, int divisor,
            boolean edges) {
        if (smooth == null || into == null) {
            return from;
        }
        RenderSystem.setShaderTexture(0, from.getColorTextureId());
        RenderSystem.setShaderTexture(1, main.getDepthTextureId());
        smooth.safeGetUniform("Smooth").set((float) divisor, edges ? 1.0f : 0.0f, 0.0f, 0.0f);
        smooth.safeGetUniform("Proj").set(1.0f / projection.m00(), 1.0f / projection.m11(), projection.m22(), projection.m32());
        draw(smooth, into);
        return into;
    }

    // El rectángulo que tapa toda la pantalla: se crea UNA vez y se queda en la gráfica (antes se construía de nuevo en cada paso de cada
    // fotograma)
    private static VertexBuffer screenQuad;

    // Dibuja el shader en toda la imagen "into" (las texturas, con RenderSystem.setShaderTexture, y los valores del shader ya puestos)
    public static void draw(ShaderInstance shader, RenderTarget into) {
        into.bindWrite(true);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        // Lo mismo que hace Minecraft antes de dibujar, pero solo lo que usan estos shaders: las texturas (sin matrices ni niebla)
        for (int i = 0; i < SAMPLERS.length; i++) {
            shader.setSampler(SAMPLERS[i], RenderSystem.getShaderTexture(i));
        }
        shader.apply();
        VertexBuffer quad = screenQuad();
        quad.bind();
        quad.draw();
        VertexBuffer.unbind();
        shader.clear();
    }

    // Como draw, pero sin tocar nada del estado (ni la imagen de destino, ni la profundidad ni la mezcla): eso lo prepara quien llama
    public static void drawQuad(ShaderInstance shader) {
        for (int i = 0; i < SAMPLERS.length; i++) {
            shader.setSampler(SAMPLERS[i], RenderSystem.getShaderTexture(i));
        }
        shader.apply();
        VertexBuffer quad = screenQuad();
        quad.bind();
        quad.draw();
        VertexBuffer.unbind();
        shader.clear();
    }

    private static VertexBuffer screenQuad() {
        if (screenQuad == null) {
            BufferBuilder quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            quad.addVertex(-1.0f, -1.0f, 0.0f);
            quad.addVertex(1.0f, -1.0f, 0.0f);
            quad.addVertex(1.0f, 1.0f, 0.0f);
            quad.addVertex(-1.0f, 1.0f, 0.0f);
            screenQuad = new VertexBuffer(VertexBuffer.Usage.STATIC);
            screenQuad.bind();
            screenQuad.upload(quad.buildOrThrow());
            VertexBuffer.unbind();
        }
        return screenQuad;
    }

    // Copia "from" encima de la imagen del mundo. Solo en su primera capa de color: otros mods (Shine) pueden tener más capas en ella
    public static void copyToMain(RenderTarget from, RenderTarget main) {
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, from.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, main.frameBufferId);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer saved = stack.mallocInt(4);
            int count = 0;
            for (int i = 0; i < 4; i++) {
                int buffer = GL11.glGetInteger(GL20.GL_DRAW_BUFFER0 + i);
                if (buffer == GL11.GL_NONE) {
                    break;
                }
                saved.put(buffer);
                count++;
            }
            GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
            GlStateManager._glBlitFrameBuffer(0, 0, from.width, from.height, 0, 0, main.width, main.height, GL11.GL_COLOR_BUFFER_BIT,
                    GL11.GL_NEAREST);
            if (count > 0) {
                saved.flip();
                GL20.glDrawBuffers(saved);
            }
        }
        main.bindWrite(true);
    }

    // Lo deja todo como lo espera Minecraft para seguir dibujando
    public static void restore(RenderTarget main) {
        main.bindWrite(true);
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
    }
}
