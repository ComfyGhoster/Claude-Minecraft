package com.comfyghoster.comfysatmosphere.shadow;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

import com.comfyghoster.comfysatmosphere.ComfysAtmosphere;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;

// Un "lienzo" de profundidad para dibujar un mapa de sombras: una textura donde cada píxel guarda una distancia a la luz, y el
// framebuffer (el destino donde dibuja la tarjeta gráfica) que la usa. Sin color: solo distancias
final class DepthTarget {
    private final String name;
    private int framebuffer = -1;
    private int texture = -1;
    private int size;
    private int failedSize;

    DepthTarget(String name) {
        this.name = name;
    }

    int texture() {
        return texture;
    }

    int size() {
        return size;
    }

    // Lo crea (o lo vuelve a crear si cambió el tamaño). false si la tarjeta no pudo
    boolean ensure(int wanted) {
        if (framebuffer != -1 && size == wanted) {
            return true;
        }
        // (si la tarjeta no pudo con este tamaño, no se vuelve a intentar en cada fotograma)
        if (wanted == failedSize) {
            return false;
        }
        delete();
        size = wanted;
        texture = GlStateManager._genTexture();
        GlStateManager._bindTexture(texture);
        GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, 0, GL14.GL_DEPTH_COMPONENT24, size, size, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_UNSIGNED_INT, null);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL30.GL_CLAMP_TO_EDGE);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL30.GL_CLAMP_TO_EDGE);
        // Comparar al leer (sampler2DShadow): la tarjeta devuelve directamente "a la sombra o no", mezclando los 4 píxeles vecinos
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_MODE, GL30.GL_COMPARE_REF_TO_TEXTURE);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_FUNC, GL11.GL_LEQUAL);
        GlStateManager._bindTexture(0);

        framebuffer = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
        GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, texture, 0);
        GL11.glDrawBuffer(GL11.GL_NONE);
        GL11.glReadBuffer(GL11.GL_NONE);
        int status = GlStateManager.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
            ComfysAtmosphere.LOGGER.error("Comfy's Atmosphere: the {} shadow map ({}) could not be created (status {})", name, size, status);
            delete();
            failedSize = wanted;
            return false;
        }
        failedSize = 0;
        ComfysAtmosphere.LOGGER.debug("Comfy's Atmosphere: {} shadow map: {} x {}", name, size, size);
        return true;
    }

    // Empieza a dibujar en él, vacío (todo "lejísimos de la luz")
    void begin() {
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
        RenderSystem.viewport(0, 0, size, size);
        RenderSystem.depthMask(true);
        RenderSystem.clearDepth(1.0);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
    }

    void delete() {
        if (framebuffer != -1) {
            GlStateManager._glDeleteFramebuffers(framebuffer);
            framebuffer = -1;
        }
        if (texture != -1) {
            GlStateManager._deleteTexture(texture);
            texture = -1;
        }
    }
}
