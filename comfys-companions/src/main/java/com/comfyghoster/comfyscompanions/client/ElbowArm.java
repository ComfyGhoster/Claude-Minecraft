package com.comfyghoster.comfyscompanions.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.geom.ModelPart;

import org.joml.Quaternionf;
import org.joml.Vector3f;

// Un brazo con codo: el brazo y su manga dibujados en dos mitades (ver LimbModels), que se doblan por la mitad.
//
// El brazo "de serie" del modelo (el de una sola pieza) se esconde mientras esto se dibuja. Pero el objeto que lleva en la
// mano sigue su posición, así que al doblar el codo se le pone a ese brazo escondido una postura "virtual": la que haría
// que su mano quedase donde queda de verdad la mano del brazo doblado. Así el objeto sigue pegado a la mano.
public final class ElbowArm {
    // Distancia (píxeles) del hombro al codo
    private static final float UPPER_LENGTH = 4.0f;

    private final ModelPart arm;
    private final ModelPart forearm;
    private final ModelPart sleeve;
    private final ModelPart sleeveForearm;

    public ElbowArm(ModelPart root, boolean right) {
        this.arm = root.getChild(right ? "right_arm" : "left_arm");
        this.forearm = arm.getChild("forearm");
        this.sleeve = root.getChild(right ? "right_sleeve" : "left_sleeve");
        this.sleeveForearm = sleeve.getChild("forearm");
    }

    // Coloca el brazo como el brazo de serie "vanilla" (hombro y giro) y dobla el antebrazo "flex" radianes hacia delante
    // (con "inward" radianes de giro hacia dentro). Después deja en "vanilla" la postura virtual para el objeto de la mano
    public void pose(ModelPart vanilla, float flex, float inward) {
        arm.copyFrom(vanilla);
        sleeve.copyFrom(vanilla);
        forearm.xRot = -flex;
        forearm.yRot = inward;
        sleeveForearm.xRot = -flex;
        sleeveForearm.yRot = inward;

        // Giro del brazo entero (el del antebrazo) = giro del brazo × giro del codo
        Quaternionf upper = new Quaternionf().rotationZYX(vanilla.zRot, vanilla.yRot, vanilla.xRot);
        Quaternionf lower = new Quaternionf().rotationZYX(0.0f, inward, -flex);
        Quaternionf whole = new Quaternionf(upper).mul(lower);
        // El codo está a 4 píxeles del hombro; el hombro virtual está 4 píxeles "antes" del codo en la dirección del antebrazo
        Vector3f elbow = new Vector3f(0.0f, UPPER_LENGTH, 0.0f).rotate(upper).add(vanilla.x, vanilla.y, vanilla.z);
        Vector3f shoulder = elbow.sub(new Vector3f(0.0f, UPPER_LENGTH, 0.0f).rotate(whole));
        Vector3f angles = whole.getEulerAnglesZYX(new Vector3f());
        vanilla.setPos(shoulder.x, shoulder.y, shoulder.z);
        vanilla.xRot = angles.x;
        vanilla.yRot = angles.y;
        vanilla.zRot = angles.z;
    }

    public void render(PoseStack poseStack, VertexConsumer consumer, int packedLight, int packedOverlay, int color, boolean withSleeve) {
        arm.render(poseStack, consumer, packedLight, packedOverlay, color);
        if (withSleeve) {
            sleeve.render(poseStack, consumer, packedLight, packedOverlay, color);
        }
    }
}
