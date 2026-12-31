package com.comfyghoster.comfysatmosphere.post;

import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.IrisCompat;
import com.comfyghoster.comfysatmosphere.water.Water;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;

// LA MÁSCARA DE ENTIDADES (2026-12-14): sin Iris no se sabe qué píxel es un personaje y cuál es terreno. Se averigua con dos copias de la
// profundidad:
// - "terrain": justo después de los bloques (antes de las entidades)
// - "opaque": con las entidades, justo antes del agua y lo translúcido (mixin LevelRendererEntityDepthMixin)
// Donde "opaque" está claramente MÁS CERCA que "terrain", ahí hay una entidad (jugador, mob, objeto en el suelo...). El shader
// post_entity_mask lo resume en una imagen a media resolución (r: cuánto del píxel es entidad, suavizado; g: su distancia / 64) que luego
// usa post_depth para el contorno grueso y suave de los personajes.
// La copia "opaque" sirve también bajo el agua: es la profundidad SIN la superficie del agua (para la niebla submarina)
public final class EntityMask {
    public static ShaderInstance shader;
    private static TextureTarget terrain;
    private static TextureTarget opaque;
    private static TextureTarget mask;
    private static boolean terrainReady;
    private static boolean opaqueReady;

    private EntityMask() {
    }

    // ¿Hace falta este fotograma? (contorno de brillo encendido, o bajo el agua para la niebla)
    private static boolean wanted() {
        if (IrisCompat.shaderPackInUse() || Minecraft.getInstance().level == null) {
            return false;
        }
        boolean outline = Config.OUTLINES.get() && Config.OUTLINE_STYLE.get() == Config.OutlineStyle.SOFT_LIGHT;
        return outline || Water.underwater();
    }

    public static void beginFrame() {
        terrainReady = false;
        opaqueReady = false;
    }

    // Después de los bloques sólidos y recortados (aún sin entidades)
    public static void afterTerrain() {
        if (!wanted()) {
            return;
        }
        terrain = copy(terrain);
        terrainCopies++;
        terrainReady = true;
    }

    // Con las entidades ya dibujadas, justo antes del agua y lo translúcido (lo llama LevelRendererEntityDepthMixin)
    public static void afterEntities() {
        if (!wanted()) {
            return;
        }
        opaque = copy(opaque);
        opaqueCopies++;
        opaqueReady = true;
    }

    // La profundidad sin el agua ni lo transparente (0 si no hay copia en este fotograma)
    public static int opaqueDepth() {
        return opaqueReady ? opaque.getDepthTextureId() : 0;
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

    // (pruebas) cuántas veces se copió cada profundidad y cuántas se hizo la máscara
    private static int terrainCopies;
    private static int opaqueCopies;
    private static int builds;

    public static String stats() {
        return "terreno=" + terrainCopies + " entidades=" + opaqueCopies + " mascaras=" + builds + " listo=" + terrainReady + "/" + opaqueReady;
    }

    // Hace la máscara (media resolución, leída suavizada). null si no hay copias de este fotograma
    public static TextureTarget build(RenderTarget main, Matrix4f projection) {
        if (shader == null || !terrainReady || !opaqueReady) {
            return null;
        }
        mask = Post.target(mask, (main.width + 1) / 2, (main.height + 1) / 2, true);
        RenderSystem.setShaderTexture(0, terrain.getDepthTextureId());
        RenderSystem.setShaderTexture(1, opaque.getDepthTextureId());
        RenderSystem.setShaderTexture(2, main.getDepthTextureId());
        shader.safeGetUniform("TexelSize").set(1.0f / main.width, 1.0f / main.height);
        shader.safeGetUniform("Proj").set(1.0f / projection.m00(), 1.0f / projection.m11(), projection.m22(), projection.m32());
        Post.draw(shader, mask);
        builds++;
        return mask;
    }
}
