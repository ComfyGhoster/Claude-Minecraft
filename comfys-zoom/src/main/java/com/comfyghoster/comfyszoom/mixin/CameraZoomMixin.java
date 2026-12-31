package com.comfyghoster.comfyszoom.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfyszoom.client.Zoom;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;

// EN TERCERA PERSONA, AL HACER ZOOM: la cámara va desde donde esté (detrás, o al hombro con Comfy's Camera) hasta los OJOS del personaje.
// Al llegar, la cámara deja de estar "fuera" (detached = false): Minecraft ya no dibuja al propio personaje, como en primera persona, y
// desde ahí se ve el zoom. Prioridad alta: se aplica DESPUÉS de la cámara al hombro (que también coloca la cámara al final de setup)
@Mixin(value = Camera.class, priority = 2000)
public abstract class CameraZoomMixin {
    @Shadow
    private boolean detached;
    @Shadow
    private float eyeHeight;
    @Shadow
    private float eyeHeightOld;

    @Shadow
    public abstract Vec3 getPosition();

    @Shadow
    protected abstract void setPosition(Vec3 pos);

    @Inject(method = "setup", at = @At("TAIL"))
    private void comfyszoom$enterHead(BlockGetter level, Entity entity, boolean detached, boolean thirdPersonReverse, float partialTick,
            CallbackInfo ci) {
        if (!detached || entity != Minecraft.getInstance().player) {
            return;
        }
        float enter = Zoom.enterHead();
        if (enter <= 0.0f) {
            return;
        }
        Vec3 eye = new Vec3(Mth.lerp(partialTick, entity.xo, entity.getX()),
                Mth.lerp(partialTick, entity.yo, entity.getY()) + Mth.lerp(partialTick, this.eyeHeightOld, this.eyeHeight),
                Mth.lerp(partialTick, entity.zo, entity.getZ()));
        Vec3 from = this.getPosition();
        this.setPosition(from.add(eye.subtract(from).scale(enter)));
        if (enter >= 0.97f) {
            this.detached = false;
        }
    }
}
