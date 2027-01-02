package com.comfyghoster.comfystales.client;

import java.lang.reflect.Method;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.comfyghoster.comfystales.ComfysTales;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.neoforged.fml.ModList;

// EL MUÑECO DE PAPEL en los menús de Tales: el mismo personaje del HUD (lo dibuja Comfy's HUD, client.Portrait, si está; si no, como en el inventario).
// - draw: tal cual, de cuerpo entero (Personalizar)
// - drawFading: del torso para arriba, y por abajo se va difuminando hasta desaparecer (la pausa). Para eso se dibuja primero aparte, en una imagen
//   transparente, y esa imagen se pone en la pantalla con los bordes de abajo cada vez más transparentes
final class PaperDoll {
    private static boolean resolved;
    private static Method portrait;
    private static TextureTarget canvas;

    private PaperDoll() {
    }

    // yaw: hacia dónde mira el cuerpo; lookX, lookY: hacia dónde mira la cabeza (-1 a 1). scale = píxeles por bloque
    static void draw(GuiGraphics g, LocalPlayer player, float feetX, float feetY, float scale, float yaw, float lookX, float lookY) {
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded("comfyshud")) {
                try {
                    portrait = Class.forName("com.comfyghoster.comfyshud.client.Portrait").getMethod("render", GuiGraphics.class,
                            net.minecraft.world.entity.player.Player.class, float.class, float.class, float.class, float.class, float.class, float.class, boolean.class);
                } catch (ReflectiveOperationException | LinkageError e) {
                    ComfysTales.LOGGER.warn("Comfy's HUD is installed but its portrait was not found; using Minecraft's", e);
                }
            }
        }
        if (portrait != null) {
            try {
                portrait.invoke(null, g, player, feetX, feetY, scale, yaw, lookX * 38.0f, lookY * 22.0f, true);
                return;
            } catch (ReflectiveOperationException | RuntimeException e) {
                ComfysTales.LOGGER.warn("Comfy's HUD could not draw the character; using Minecraft's", e);
                portrait = null;
            }
        }
        plain(g, player, feetX, feetY, scale, yaw, lookX, lookY);
    }

    private static void plain(GuiGraphics g, LocalPlayer player, float feetX, float feetY, float scale, float yaw, float lookX, float lookY) {
        float body = player.yBodyRot;
        float bodyO = player.yBodyRotO;
        float y = player.getYRot();
        float x = player.getXRot();
        float xO = player.xRotO;
        float headO = player.yHeadRotO;
        float head = player.yHeadRot;
        player.yBodyRot = player.yBodyRotO = 180.0f + yaw;
        player.setYRot(180.0f + yaw + lookX * 38.0f);
        player.setXRot(lookY * 22.0f);
        player.xRotO = player.getXRot();
        player.yHeadRot = player.yHeadRotO = player.getYRot();
        try {
            InventoryScreen.renderEntityInInventory(g, feetX, feetY, scale / player.getScale(), new Vector3f(), new Quaternionf().rotateZ(Mth.PI), null, player);
        } finally {
            player.yBodyRot = body;
            player.yBodyRotO = bodyO;
            player.setYRot(y);
            player.setXRot(x);
            player.xRotO = xO;
            player.yHeadRotO = headO;
            player.yHeadRot = head;
        }
    }

    // solidTo: hasta qué altura de la pantalla se ve entero; goneAt: dónde ya no se ve nada. alpha: la entrada del menú
    static void drawFading(GuiGraphics g, LocalPlayer player, float feetX, float feetY, float scale, float yaw, float lookX, float lookY, float solidTo,
            float goneAt, float alpha) {
        if (alpha <= 0.01f) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        RenderTarget screen = mc.getMainRenderTarget();
        if (canvas == null) {
            canvas = new TextureTarget(screen.width, screen.height, true, Minecraft.ON_OSX);
        } else if (canvas.width != screen.width || canvas.height != screen.height) {
            canvas.resize(screen.width, screen.height, Minecraft.ON_OSX);
        }
        g.flush();
        canvas.setClearColor(0.0f, 0.0f, 0.0f, 0.0f);
        canvas.clear(Minecraft.ON_OSX);
        canvas.bindWrite(true);
        try {
            draw(g, player, feetX, feetY, scale, yaw, lookX, lookY);
            g.flush();
        } finally {
            screen.bindWrite(true);
        }
        // La imagen, a tiras: arriba entera y luego cada vez más transparente (con una curva suave: sin ninguna línea)
        float w = g.guiWidth();
        float h = g.guiHeight();
        RenderSystem.enableBlend();
        // (los colores ya vienen multiplicados por su transparencia)
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, canvas.getColorTextureId());
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        Matrix4f matrix = g.pose().last().pose();
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        strip(buffer, matrix, w, h, 0.0f, solidTo, alpha, alpha);
        int steps = 16;
        for (int i = 0; i < steps; i++) {
            float a = i / (float) steps;
            float b = (i + 1) / (float) steps;
            strip(buffer, matrix, w, h, Mth.lerp(a, solidTo, goneAt), Mth.lerp(b, solidTo, goneAt), alpha * fade(a), alpha * fade(b));
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
    }

    private static float fade(float x) {
        return 1.0f - x * x * (3.0f - 2.0f * x);
    }

    private static void strip(BufferBuilder buffer, Matrix4f matrix, float w, float h, float y0, float y1, float a0, float a1) {
        float v0 = 1.0f - y0 / h;
        float v1 = 1.0f - y1 / h;
        buffer.addVertex(matrix, 0.0f, y1, 0.0f).setUv(0.0f, v1).setColor(a1, a1, a1, a1);
        buffer.addVertex(matrix, w, y1, 0.0f).setUv(1.0f, v1).setColor(a1, a1, a1, a1);
        buffer.addVertex(matrix, w, y0, 0.0f).setUv(1.0f, v0).setColor(a0, a0, a0, a0);
        buffer.addVertex(matrix, 0.0f, y0, 0.0f).setUv(0.0f, v0).setColor(a0, a0, a0, a0);
    }

    // (la memoria de vídeo del lienzo, al cerrar el menú)
    static void release() {
        if (canvas != null) {
            canvas.destroyBuffers();
            canvas = null;
        }
    }
}
