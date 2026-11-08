package com.comfyghoster.comfystales.client;

import com.comfyghoster.comfystales.ComfysTales;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;

// El aspecto del Elfo: orejas puntiagudas y un manto café de aventurero. Lo usan el personaje en el mundo (ElfLayer) y el
// de la pantalla de elección (RacePreview). Son modelos propios, así que no los tocan otros mods (como Fresh Animations).
//
// Medidas en "píxeles de la skin", con la Y hacia abajo; el personaje mira hacia -Z y su derecha está en -X.
// - Orejas: se dibujan con la propia skin del jugador, tomando el color del lateral de la cabeza (donde iría una oreja),
//   así encajan con cualquier tono de piel. Salen de los lados de la cabeza hacia fuera, arriba y algo atrás, en punta.
// - Manto (textura: textures/entity/elf_mantle.png, la pinta herramientas/generar-manto-elfo.ps1): un cuello grueso y
//   hombreras más anchas que el personaje, dos solapas cortas delante y un faldón detrás hasta la cadera, terminado en V
//   y rasgado. El faldón cuelga de los hombros y se mece (backSwing).
final class ElfCosmetics {
    static final ResourceLocation MANTLE_TEXTURE = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID,
            "textures/entity/elf_mantle.png");

    // Orejas: dónde salen (lado de la cabeza, a media altura, algo atrás) y su giro (hacia arriba y hacia atrás)
    private static final float EAR_UP = 0.6f;
    private static final float EAR_BACK = 0.35f;

    private static ModelPart ears;
    private static ModelPart mantle;
    private static ModelPart mantleBack;

    private ElfCosmetics() {
    }

    private static ModelPart ears() {
        if (ears == null) {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            // Cada oreja: base, centro y punta, cada vez más finas (como un triángulo hecho de bloques)
            root.addOrReplaceChild("right_ear", CubeListBuilder.create()
                    .texOffs(1, 10).addBox(-2.0f, -1.5f, -0.5f, 2, 3, 1)
                    .texOffs(2, 11).addBox(-4.0f, -1.0f, -0.5f, 2, 2, 1)
                    .texOffs(2, 12).addBox(-6.0f, -0.5f, -0.5f, 2, 1, 1),
                    PartPose.offsetAndRotation(-4.0f, -4.0f, 0.5f, 0.0f, EAR_BACK, EAR_UP));
            root.addOrReplaceChild("left_ear", CubeListBuilder.create()
                    .texOffs(17, 10).addBox(0.0f, -1.5f, -0.5f, 2, 3, 1)
                    .texOffs(18, 11).addBox(2.0f, -1.0f, -0.5f, 2, 2, 1)
                    .texOffs(18, 12).addBox(4.0f, -0.5f, -0.5f, 2, 1, 1),
                    PartPose.offsetAndRotation(4.0f, -4.0f, 0.5f, 0.0f, -EAR_BACK, -EAR_UP));
            ears = LayerDefinition.create(mesh, 64, 64).bakeRoot();
        }
        return ears;
    }

    private static ModelPart mantle() {
        if (mantle == null) {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            // Cuello grueso alrededor de la base del cuello
            root.addOrReplaceChild("collar", CubeListBuilder.create().texOffs(0, 0).addBox(-5.0f, -1.0f, -3.5f, 10, 2, 7),
                    PartPose.ZERO);
            // Hombreras: cubren la parte de arriba de los brazos (más anchas que el cuerpo)
            root.addOrReplaceChild("right_shoulder", CubeListBuilder.create().texOffs(0, 9).addBox(-8.5f, -0.6f, -3.5f, 5, 2, 7),
                    PartPose.ZERO);
            root.addOrReplaceChild("left_shoulder", CubeListBuilder.create().texOffs(24, 9).addBox(3.5f, -0.6f, -3.5f, 5, 2, 7),
                    PartPose.ZERO);
            // Faldón de atrás: cuelga desde los hombros hasta pasada la cadera (la textura le da la V y los jirones)
            root.addOrReplaceChild("back", CubeListBuilder.create().texOffs(0, 18).addBox(-8.5f, 0.0f, 0.0f, 17, 14, 0),
                    PartPose.offset(0.0f, 0.5f, 3.6f));
            // Solapas cortas de delante, sobre el pecho (sin tapar los brazos)
            root.addOrReplaceChild("right_flap", CubeListBuilder.create().texOffs(36, 18).addBox(-4.4f, 0.5f, -3.6f, 3, 7, 0),
                    PartPose.ZERO);
            root.addOrReplaceChild("left_flap", CubeListBuilder.create().texOffs(44, 18).addBox(1.4f, 0.5f, -3.6f, 3, 7, 0),
                    PartPose.ZERO);
            mantle = LayerDefinition.create(mesh, 64, 64).bakeRoot();
            mantleBack = mantle.getChild("back");
        }
        return mantle;
    }

    // Con la pose ya puesta en la cabeza (head.translateAndRotate). consumer: con la textura de la skin
    static void renderEars(PoseStack pose, VertexConsumer consumer, int light, int overlay) {
        ears().render(pose, consumer, light, overlay);
    }

    // Con la pose ya puesta en el torso (body.translateAndRotate). backSwing: cuánto se levanta el faldón hacia atrás
    // (radianes). consumer: con MANTLE_TEXTURE
    static void renderMantle(PoseStack pose, VertexConsumer consumer, int light, int overlay, float backSwing) {
        renderMantle(pose, consumer, light, overlay, backSwing, true);
    }

    // withBack = false: sin el faldón de atrás rígido (el cuello, las hombreras y las solapas sí). Lo dibuja entonces MantleCloth,
    // la tela simulada
    static void renderMantle(PoseStack pose, VertexConsumer consumer, int light, int overlay, float backSwing, boolean withBack) {
        ModelPart root = mantle();
        mantleBack.xRot = backSwing;
        mantleBack.visible = withBack;
        root.render(pose, consumer, light, overlay);
    }
}
