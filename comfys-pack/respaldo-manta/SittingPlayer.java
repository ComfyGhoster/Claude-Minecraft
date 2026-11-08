package com.comfyghoster.comfyspack.client;

import com.comfyghoster.comfyspack.Config;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.player.PlayerModelPart;

// El personaje pequeñito sentado en una esquina de la manta, con la skin del jugador:
// - pierna izquierda estirada y mano izquierda estirada hacia atrás, apoyada en el suelo (va recostado)
// - pierna derecha doblada en "V invertida" con la mano derecha apoyada encima de la rodilla
// Usa su propio modelo (el de jugador de Minecraft, pero con la pierna derecha partida en muslo y espinilla, porque el
// modelo normal no tiene rodillas). Al no ser el modelo del juego, no lo tocan las animaciones de otros mods.
//
// Medidas del modelo: "píxeles de la skin", con la Y hacia abajo; el personaje mira hacia -Z y su derecha está en -X
final class SittingPlayer {
    // Tamaño: 1 píxel de la skin = 2 píxeles de la manta
    private static final float SIZE = 2.0f;
    // Visto un poco desde arriba y girado hacia el centro de la manta (grados)
    private static final float VIEW_PITCH = 15.0f;
    private static final float VIEW_YAW = 35.0f;
    // Cuánto se recuesta hacia atrás de cintura para arriba (grados)
    private static final float LEAN_BACK = -20.0f;
    // Cuánto sigue al cursor (por cada radián de "look"): el cuerpo, en grados (como Minecraft: 20 de giro), algo menos
    // de inclinación para no deshacer la postura; y la cabeza, en radianes (otros 20° como Minecraft)
    private static final float BODY_FOLLOW_YAW = 20.0f;
    private static final float BODY_FOLLOW_PITCH = 10.0f;
    private static final float HEAD_FOLLOW = 0.35f;
    // La cadera está 12 píxeles por debajo de los hombros
    private static final float HIP = 12.0f / 16.0f;

    private static ModelPart wide;
    private static ModelPart slim;

    private SittingPlayer() {
    }

    private static ModelPart model(boolean slimArms) {
        if (slimArms) {
            if (slim == null) {
                slim = build(true);
            }
            return slim;
        }
        if (wide == null) {
            wide = build(false);
        }
        return wide;
    }

    private static ModelPart build(boolean slimArms) {
        MeshDefinition mesh = PlayerModel.createMesh(CubeDeformation.NONE, slimArms);
        PartDefinition root = mesh.getRoot();
        // La pierna derecha (y su capa de fuera) en dos mitades de 6 píxeles. La textura de cada mitad es la mitad de
        // arriba o de abajo de la pierna en la skin
        PartDefinition leg = root.addOrReplaceChild("right_leg",
                CubeListBuilder.create().texOffs(0, 16).addBox(-2.0f, 0.0f, -2.0f, 4, 6, 4), PartPose.offset(-1.9f, 12.0f, 0.0f));
        leg.addOrReplaceChild("shin", CubeListBuilder.create().texOffs(0, 22).addBox(-2.0f, 0.0f, -2.0f, 4, 6, 4),
                PartPose.offset(0.0f, 6.0f, 0.0f));
        CubeDeformation outer = new CubeDeformation(0.25f);
        PartDefinition pants = root.addOrReplaceChild("right_pants",
                CubeListBuilder.create().texOffs(0, 32).addBox(-2.0f, 0.0f, -2.0f, 4, 6, 4, outer), PartPose.offset(-1.9f, 12.0f, 0.0f));
        pants.addOrReplaceChild("shin", CubeListBuilder.create().texOffs(0, 38).addBox(-2.0f, 0.0f, -2.0f, 4, 6, 4, outer),
                PartPose.offset(0.0f, 6.0f, 0.0f));
        return LayerDefinition.create(mesh, 64, 64).bakeRoot();
    }

    // La postura (radianes). Las piezas giran desde su articulación: cadera, hombro, cuello o rodilla
    private static void pose(ModelPart root, float lookX, float lookY) {
        ModelPart leftLeg = root.getChild("left_leg");
        // Estirada hacia delante y un poco abierta
        leftLeg.setRotation(-1.5708f, -0.15f, 0.0f);
        root.getChild("left_pants").copyFrom(leftLeg);

        // Muslo hacia arriba y delante, espinilla bajando hasta el suelo: la "V invertida"
        ModelPart thigh = root.getChild("right_leg");
        thigh.setRotation(-2.2f, 0.25f, 0.0f);
        thigh.getChild("shin").setRotation(1.68f, 0.0f, 0.0f);
        ModelPart thighPants = root.getChild("right_pants");
        thighPants.copyFrom(thigh);
        thighPants.getChild("shin").copyFrom(thigh.getChild("shin"));

        // (Lo de abajo va además recostado LEAN_BACK grados, ver render)
        ModelPart head = root.getChild("head");
        // Mirando un poco hacia abajo, a sus cosas, y siguiendo al cursor (lookX positivo = cursor a su izquierda en
        // pantalla; lookY positivo = cursor por encima)
        head.setRotation(0.35f - lookY * HEAD_FOLLOW, 0.2f + lookX * HEAD_FOLLOW, 0.0f);
        root.getChild("hat").copyFrom(head);
        root.getChild("body").setRotation(0.0f, 0.0f, 0.0f);
        root.getChild("jacket").setRotation(0.0f, 0.0f, 0.0f);
        // Brazo izquierdo estirado hacia atrás y hacia fuera, con la mano en el suelo
        ModelPart leftArm = root.getChild("left_arm");
        leftArm.setRotation(0.70f, 0.0f, -0.25f);
        root.getChild("left_sleeve").copyFrom(leftArm);
        // Brazo derecho hacia delante, con la mano encima de la rodilla
        ModelPart rightArm = root.getChild("right_arm");
        rightArm.setRotation(-0.79f, -0.35f, 0.0f);
        root.getChild("right_sleeve").copyFrom(rightArm);
    }

