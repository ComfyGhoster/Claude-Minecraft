package com.comfyghoster.comfysspawn.client;

import org.joml.Matrix4f;

import com.comfyghoster.comfysspawn.ComfysSpawn;
import com.comfyghoster.comfysspawn.GranPuertaBlock;
import com.comfyghoster.comfysspawn.GranPuertaBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;

// EL DIBUJO DE LA GRAN PUERTA (solo en el cliente). Cada fotograma dibuja, desde el núcleo:
//  - el umbral: una losa de madera en el suelo
//  - las dos HOJAS (2,5 x 7 bloques, medio bloque de grueso), cada una girando sobre su bisagra (en los extremos del vano) hacia fuera
// El ángulo sale de GranPuertaBlockEntity.amount(), que ya trae la curva suave (temblor, ease in/out y rebote final)
public class GranPuertaRenderer implements BlockEntityRenderer<GranPuertaBlockEntity> {
    private static final ResourceLocation FACE = ResourceLocation.fromNamespaceAndPath(ComfysSpawn.MODID, "block/gran_puerta_hoja");
    private static final ResourceLocation EDGE = ResourceLocation.fromNamespaceAndPath(ComfysSpawn.MODID, "block/gran_puerta_canto");
    // Grueso de cada hoja y medio ancho del vano (en bloques)
    private static final float T = 0.5f;
    private static final float HALF = GranPuertaBlock.HALF_WIDTH + 0.5f;
    private static final float SILL = 0.125f;
    private static final float TOP = GranPuertaBlock.HEIGHT - 0.02f;

    public GranPuertaRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(GranPuertaBlockEntity door, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Direction facing = door.getBlockState().getValue(GranPuertaBlock.FACING);
        float angle = door.amount(partialTick) * GranPuertaBlockEntity.MAX_ANGLE;
        var atlas = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS);
        TextureAtlasSprite face = atlas.apply(FACE);
        TextureAtlasSprite edge = atlas.apply(EDGE);
        // "NoCull": se dibujan las dos caras de cada cuadrado (así no importa el orden de las esquinas)
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
        // La luz: la de media altura de la puerta (la del núcleo, pegado al suelo, sería demasiado oscura)
        int lit = door.getLevel() == null ? light
                : Math.max(light, LevelRenderer.getLightColor(door.getLevel(), door.getBlockPos().above(3)));

        pose.pushPose();
        // Al centro del núcleo, y girado para que "+Z" sea hacia fuera (hacia donde mira la puerta)
        pose.translate(0.5, 0.0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));

        // El umbral (un poco más ancho que las hojas)
        box(pose, vc, -HALF, 0.0f, -T * 0.5f - 0.06f, HALF, SILL, T * 0.5f + 0.06f, edge, edge, false, lit, overlay);

        // Hoja izquierda: bisagra en x = -2,5, en la cara de fuera; gira hacia fuera (ángulo negativo en este lado)
        pose.pushPose();
        pose.translate(-HALF, 0.0, T * 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-angle));
        box(pose, vc, 0.0f, SILL, -T, HALF - 0.01f, TOP, 0.0f, face, edge, false, lit, overlay);
        pose.popPose();

        // Hoja derecha: la misma, en espejo
        pose.pushPose();
        pose.translate(HALF, 0.0, T * 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(angle));
        box(pose, vc, -(HALF - 0.01f), SILL, -T, 0.0f, TOP, 0.0f, face, edge, true, lit, overlay);
        pose.popPose();

        pose.popPose();
    }

    // Una caja: delante y detrás con la textura grande ("face"; la U va de la bisagra al centro de la puerta), y los cantos con la
    // textura de madera de lado ("edge", repetida cada bloque). mirrored = la bisagra está en x1 (hoja derecha)
    private static void box(PoseStack pose, VertexConsumer vc, float x0, float y0, float z0, float x1, float y1, float z1,
            TextureAtlasSprite face, TextureAtlasSprite edge, boolean mirrored, int light, int overlay) {
        PoseStack.Pose p = pose.last();
        float ua = mirrored ? face.getU1() : face.getU0();
        float ub = mirrored ? face.getU0() : face.getU1();
        // Delante (+Z) y detrás (-Z): toda la textura de la hoja
        quad(p, vc, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, ua, ub, face.getV1(), face.getV0(), 0, 0, 1, light, overlay);
        quad(p, vc, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, ua, ub, face.getV1(), face.getV0(), 0, 0, -1, light, overlay);
        // Los cantos, en tramos de 1 bloque para que la madera no se estire
        float depth = z1 - z0;
        float du = edge.getU0() + (edge.getU1() - edge.getU0()) * Math.min(1.0f, depth);
        for (float y = y0; y < y1 - 0.001f; y += 1.0f) {
            float ye = Math.min(y1, y + 1.0f);
            float dv = edge.getV0() + (edge.getV1() - edge.getV0()) * (ye - y);
            quad(p, vc, x0, y, z0, x0, y, z1, x0, ye, z1, x0, ye, z0, edge.getU0(), du, dv, edge.getV0(), -1, 0, 0, light, overlay);
            quad(p, vc, x1, y, z0, x1, y, z1, x1, ye, z1, x1, ye, z0, edge.getU0(), du, dv, edge.getV0(), 1, 0, 0, light, overlay);
        }
        for (float x = x0; x < x1 - 0.001f; x += 1.0f) {
            float xe = Math.min(x1, x + 1.0f);
            float dv = edge.getV0() + (edge.getV1() - edge.getV0()) * (xe - x);
            quad(p, vc, x, y1, z0, x, y1, z1, xe, y1, z1, xe, y1, z0, edge.getU0(), du, edge.getV0(), dv, 0, 1, 0, light, overlay);
            quad(p, vc, x, y0, z0, x, y0, z1, xe, y0, z1, xe, y0, z0, edge.getU0(), du, edge.getV0(), dv, 0, -1, 0, light, overlay);
        }
    }

    // Un cuadrado de 4 esquinas. Las UV: la esquina 1 lleva (u0, v0), la 2 (u1, v0), la 3 (u1, v1) y la 4 (u0, v1)
    private static void quad(PoseStack.Pose p, VertexConsumer vc, float ax, float ay, float az, float bx, float by, float bz, float cx,
            float cy, float cz, float dx, float dy, float dz, float u0, float u1, float v0, float v1, float nx, float ny, float nz,
            int light, int overlay) {
        Matrix4f m = p.pose();
        vertex(vc, m, p, ax, ay, az, u0, v0, nx, ny, nz, light, overlay);
        vertex(vc, m, p, bx, by, bz, u1, v0, nx, ny, nz, light, overlay);
        vertex(vc, m, p, cx, cy, cz, u1, v1, nx, ny, nz, light, overlay);
        vertex(vc, m, p, dx, dy, dz, u0, v1, nx, ny, nz, light, overlay);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, PoseStack.Pose p, float x, float y, float z, float u, float v, float nx,
            float ny, float nz, int light, int overlay) {
        vc.addVertex(m, x, y, z).setColor(255, 255, 255, 255).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
    }

    // La caja donde puede verse la puerta (abierta sobresale hacia fuera): si no, el juego dejaría de dibujarla al mirar de lado
    @Override
    public AABB getRenderBoundingBox(GranPuertaBlockEntity door) {
        return new AABB(door.getBlockPos()).inflate(4.0, 0.0, 4.0).expandTowards(0.0, GranPuertaBlock.HEIGHT + 1, 0.0);
    }
}
