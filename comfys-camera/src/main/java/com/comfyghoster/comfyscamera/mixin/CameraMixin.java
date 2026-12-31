package com.comfyghoster.comfyscamera.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfyscamera.Config;
import com.comfyghoster.comfyscamera.client.CameraHandoff;
import com.comfyghoster.comfyscamera.client.FirstPersonStability;
import com.comfyghoster.comfyscamera.client.ShoulderCamera;
import com.comfyghoster.comfyscamera.client.ViewTransition;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;

// Al terminar de colocar la cámara: con una de las vistas de este mod (al hombro, cenital o frontal), se pone en su sitio
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    private float eyeHeight;
    @Shadow
    private float eyeHeightOld;

    @Shadow
    protected abstract void setPosition(Vec3 pos);

    // (la de NeoForge, con inclinación de lado)
    @Shadow(remap = false)
    protected abstract void setRotation(float yaw, float pitch, float roll);

    @Inject(method = "setup", at = @At("TAIL"))
    private void comfyscamera$shoulder(BlockGetter level, Entity entity, boolean detached, boolean thirdPersonReverse, float partialTick,
            CallbackInfo ci) {
        ShoulderCamera.setInLevel(true);
        // Primera persona: la altura de los ojos se suaviza al subir escalones (FirstPersonStability)
        if (!detached && entity == Minecraft.getInstance().player && Config.SPEC.isLoaded()) {
            Vec3 pos = ((Camera) (Object) this).getPosition();
            double y = FirstPersonStability.smoothEyeY(Minecraft.getInstance().player, pos.y);
            if (y != pos.y) {
                this.setPosition(new Vec3(pos.x, y, pos.z));
            }
            // (para que la transición sepa de dónde sale; hacia la primera persona se va aún en tercera)
            ViewTransition.frame((Camera) (Object) this, entity, ((Camera) (Object) this).getPosition(), partialTick);
            return;
        }
        // (fuera de la primera persona no hay escalón que suavizar: al volver se empieza de cero)
        FirstPersonStability.reset();
        if (!detached || entity != Minecraft.getInstance().player) {
            return;
        }
        // Los ojos, como los calcula la propia cámara (con la altura de los ojos suavizada al agacharse)
        Vec3 eye = new Vec3(Mth.lerp(partialTick, entity.xo, entity.getX()),
                Mth.lerp(partialTick, entity.yo, entity.getY()) + Mth.lerp(partialTick, this.eyeHeightOld, this.eyeHeight),
                Mth.lerp(partialTick, entity.zo, entity.getZ()));
        if (ShoulderCamera.isManaged()) {
            this.setPosition(ShoulderCamera.position((Camera) (Object) this, entity, eye));
        }
        // El vuelo del traspaso (tras una cinemática): desde donde acabó hasta los ojos o hasta el hombro (CameraHandoff)
        double[] handoff = thirdPersonReverse ? null : CameraHandoff.frame((Camera) (Object) this, entity, eye, partialTick);
        if (handoff != null) {
            this.setRotation((float) handoff[3], (float) handoff[4], (float) handoff[5]);
            this.setPosition(new Vec3(handoff[0], handoff[1], handoff[2]));
        }
        // El paso suave de una vista a otra (F5)
        double[] move = ViewTransition.frame((Camera) (Object) this, entity, eye, partialTick);
        if (move != null) {
            this.setRotation((float) move[3], (float) move[4], ((Camera) (Object) this).getRoll());
            this.setPosition(new Vec3(move[0], move[1], move[2]));
        }
    }
}
