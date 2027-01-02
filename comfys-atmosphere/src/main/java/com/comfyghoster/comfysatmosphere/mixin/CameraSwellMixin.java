package com.comfyghoster.comfysatmosphere.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfysatmosphere.water.Swell;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;

// La cámara sube y baja con las olas (Swell). Con prioridad alta: lo último, después de que Comfy's Camera y los demás la coloquen
@Mixin(value = Camera.class, priority = 1500)
public abstract class CameraSwellMixin {
    @Shadow
    protected abstract void setPosition(Vec3 pos);

    @Inject(method = "setup", at = @At("TAIL"))
    private void comfysatmosphere$swell(BlockGetter level, Entity entity, boolean detached, boolean thirdPersonReverse, float partialTick, CallbackInfo ci) {
        Vec3 pos = ((Camera) (Object) this).getPosition();
        Vec3 lifted = Swell.camera(pos, entity, partialTick);
        if (lifted != pos) {
            this.setPosition(lifted);
        }
    }

    @Inject(method = "getFluidInCamera", at = @At("RETURN"), cancellable = true)
    private void comfysatmosphere$swellFluid(CallbackInfoReturnable<FogType> cir) {
        FogType known = cir.getReturnValue();
        FogType now = Swell.fluid((Camera) (Object) this, known);
        if (now != known) {
            cir.setReturnValue(now);
        }
    }
}
