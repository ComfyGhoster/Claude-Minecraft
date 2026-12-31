package com.comfyghoster.comfysatmosphere.post;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import com.comfyghoster.comfysatmosphere.IrisCompat;
import com.comfyghoster.comfysatmosphere.water.Water;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;

import net.minecraft.client.Minecraft;

// LA PROFUNDIDAD SIN EL AGUA: una copia hecha con los bloques y las entidades ya dibujados, justo antes del agua y lo translúcido (mixin
// LevelRendererEntityDepthMixin). La usa la niebla de debajo del agua, y solo se copia estando bajo el agua
public final class OpaqueDepth {
    private static TextureTarget opaque;
    private static boolean ready;

    private OpaqueDepth() {
    }

    public static void beginFrame() {
        ready = false;
    }

    // Con las entidades ya dibujadas, justo antes del agua y lo translúcido
    public static void afterEntities() {
        if (IrisCompat.shaderPackInUse() || Minecraft.getInstance().level == null || !Water.underwater()) {
            return;
        }
        opaque = copy(opaque);
        ready = true;
    }

    // La profundidad sin el agua ni lo transparente (0 si no hay copia en este fotograma)
    public static int opaqueDepth() {
        return ready ? opaque.getDepthTextureId() : 0;
    }

    private static TextureTarget copy(TextureTarget target) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (target == null) {
            target = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        } else if (target.width != main.width || target.height != main.height) {
            target.resize(main.width, main.height, Minecraft.ON_OSX);
        }
        // Para copiar la profundidad, las dos imágenes tienen que guardarla igual (con o sin "stencil")
        if (main.isStencilEnabled() && !target.isStencilEnabled()) {
            target.enableStencil();
        }
        // Se deja todo como estaba (otros mods pueden estar dibujando en otra imagen)
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        target.copyDepthFrom(main);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
        return target;
    }
}
