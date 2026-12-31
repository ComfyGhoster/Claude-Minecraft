package com.comfyghoster.comfysscarymonsters.client;

import static com.comfyghoster.comfysscarymonsters.client.MobAnimClient.smooth;

import com.comfyghoster.comfysscarymonsters.door.DoorBashGoal;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

// Posturas de las puertas:
// - aporrear (MobAnim.DOOR_BASH): ciclo de 1 s → sube los dos brazos por encima de la cabeza y los deja caer de golpe
//   contra la puerta justo cuando el servidor da el golpe (DoorBashGoal.HIT_TICK), echándose hacia delante
// - llamar (MobAnim.KNOCK): brazo derecho delante dando tres toques, el izquierdo colgando y la cabeza ladeada, "escuchando"
public final class DoorPoses {
    private static final float CYCLE = DoorBashGoal.HIT_INTERVAL;
    // El servidor golpea en el tick HIT_TICK de cada ciclo; los brazos llegan abajo justo ahí
    private static final float SLAM = DoorBashGoal.HIT_TICK;
    private static final float RAISE_START = SLAM - 6.0F;
    // Toques al llamar (mismos ticks que KnockGoal: 6, 14, 22)
    private static final float[] KNOCKS = { 6.0F, 14.0F, 22.0F };

    private DoorPoses() {
    }

    // Brazos (xRot) a lo largo del ciclo: reposo -1,6 → arriba -2,7 → abajo de golpe -1,0 → vuelve a -1,6
    private static float bashArm(float u) {
        if (u < RAISE_START) {
            return -1.6F;
        }
        if (u < SLAM - 1.5F) {
            return Mth.lerp(smooth((u - RAISE_START) / 4.5F), -1.6F, -2.7F);
        }
        if (u < SLAM) {
            return Mth.lerp((u - (SLAM - 1.5F)) / 1.5F, -2.7F, -1.0F);
        }
        return Mth.lerp(smooth((u - SLAM) / (CYCLE - SLAM)), -1.0F, -1.6F);
    }

    // Inclinación: un poco hacia atrás al levantar los brazos, hacia delante al golpear
    static float bashLean(float t) {
        float u = t % CYCLE;
        float g = smooth(t / 4.0F);
        float lean;
        if (u < RAISE_START) {
            lean = 0.0F;
        } else if (u < SLAM - 1.5F) {
            lean = 6.0F * smooth((u - RAISE_START) / 4.5F);
        } else if (u < SLAM) {
            lean = Mth.lerp((u - (SLAM - 1.5F)) / 1.5F, 6.0F, -12.0F);
        } else {
            lean = Mth.lerp(smooth((u - SLAM) / (CYCLE - SLAM)), -12.0F, 0.0F);
        }
        return lean * g;
    }

    static void bash(HumanoidModel<?> model, LivingEntity entity, float partialTick, float t) {
        float g = smooth(t / 4.0F);
        float arm = bashArm(t % CYCLE);
        CrawlClient.blend(model.rightArm, g, arm, 0.0F, -0.15F);
        CrawlClient.blend(model.leftArm, g, arm, 0.0F, 0.15F);
        // (los codos: encogidos con los brazos arriba, casi rectos al golpear)
        float elbow = Mth.lerp(Mth.clamp((-1.0F - arm) / 1.7F, 0.0F, 1.0F), -0.15F, -1.2F);
        Bends.blend(Bends.RIGHT_ARM, g, elbow);
        Bends.blend(Bends.LEFT_ARM, g, elbow);
        CrawlClient.blend(model.head, g, 0.25F, 0.0F, 0.0F);
    }

    static void knock(HumanoidModel<?> model, LivingEntity entity, float partialTick, float t) {
        float g = smooth(t / 4.0F);
        // Cada toque: el brazo va hacia la puerta y vuelve en ~2 ticks
        float tap = 0.0F;
        for (float knock : KNOCKS) {
            tap = Math.max(tap, 1.0F - Math.abs(t - knock) / 2.0F);
        }
        // (el codo doblado; el toque lo da el antebrazo)
        CrawlClient.blend(model.rightArm, g, -0.95F - 0.3F * tap, 0.0F, 0.0F);
        Bends.blend(Bends.RIGHT_ARM, g, -1.15F + 0.75F * tap);
        Bends.blend(Bends.LEFT_ARM, g, -0.25F);
        CrawlClient.blend(model.leftArm, g, 0.1F, 0.0F, -0.05F);
        CrawlClient.blend(model.head, g, 0.1F, 0.0F, 0.25F);
    }
}
