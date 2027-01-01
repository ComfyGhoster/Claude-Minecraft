package com.comfyghoster.comfysatmosphere.mixin;

import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysatmosphere.wind.ParticleWeight;
import com.comfyghoster.comfysatmosphere.wind.WindField;

import net.minecraft.client.particle.Particle;

// EL VIENTO SE LLEVA LAS PARTÍCULAS LIGERAS (humo, ceniza, pétalos, polvo, copos...): cada tick, al moverse, su velocidad se acerca a la del
// aire, más deprisa cuanto menos pesan (ParticleWeight). Las demás ni se miran
@Mixin(Particle.class)
public abstract class ParticleWindMixin {
    @Unique
    private static final Vector3f comfysatmosphere$AIR = new Vector3f();

    @Shadow
    protected double x;
    @Shadow
    protected double y;
    @Shadow
    protected double z;
    @Shadow
    protected double xd;
    @Shadow
    protected double yd;
    @Shadow
    protected double zd;

    @Inject(method = "move(DDD)V", at = @At("HEAD"))
    private void comfysatmosphere$blow(double dx, double dy, double dz, CallbackInfo ci) {
        float light = ParticleWeight.of(getClass());
        if (light <= 0.0f) {
            return;
        }
        WindField.at(x, y, z, comfysatmosphere$AIR);
        if (comfysatmosphere$AIR.lengthSquared() < 1.0e-4f) {
            return;
        }
        xd += (comfysatmosphere$AIR.x * 0.05 - xd) * 0.06 * light;
        yd += comfysatmosphere$AIR.y * 0.05 * 0.06 * light;
        zd += (comfysatmosphere$AIR.z * 0.05 - zd) * 0.06 * light;
    }
}
