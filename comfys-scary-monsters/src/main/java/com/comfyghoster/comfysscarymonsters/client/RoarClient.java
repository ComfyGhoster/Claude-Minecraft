package com.comfyghoster.comfysscarymonsters.client;

import static com.comfyghoster.comfysscarymonsters.client.MobAnimClient.smooth;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

// Postura del rugido (MobAnim.ROAR), en tres partes:
// 1) se encoge (cabeza abajo, brazos recogidos, se inclina hacia delante) ~1/3 s
// 2) RUGE: cabeza hacia atrás temblando, brazos abiertos, cuerpo echado hacia atrás ~1 s
// 3) vuelve a su postura ~1/3 s
// Si el zombi está gateando, solo levanta y sacude la cabeza (los brazos siguen apoyados en el suelo)
public final class RoarClient {
    private static final float WINDUP_END = 7.0F;
    private static final float ROAR_FULL = 10.0F;
    private static final float RELEASE_START = 24.0F;

    private RoarClient() {
    }

    // Peso de la parte "encogerse" (0..1)
    private static float windup(float t) {
        return t < WINDUP_END ? smooth(t / WINDUP_END) : 1.0F - smooth((t - WINDUP_END) / (ROAR_FULL - WINDUP_END));
    }

    // Peso de la parte "rugir" (0..1)
    private static float roaring(float t) {
        if (t < WINDUP_END) {
            return 0.0F;
        }
        if (t < RELEASE_START) {
            return smooth((t - WINDUP_END) / (ROAR_FULL - WINDUP_END));
        }
        return 1.0F - smooth((t - RELEASE_START) / 6.0F);
    }

    // Inclinación del cuerpo en grados (positivo = hacia atrás)
    static float lean(float t) {
        return -10.0F * windup(t) + 14.0F * roaring(t);
    }

    static void pose(HumanoidModel<?> model, LivingEntity entity, float partialTick, float t, boolean crawling) {
        float w = windup(t);
        float r = roaring(t);
        float age = entity.tickCount + partialTick;
        // Temblor de la cabeza mientras ruge
        float shake = 0.07F * Mth.sin(age * 2.7F) * r;
        float shakeSide = 0.05F * Mth.sin(age * 2.1F + 1.0F) * r;

        if (crawling) {
            // Tumbado: más xRot negativo = cabeza más levantada hacia atrás
            model.head.xRot += -0.45F * r + shake;
            model.head.zRot += shakeSide;
            return;
        }

        // 1) Encogerse: cabeza abajo, brazos recogidos hacia delante y hacia dentro
        if (w > 0.0F) {
            CrawlClient.blend(model.head, w, 0.45F, 0.0F, 0.0F);
            CrawlClient.blend(model.rightArm, w, -0.35F, 0.0F, -0.15F);
            CrawlClient.blend(model.leftArm, w, -0.35F, 0.0F, 0.15F);
            Bends.blend(Bends.RIGHT_ARM, w, -1.3F);
            Bends.blend(Bends.LEFT_ARM, w, -1.3F);
            Bends.blend(Bends.RIGHT_LEG, w, 0.2F);
            Bends.blend(Bends.LEFT_LEG, w, 0.2F);
        }
        // 2) Rugir: cabeza atrás, brazos abiertos hacia los lados, piernas un poco separadas
        if (r > 0.0F) {
            CrawlClient.blend(model.head, r, -0.8F + shake, shakeSide, 0.0F);
            float armShake = 0.05F * Mth.sin(age * 3.1F) * r;
            // xRot -0,6 = algo hacia delante; zRot 1,75 = hacia fuera hasta un poco por encima del hombro
            CrawlClient.blend(model.rightArm, r, -0.6F + armShake, 0.0F, 1.75F);
            CrawlClient.blend(model.leftArm, r, -0.6F - armShake, 0.0F, -1.75F);
            CrawlClient.blend(model.rightLeg, r, 0.0F, 0.0F, 0.12F);
            CrawlClient.blend(model.leftLeg, r, 0.0F, 0.0F, -0.12F);
            Bends.blend(Bends.RIGHT_ARM, r, -0.75F + armShake * 2.0F);
            Bends.blend(Bends.LEFT_ARM, r, -0.75F - armShake * 2.0F);
            Bends.blend(Bends.RIGHT_LEG, r, 0.12F);
            Bends.blend(Bends.LEFT_LEG, r, 0.12F);
        }
    }
}
