package com.comfyghoster.comfysvegetation.client;

import com.comfyghoster.comfysvegetation.ComfysVegetation;
import com.comfyghoster.comfysvegetation.Glide;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// LA HOJA SOBRE LA CABEZA (y los pétalos): se dibuja pegada al cuerpo del jugador, encima de sus manos levantadas. La hoja es una lámina
// doblada por su nervio central (las dos mitades caen un poco, como un paraguas), de doble cara. Al abrirse crece desde las manos.
// Si haces tu propio modelo en Blockbench, la textura es textures/entity/glider_leaf.png (ver README del mod)
public final class LeafLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation LEAF = ComfysVegetation.id("textures/entity/glider_leaf.png");
    private static final ResourceLocation PETAL = ComfysVegetation.id("textures/entity/blossom_petal.png");

    public LeafLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing, float limbAmount,
            float partial, float age, float headYaw, float headPitch) {
        float open = GlideClient.open(player, partial);
        if (open <= 0.01f || player.isInvisible()) {
            return;
        }
        int mode = GlideClient.mode(player);
        pose.pushPose();
        getParentModel().body.translateAndRotate(pose);
        if (mode == Glide.PETALS) {
            renderPetals(pose, buffers, light, open, age);
        } else {
            renderLeaf(pose, buffers, light, open, age);
        }
        pose.popPose();
    }

    // La hoja: centrada sobre la cabeza (las manos quedan un poco por debajo), con la punta hacia delante
    private void renderLeaf(PoseStack pose, MultiBufferSource buffers, int light, float open, float age) {
        // (en el espacio del modelo, Y hacia abajo: negativo = arriba)
        pose.translate(0.0f, -0.82f, 0.0f);
        // La punta algo hacia abajo, como un ala que corta el aire
        pose.mulPose(Axis.XP.rotation(-0.12f));
        // Un leve balanceo con el aire
        pose.mulPose(Axis.ZP.rotation(0.05f * Mth.sin(age * 0.09f)));
        pose.mulPose(Axis.XP.rotation(0.06f * Mth.sin(age * 0.07f + 1.0f)));
        pose.scale(open, open, open);
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(LEAF));
        PoseStack.Pose p = pose.last();
        float w = 1.15f;
        float l = 1.25f;
        float ridge = -0.1f;
        float edge = 0.08f;
        // Mitad izquierda y derecha (la punta, v = 0, hacia delante: -Z)
        quad(vc, p, light, -w, edge, -l, 0.0f, ridge, -l, 0.0f, ridge, l, -w, edge, l, 0.0f, 0.5f);
        quad(vc, p, light, 0.0f, ridge, -l, w, edge, -l, w, edge, l, 0.0f, ridge, l, 0.5f, 1.0f);
    }

    // Los pétalos: uno en cada mano, girando despacio
    private void renderPetals(PoseStack pose, MultiBufferSource buffers, int light, float open, float age) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(PETAL));
        for (int side = -1; side <= 1; side += 2) {
            pose.pushPose();
            pose.translate(side * 0.62f, -0.78f, 0.0f);
            pose.mulPose(Axis.YP.rotation(age * 0.12f * side));
            pose.mulPose(Axis.ZP.rotation(side * 0.35f));
            pose.scale(open, open, open);
            PoseStack.Pose p = pose.last();
            float s = 0.42f;
            quad(vc, p, light, -s, 0.0f, -s, s, 0.0f, -s, s, 0.0f, s, -s, 0.0f, s, 0.0f, 1.0f);
            pose.popPose();
        }
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose p, int light, float x0, float y0, float z0, float x1, float y1, float z1, float x2,
            float y2, float z2, float x3, float y3, float z3, float u0, float u1) {
        vertex(vc, p, light, x0, y0, z0, u0, 0.0f);
        vertex(vc, p, light, x1, y1, z1, u1, 0.0f);
        vertex(vc, p, light, x2, y2, z2, u1, 1.0f);
        vertex(vc, p, light, x3, y3, z3, u0, 1.0f);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose p, int light, float x, float y, float z, float u, float v) {
        vc.addVertex(p, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0.0f, -1.0f, 0.0f);
    }
}
