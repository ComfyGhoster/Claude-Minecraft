package com.comfyghoster.comfysatmosphere.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfysatmosphere.glow.DynamicLights;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

// LUCES DINÁMICAS EN LOS COFRES, CARTELES, PARTÍCULAS... (fase 3): lo que Minecraft ilumina preguntando la luz de un bloque mientras dibuja
// (no el terreno: ese lo hace Sodium y lo ilumina el shader). Solo en el hilo de dibujo (DynamicLights.boost lo comprueba): los trozos de
// mundo que se construyen en otros hilos no se tocan
@Mixin(LevelRenderer.class)
public abstract class LevelRendererLightMixin {
    @Inject(method = "getLightColor(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)I",
            at = @At("RETURN"), cancellable = true)
    private static void comfysatmosphere$dynamicLight(BlockAndTintGetter level, BlockState state, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        int packed = cir.getReturnValueI();
        int block = (packed & 0xFFFF) >> 4;
        int boosted = DynamicLights.boost(block, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        if (boosted != block) {
            cir.setReturnValue((packed & 0xFFFF0000) | (boosted << 4));
        }
    }
}
