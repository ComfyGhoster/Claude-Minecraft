package com.comfyghoster.comfyspack.client;

import com.comfyghoster.comfyspack.ComfysPack;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;

// El saco de cuero en 3D (como el "bundle" de Minecraft) que cuelga de la cadera: un saquito, su cuello atado y el nudo.
// Lo usan la capa del jugador en el mundo (PouchLayer) y el personaje sentado en la manta (SittingPlayer)
final class Pouch {
    static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(ComfysPack.MODID, "textures/entity/pouch.png");
    private static ModelPart model;

    private Pouch() {
    }

    // Las cajas siguen el dibujo de pouch.png (ver generar-manta.ps1): saco 6x6x4, cuello 4x1x3 y nudo 2x2x2
    private static ModelPart model() {
        if (model == null) {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition bag = mesh.getRoot().addOrReplaceChild("bag",
                    CubeListBuilder.create().texOffs(0, 0).addBox(-3.0f, 0.0f, -2.0f, 6, 6, 4), PartPose.ZERO);
            bag.addOrReplaceChild("neck", CubeListBuilder.create().texOffs(0, 10).addBox(-2.0f, -1.0f, -1.5f, 4, 1, 3), PartPose.ZERO);
            bag.addOrReplaceChild("knot", CubeListBuilder.create().texOffs(0, 14).addBox(-1.0f, -3.0f, -1.0f, 2, 2, 2), PartPose.ZERO);
            model = LayerDefinition.create(mesh, 32, 32).bakeRoot();
        }
        return model;
    }

    // La pose tiene que estar en el origen del cuerpo del jugador (entre los hombros, con la Y hacia abajo). El saco va
    // en la parte de atrás del lado derecho del cinturón: así no lo atraviesa el brazo al andar
    static void render(PoseStack pose, VertexConsumer consumer, int light, int overlay) {
        pose.pushPose();
        pose.translate(-3.0f / 16.0f, 10.0f / 16.0f, 3.3f / 16.0f);
        // Con la costura mirando hacia atrás y un poco ladeado, como si colgara
        pose.mulPose(Axis.YP.rotationDegrees(180.0f));
        pose.mulPose(Axis.ZP.rotationDegrees(8.0f));
        pose.scale(0.6f, 0.6f, 0.6f);
        model().render(pose, consumer, light, overlay);
        pose.popPose();
    }
}
