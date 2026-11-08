package com.comfyghoster.comfyscompanions.client;

import com.comfyghoster.comfyscompanions.ComfysCompanions;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;

// Los miembros "con articulación": piernas con rodilla y brazos con codo. El modelo de jugador de Minecraft tiene brazos y
// piernas de una sola pieza (12 píxeles), así que aquí se dibujan en dos mitades de 6 (muslo/pantorrilla, brazo/antebrazo)
// que se pueden doblar por la mitad. Las texturas son las de la propia skin: la mitad de arriba usa las 6 primeras filas
// de la pierna o el brazo y la de abajo las 6 siguientes (por eso la segunda mitad empieza 6 filas más abajo en la skin)
public final class LimbModels {
    public static final ModelLayerLocation KNEES = location("asha_knees");
    public static final ModelLayerLocation ARMS_SLIM = location("elbow_arms_slim");
    public static final ModelLayerLocation ARMS_WIDE = location("elbow_arms_wide");

    private LimbModels() {
    }

    private static ModelLayerLocation location(String name) {
        return new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(ComfysCompanions.MODID, name), "main");
    }

    // --- Piernas: "right_thigh", "left_thigh" y sus capas de pantalón, cada una con un hijo "shin" (la pantorrilla)
    public static LayerDefinition createKnees() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        addLeg(root, "right_thigh", 0, 16, -1.9f, CubeDeformation.NONE);
        addLeg(root, "left_thigh", 16, 48, 1.9f, CubeDeformation.NONE);
        addLeg(root, "right_pants_thigh", 0, 32, -1.9f, new CubeDeformation(0.25f));
        addLeg(root, "left_pants_thigh", 0, 48, 1.9f, new CubeDeformation(0.25f));
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static void addLeg(PartDefinition root, String name, int u, int v, float x, CubeDeformation grow) {
        PartDefinition thigh = root.addOrReplaceChild(name,
                CubeListBuilder.create().texOffs(u, v).addBox(-2.0f, 0.0f, -2.0f, 4.0f, 6.0f, 4.0f, grow),
                PartPose.offset(x, 12.0f, 0.0f));
        thigh.addOrReplaceChild("shin",
                CubeListBuilder.create().texOffs(u, v + 6).addBox(-2.0f, 0.0f, -2.0f, 4.0f, 6.0f, 4.0f, grow),
                PartPose.offset(0.0f, 6.0f, 0.0f));
    }

    // --- Brazos: "right_arm", "left_arm" y sus mangas, cada uno con un hijo "forearm" (el antebrazo). Fino (3 píxeles de
    // ancho, como Alex) o ancho (4, como Steve)
    public static LayerDefinition createArms(boolean slim) {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        float width = slim ? 3.0f : 4.0f;
        float rightX = slim ? -2.0f : -3.0f;
        float shoulderY = slim ? 2.5f : 2.0f;
        addArm(root, "right_arm", 40, 16, rightX, width, -5.0f, shoulderY, CubeDeformation.NONE);
        addArm(root, "left_arm", 32, 48, -1.0f, width, 5.0f, shoulderY, CubeDeformation.NONE);
        addArm(root, "right_sleeve", 40, 32, rightX, width, -5.0f, shoulderY, new CubeDeformation(0.25f));
        addArm(root, "left_sleeve", 48, 48, -1.0f, width, 5.0f, shoulderY, new CubeDeformation(0.25f));
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static void addArm(PartDefinition root, String name, int u, int v, float x, float width, float pivotX, float pivotY,
            CubeDeformation grow) {
        PartDefinition arm = root.addOrReplaceChild(name,
                CubeListBuilder.create().texOffs(u, v).addBox(x, -2.0f, -2.0f, width, 6.0f, 4.0f, grow),
                PartPose.offset(pivotX, pivotY, 0.0f));
        // El brazo de arriba va de y = -2 a y = 4 (6 píxeles), así que el codo está a 4 píxeles del hombro: justo donde acaba
        // el brazo de arriba y empieza el antebrazo (antes estaba a 6 y quedaba un hueco de 2 píxeles entre los dos)
        arm.addOrReplaceChild("forearm",
                CubeListBuilder.create().texOffs(u, v + 6).addBox(x, 0.0f, -2.0f, width, 6.0f, 4.0f, grow),
                PartPose.offset(0.0f, 4.0f, 0.0f));
    }
}
