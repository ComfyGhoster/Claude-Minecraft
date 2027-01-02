package com.comfyghoster.comfysatlas.client;

import net.minecraft.client.Minecraft;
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
                if (HandBook.straightArms) {
                    for (var part : new net.minecraft.client.model.geom.ModelPart[] { model.rightArm, model.leftArm }) {
                        part.xRot = part.yRot = part.zRot = 0.0f;
                    }
                    return;
                }
                // La cabeza manda un poco: si miras abajo, el libro baja contigo
                float look = Mth.clamp(model.head.xRot, -0.6f, 0.9f) * 0.35f;
                // (leyendo en grande, mira el libro)
                float near = BookHold.near(entity, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
                model.head.xRot = Mth.lerp(near, model.head.xRot, 0.45f);
                model.head.yRot = Mth.lerp(near, model.head.yRot, 0.0f);
                model.hat.copyFrom(model.head);
                // Al sacarlo: la derecha va al bolsillo y sube con el libro cerrado; la izquierda cruza hasta la tapa y la abre
                float age = BookHold.age(entity, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
                float up = BookHold.carried(age);
                float reach = BookHold.reached(age);
                float open = Mth.clamp(BookHold.open(age), 0.0f, 1.0f);
                float pocket = Mth.clamp(age / BookHold.POCKET, 0.0f, 1.0f);
                float lift = Mth.sin(open * Mth.PI) * 0.22f;
                model.rightArm.xRot = Mth.lerp(up, Mth.lerp(pocket, model.rightArm.xRot, 0.42f), -1.05f + look);
                model.rightArm.yRot = Mth.lerp(up, Mth.lerp(pocket, model.rightArm.yRot, 0.25f), -0.42f);
                model.rightArm.zRot = Mth.lerp(up, Mth.lerp(pocket, model.rightArm.zRot, 0.16f), 0.0f);
                model.leftArm.xRot = Mth.lerp(reach, model.leftArm.xRot, -1.05f + look - lift);
                model.leftArm.yRot = Mth.lerp(reach, model.leftArm.yRot, Mth.lerp(open, 0.95f, 0.42f));
                model.leftArm.zRot = Mth.lerp(reach, model.leftArm.zRot, 0.0f);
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
