package com.comfyghoster.comfysatmosphere.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfysatmosphere.glow.DynamicLights;

import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

// LUCES DINÁMICAS EN LAS ENTIDADES (fase 3): la luz con la que se dibuja cada entidad (mobs, jugadores, objetos tirados, lo que llevan en
// la mano y también tus brazos en primera persona) es la mayor entre la de Minecraft y la luz dinámica en su posición exacta (la de la
// "sonda de luz" de Minecraft: más o menos sus ojos). El color lo pone después el shader de entidades. Va en el DISPATCHER (por donde
// pasa el número final, también el de tu mano en primera persona) y no en EntityRenderer: así otros mods que retocan ese número (Firelight)
// no pisan la luz dinámica
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRendererLightMixin {
    @Inject(method = "getPackedLightCoords", at = @At("RETURN"), cancellable = true)
    private void comfysatmosphere$dynamicLight(Entity entity, float partialTick, CallbackInfoReturnable<Integer> cir) {
        int packed = cir.getReturnValueI();
        // (empaquetado de Minecraft: luz de bloques en los bits 4-15, la del cielo en los 20-31)
        int block = (packed & 0xFFFF) >> 4;
        Vec3 probe = entity.getLightProbePosition(partialTick);
        int boosted = DynamicLights.boost(block, probe.x, probe.y, probe.z);
        if (boosted != block) {
            cir.setReturnValue((packed & 0xFFFF0000) | (boosted << 4));
        }
    }
}