    // Se dibuja con el origen de la pose donde va la cadera, y con la escala de la manta (1 unidad = 1 píxel de la manta).
    // La transparencia (al aparecer) la pone quien llama con RenderSystem.setShaderColor.
    // lookX / lookY: hacia dónde está el cursor, igual que en el inventario de Minecraft (el arcotangente de la distancia
    // entre la cabeza y el cursor entre 40; positivo = a su izquierda en pantalla / por encima). Sin cambiar la postura:
    // el cuerpo se gira un poco hacia él, la cabeza lo sigue más y, si está arriba, se echa un poco atrás para mirarlo
    static void render(GuiGraphics graphics, AbstractClientPlayer player, float lookX, float lookY) {
        PlayerSkin skin = player.getSkin();
        ModelPart root = model(skin.model() == PlayerSkin.Model.SLIM);
        pose(root, lookX, lookY);
        PoseStack pose = graphics.pose();
        pose.pushPose();
        // Igual que Minecraft con el personaje del inventario: la Z al revés para que no salga como en un espejo.
        // ModelPart mide en 1/16 de bloque, por eso el 16
        pose.scale(16.0f * SIZE, 16.0f * SIZE, -16.0f * SIZE);
        pose.mulPose(Axis.XP.rotationDegrees(VIEW_PITCH - lookY * BODY_FOLLOW_PITCH));
        pose.mulPose(Axis.YP.rotationDegrees(VIEW_YAW + lookX * BODY_FOLLOW_YAW));
        pose.translate(0.0f, -HIP, 0.0f);
        Lighting.setupForEntityInInventory();

        int light = LightTexture.FULL_BRIGHT;
        int overlay = OverlayTexture.NO_OVERLAY;
        VertexConsumer skinConsumer = graphics.bufferSource().getBuffer(RenderType.entityTranslucent(skin.texture()));
        root.getChild("left_leg").render(pose, skinConsumer, light, overlay);
        root.getChild("right_leg").render(pose, skinConsumer, light, overlay);
        renderIfShown(root, "left_pants", player, PlayerModelPart.LEFT_PANTS_LEG, pose, skinConsumer);
        renderIfShown(root, "right_pants", player, PlayerModelPart.RIGHT_PANTS_LEG, pose, skinConsumer);

        // De la cintura para arriba, recostado hacia atrás girando desde la cadera
        pose.pushPose();
        pose.translate(0.0f, HIP, 0.0f);
        pose.mulPose(Axis.XP.rotationDegrees(LEAN_BACK));
        pose.translate(0.0f, -HIP, 0.0f);
        root.getChild("body").render(pose, skinConsumer, light, overlay);
        root.getChild("head").render(pose, skinConsumer, light, overlay);
        root.getChild("left_arm").render(pose, skinConsumer, light, overlay);
        root.getChild("right_arm").render(pose, skinConsumer, light, overlay);
        renderIfShown(root, "jacket", player, PlayerModelPart.JACKET, pose, skinConsumer);
        renderIfShown(root, "hat", player, PlayerModelPart.HAT, pose, skinConsumer);
        renderIfShown(root, "left_sleeve", player, PlayerModelPart.LEFT_SLEEVE, pose, skinConsumer);
        renderIfShown(root, "right_sleeve", player, PlayerModelPart.RIGHT_SLEEVE, pose, skinConsumer);
        // Y su saco en la cadera, como en el mundo
        if (Config.SHOW_POUCH.get()) {
            pose.pushPose();
            root.getChild("body").translateAndRotate(pose);
            Pouch.render(pose, graphics.bufferSource().getBuffer(RenderType.entityTranslucent(Pouch.TEXTURE)), light, overlay);
            pose.popPose();
        }
        pose.popPose();

        graphics.flush();
        // La luz de siempre para los objetos de los menús
        Lighting.setupFor3DItems();
        pose.popPose();
    }

    // Las capas de fuera de la skin (gorro, chaqueta, mangas, pantalón) solo si el jugador las tiene activadas
    private static void renderIfShown(ModelPart root, String name, AbstractClientPlayer player, PlayerModelPart part,
            PoseStack pose, VertexConsumer consumer) {
        if (player.isModelPartShown(part)) {
            root.getChild(name).render(pose, consumer, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        }
    }
}
