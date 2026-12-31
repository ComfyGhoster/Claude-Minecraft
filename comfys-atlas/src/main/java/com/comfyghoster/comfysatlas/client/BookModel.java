package com.comfyghoster.comfysatlas.client;

import org.joml.Matrix4f;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// EL LIBRO ABIERTO EN 3D (para la mano en primera y tercera persona). Hecho a mano con caras planas, sin modelo de Blockbench:
//  - dos páginas que forman una V muy suave (cada una sube un poco hacia fuera, como un libro de verdad abierto)
//  - debajo, el bloque de hojas (se ve su canto rayado en los bordes) y las tapas de cuero que sobresalen un poco
//  - el mapa (o el papel) en las dos páginas: una sola textura de 2:1 que cruza el pliegue
// Medidas en "unidades del libro": cada página mide 1 de ancho y 1 de alto; el lomo está en x = 0, la página izquierda en x < 0,
// el "arriba" de las páginas (el norte del mapa) hacia z = -0.5 y la cara de las páginas mirando a +y. Quien lo dibuja lo escala
public final class BookModel {
    private static final ResourceLocation BOOK = ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "textures/entity/book_model.png");
    private static final ResourceLocation ICONS = ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "textures/gui/icons.png");
    private static final float ANGLE = 9f * Mth.DEG_TO_RAD;
    private static final float THICK = 0.07f;
    private static final float MARGIN = 0.045f;

    private BookModel() {
    }

    // arrowAngle: giro de la flecha del jugador en grados (NaN = sin flecha)
    public static void render(PoseStack pose, MultiBufferSource buffers, int light, ResourceLocation pageTexture, float arrowAngle) {
        float c = Mth.cos(ANGLE), s = Mth.sin(ANGLE);
        Matrix4f m = pose.last().pose();
        PoseStack.Pose last = pose.last();
        VertexConsumer leather = buffers.getBuffer(RenderType.entityCutoutNoCull(BOOK));
        // --- Tapas: por dentro (se ven en el margen) y por fuera (la espalda del libro) ---
        float co = c + MARGIN, so = s * (c + MARGIN) / c;
        float zt = -0.5f - MARGIN, zb = 0.5f + MARGIN;
        for (int side = -1; side <= 1; side += 2) {
            float xo = side * co;
            // Cara de dentro (mira hacia arriba)
            quadEntity(leather, last, light, xo, so, zt, 0, 0, zt, 0, 0, zb, xo, so, zb, side < 0 ? 0 : 0.5f, 0, side < 0 ? 0.5f : 0, 1, 0, 1, 0,
                    0.55f);
            // Cara de fuera (un poco más abajo: el grosor de la tapa)
            quadEntity(leather, last, light, xo, so - 0.025f, zb, 0, -0.025f, zb, 0, -0.025f, zt, xo, so - 0.025f, zt, 0, 1, 0.5f, 0, 0, -1, 0,
                    1f);
        }
        // Lomo (por fuera, abajo en el centro)
        quadEntity(leather, last, light, -0.05f, -0.03f, zb, 0.05f, -0.03f, zb, 0.05f, -0.03f, zt, -0.05f, -0.03f, zt, 0.5f, 0.25f, 0.75f, 0.75f,
                0, -1, 0, 0.8f);
        // --- Bloque de hojas: los cantos (exterior, arriba y abajo) ---
        float ys = THICK;
        for (int side = -1; side <= 1; side += 2) {
            float xo = side * c, yo = s;
            // Canto exterior (vertical)
            quadEntity(leather, last, light, xo, yo + ys, zt + MARGIN, xo, yo + ys, zb - MARGIN, xo, yo, zb - MARGIN, xo, yo, zt + MARGIN, 0.5f, 0,
                    1f, 0.25f, side, 0, 0, 0.85f);
            // Cantos de arriba y abajo
            quadEntity(leather, last, light, 0, ys, -0.5f, xo, yo + ys, -0.5f, xo, yo, -0.5f, 0, 0, -0.5f, 0.5f, 0, 1f, 0.25f, 0, 0, -1, 0.75f);
            quadEntity(leather, last, light, 0, ys, 0.5f, xo, yo + ys, 0.5f, xo, yo, 0.5f, 0, 0, 0.5f, 0.5f, 0, 1f, 0.25f, 0, 0, 1, 0.9f);
        }
        // --- Las páginas con el mapa ---
        VertexConsumer pages = buffers.getBuffer(RenderType.text(pageTexture));
        // Izquierda: del borde exterior (u = 0) al lomo (u = 0.5)
        quadText(pages, m, light, -c, s + ys, -0.5f, 0, ys, -0.5f, 0, ys, 0.5f, -c, s + ys, 0.5f, 0, 0.5f);
        quadText(pages, m, light, 0, ys, -0.5f, c, s + ys, -0.5f, c, s + ys, 0.5f, 0, ys, 0.5f, 0.5f, 1f);
        // --- La flecha del jugador, en el centro ---
        if (!Float.isNaN(arrowAngle)) {
            pose.pushPose();
            pose.translate(0, ys + 0.012f, 0);
            pose.mulPose(Axis.YP.rotationDegrees(arrowAngle));
            VertexConsumer icons = buffers.getBuffer(RenderType.text(ICONS));
            Matrix4f a = pose.last().pose();
            float r = 0.075f;
            // Icono (0,40)-(16,56) de icons.png (64x64): la punta mira a -z (arriba de la página)
            icons.addVertex(a, -r, 0, -r).setColor(-1).setUv(0, 40 / 64f).setLight(light);
            icons.addVertex(a, -r, 0, r).setColor(-1).setUv(0, 56 / 64f).setLight(light);
            icons.addVertex(a, r, 0, r).setColor(-1).setUv(16 / 64f, 56 / 64f).setLight(light);
            icons.addVertex(a, r, 0, -r).setColor(-1).setUv(16 / 64f, 40 / 64f).setLight(light);
            pose.popPose();
        }
    }

    // Cara con textura de cuero/hojas (formato de entidad: color, uv, overlay, luz y normal). shade oscurece la cara
    private static void quadEntity(VertexConsumer vc, PoseStack.Pose pose, int light, float x1, float y1, float z1, float x2, float y2, float z2,
            float x3, float y3, float z3, float x4, float y4, float z4, float u0, float v0, float u1, float v1, float nx, float ny, float nz,
            float shade) {
        int g = (int) (255 * shade);
        int color = 0xFF000000 | g << 16 | g << 8 | g;
        vc.addVertex(pose, x1, y1, z1).setColor(color).setUv(u0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x2, y2, z2).setColor(color).setUv(u1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x3, y3, z3).setColor(color).setUv(u1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x4, y4, z4).setColor(color).setUv(u0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
    }

    // Cara de página (formato "text": sin sombreado de luz direccional, se lee bien)
    private static void quadText(VertexConsumer vc, Matrix4f m, int light, float x1, float y1, float z1, float x2, float y2, float z2, float x3,
            float y3, float z3, float x4, float y4, float z4, float u0, float u1) {
        // (en este orden la cara mira hacia +y: el tipo "text" no dibuja la cara de atrás)
        vc.addVertex(m, x1, y1, z1).setColor(-1).setUv(u0, 0).setLight(light);
        vc.addVertex(m, x4, y4, z4).setColor(-1).setUv(u0, 1).setLight(light);
        vc.addVertex(m, x3, y3, z3).setColor(-1).setUv(u1, 1).setLight(light);
        vc.addVertex(m, x2, y2, z2).setColor(-1).setUv(u1, 0).setLight(light);
    }
}
