package com.comfyghoster.comfyspack.client;

import com.comfyghoster.comfyspack.ComfysPack;
import com.comfyghoster.comfyspack.Config;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// La brújula dorada colgando del lado IZQUIERDO del cinturón (el saco de cuero va detrás a la derecha), con su cadenita.
// No es un objeto: todos los jugadores la llevan siempre, como el saco. Se ve en tercera persona, en el personaje del
// inventario y en los demás jugadores. Se balancea un poco al andar
public class CompassLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(ComfysPack.MODID, "textures/entity/compass.png");
    private static ModelPart model;

    public CompassLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    // Brújula de 5x5x1 colgando de una cadenita de 1x2x1 (ver generar-panel.ps1: entity/compass.png)
    private static ModelPart model() {
        if (model == null) {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            root.addOrReplaceChild("chain", CubeListBuilder.create().texOffs(0, 8).addBox(-0.5f, 0.0f, -0.5f, 1, 2, 1), PartPose.ZERO);
            root.addOrReplaceChild("compass", CubeListBuilder.create().texOffs(0, 0).addBox(-2.5f, 2.0f, -0.5f, 5, 5, 1), PartPose.ZERO);
            model = LayerDefinition.create(mesh, 16, 16).bakeRoot();
        }
        return model;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing,
            float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (!Config.SHOW_HIP_COMPASS.get() || player.isInvisible()) {
            return;
        }
        pose.pushPose();
        getParentModel().body.translateAndRotate(pose);
        // Parte delantera izquierda del cinturón (en el modelo la izquierda del jugador es +X, la Y crece hacia abajo y el
        // frente es -Z). En el costado quedaría dentro del brazo y no se vería
        pose.translate(2.4f / 16.0f, 10.0f / 16.0f, -2.3f / 16.0f);
        // La cara mira hacia delante, algo girada hacia fuera; se balancea al andar
        float swing = Mth.sin(limbSwing * 0.6662f) * limbSwingAmount * 18.0f;
        pose.mulPose(Axis.YP.rotationDegrees(-25.0f));
        pose.mulPose(Axis.XP.rotationDegrees(swing));
        pose.mulPose(Axis.ZP.rotationDegrees(-6.0f));
        pose.scale(0.85f, 0.85f, 0.85f);
        model().render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)), light,
                LivingEntityRenderer.getOverlayCoords(player, 0.0f));
        pose.popPose();
    }
}
