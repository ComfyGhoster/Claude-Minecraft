package com.comfyghoster.comfysscarymonsters.client;

import static com.comfyghoster.comfysscarymonsters.client.MobAnimClient.smooth;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;

// Postura de los esqueletos al cambiar de arma (MobAnim.SWAP_WEAPON, 10 ticks): se echa la mano derecha por encima del
// hombro (deja o coge el arco de la espalda; el arco cambia de sitio en el tick 5) y la baja otra vez, mirando de reojo
public final class SkeletonPoses {
    private static final float[] TIMES = { 0.0F, 3.5F, 6.0F, 10.0F };
    // Brazo derecho: hacia delante → por encima y detrás del hombro → abajo
    // (-π = recto hacia arriba; el codo doblado lleva la mano hacia la espalda)
    private static final float[] RIGHT_ARM_X = { -0.9F, -3.0F, -3.0F, -0.9F };
    private static final float[] RIGHT_ARM_Z = { 0.0F, -0.2F, -0.2F, 0.0F };
    private static final float[] RIGHT_ELBOW = { -0.7F, -1.7F, -1.7F, -0.7F };
    private static final float[] HEAD_Y = { 0.0F, 0.35F, 0.35F, 0.0F };

    private SkeletonPoses() {
    }

    static void swap(HumanoidModel<?> model, LivingEntity entity, float partialTick, float t) {
        float w = t < 8.0F ? smooth(t / 2.0F) : 1.0F - smooth((t - 8.0F) / 2.0F);
        CrawlClient.blend(model.rightArm, w, AttackPoses.keys(t, TIMES, RIGHT_ARM_X), 0.0F, AttackPoses.keys(t, TIMES, RIGHT_ARM_Z));
        CrawlClient.blend(model.leftArm, w, -0.3F, 0.0F, 0.1F);
        // (la mano baja por detrás del hombro doblando el codo)
        Bends.blend(Bends.RIGHT_ARM, w, AttackPoses.keys(t, TIMES, RIGHT_ELBOW));
        Bends.blend(Bends.LEFT_ARM, w, -0.6F);
        CrawlClient.blend(model.head, w, model.head.xRot, AttackPoses.keys(t, TIMES, HEAD_Y), 0.0F);
    }
}
