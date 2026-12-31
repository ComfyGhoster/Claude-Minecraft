package com.comfyghoster.comfysatlas.client;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.util.Mth;
import net.neoforged.fml.common.asm.enumextension.EnumProxy;
import net.neoforged.neoforge.client.IArmPoseTransformer;

// LA POSTURA "SOSTENER EL LIBRO" (tercera persona): los dos brazos hacia delante y un poco hacia dentro, como quien lee un libro abierto.
// Es un valor nuevo del enum HumanoidModel.ArmPose que NeoForge añade al arrancar (ver META-INF/enumextensions.json): este campo le da
// los datos del constructor (dos manos = true, y la función que coloca los brazos)
public final class AtlasArmPose {
    public static final EnumProxy<HumanoidModel.ArmPose> HOLD_BOOK = new EnumProxy<>(HumanoidModel.ArmPose.class, true,
            (IArmPoseTransformer) (model, entity, arm) -> {
                // La cabeza manda un poco: si miras abajo, el libro baja contigo
                float look = Mth.clamp(model.head.xRot, -0.6f, 0.9f) * 0.35f;
                model.rightArm.xRot = -1.05f + look;
                model.rightArm.yRot = -0.42f;
                model.rightArm.zRot = 0.0f;
                model.leftArm.xRot = -1.05f + look;
                model.leftArm.yRot = 0.42f;
                model.leftArm.zRot = 0.0f;
            });

    private AtlasArmPose() {
    }

    public static HumanoidModel.ArmPose get() {
        try {
            return HOLD_BOOK.getValue();
        } catch (RuntimeException e) {
            // (si la extensión del enum no se aplicó, la postura normal)
            return HumanoidModel.ArmPose.ITEM;
        }
    }
}
