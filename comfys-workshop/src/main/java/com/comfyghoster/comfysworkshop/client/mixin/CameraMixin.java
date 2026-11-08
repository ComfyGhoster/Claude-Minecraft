package com.comfyghoster.comfysworkshop.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysworkshop.client.WorkshopCamera;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;

// Un "mixin" es un parche que se añade a una clase de Minecraft. Este se engancha al FINAL de Camera.setup (donde Minecraft
// ya ha puesto la cámara en los ojos del jugador) y, si la mesa está abierta, la mueve hacia la mesa
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    protected abstract void setPosition(Vec3 position);

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Shadow
    public abstract Vec3 getPosition();

    @Shadow
    public abstract float getYRot();

    @Shadow
    public abstract float getXRot();

    @Inject(method = "setup", at = @At("TAIL"))
    private void comfysworkshop$moveToTable(BlockGetter level, Entity entity, boolean detached, boolean thirdPersonReverse,
            float partialTick, CallbackInfo ci) {
        if (!WorkshopCamera.active()) {
            return;
        }
        double[] c = WorkshopCamera.compute(getPosition(), getYRot(), getXRot());
        if (c != null) {
            setPosition(new Vec3(c[0], c[1], c[2]));
            setRotation((float) c[3], (float) c[4]);
        }
    }
}
