package com.comfyghoster.comfysmonitor.mixin;

import java.util.function.Predicate;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfysmonitor.core.Monitor;
import com.comfyghoster.comfysmonitor.core.WorldStats;

import net.minecraft.client.Camera;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.particles.ParticleOptions;

// PARTÍCULAS: cuántas se crean (y de qué tipo), quién las pide y cuánto tardan en pensar (tick) y en dibujarse. Todo pasa por el motor de
// partículas de Minecraft (ParticleEngine). Con el monitor apagado, cada parche solo mira un "sí/no" y se va
@Mixin(ParticleEngine.class)
public abstract class ParticleEngineMixin {
    // Una partícula creada por su tipo ("minecraft:flame"...): se apunta el tipo
    @Inject(method = "createParticle", at = @At("RETURN"))
    private void comfysmonitor$created(ParticleOptions options, double x, double y, double z, double xs, double ys, double zs,
            CallbackInfoReturnable<Particle> cir) {
        if (Monitor.on && Monitor.trackers && cir.getReturnValue() != null) {
            WorldStats.particleCreated(options);
        }
    }

    // TODA partícula nueva entra por aquí (también las de romper bloques): se cuenta y, a veces, se mira quién la pidió
    @Inject(method = "add", at = @At("HEAD"))
    private void comfysmonitor$added(Particle particle, CallbackInfo ci) {
        if (Monitor.on && Monitor.trackers) {
            WorldStats.particleAdded();
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void comfysmonitor$tickStart(CallbackInfo ci) {
        if (Monitor.on && Monitor.trackers) {
            WorldStats.particleTickStart();
        }
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void comfysmonitor$tickEnd(CallbackInfo ci) {
        if (Monitor.on && Monitor.trackers) {
            WorldStats.particleTickEnd();
        }
    }

    @Inject(method = "render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V",
            at = @At("HEAD"))
    private void comfysmonitor$renderStart(LightTexture light, Camera camera, float partialTick, Frustum frustum,
            Predicate<ParticleRenderType> filter, CallbackInfo ci) {
        if (Monitor.on && Monitor.trackers) {
            WorldStats.particleRenderStart();
        }
    }

    @Inject(method = "render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V",
            at = @At("RETURN"))
    private void comfysmonitor$renderEnd(LightTexture light, Camera camera, float partialTick, Frustum frustum,
            Predicate<ParticleRenderType> filter, CallbackInfo ci) {
        if (Monitor.on && Monitor.trackers) {
            WorldStats.particleRenderEnd();
        }
    }
}
