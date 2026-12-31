package com.comfyghoster.comfysatmosphere.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysatmosphere.fire.FireTracker;
import com.comfyghoster.comfysatmosphere.shadow.ShadowCasters;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

// Cada vez que cambia un bloque en tu mundo (lo pones, lo rompes, se abre una puerta...), su sección de sombra se rehace
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
    // El color del cielo, teñido según el bioma (ver AtmosphereFog.tintSky)
    @Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
    private void comfysatmosphere$skyColor(net.minecraft.world.phys.Vec3 pos, float partialTick,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<net.minecraft.world.phys.Vec3> cir) {
        ClientLevel level = (ClientLevel) (Object) this;
        // (y después, el rojo de la luna de sangre)
        cir.setReturnValue(com.comfyghoster.comfysatmosphere.sky.LunarEvents.tintSky(level,
                com.comfyghoster.comfysatmosphere.fog.AtmosphereFog.tintSky(level, cir.getReturnValue())));
    }

    @Inject(method = "sendBlockUpdated", at = @At("HEAD"))
    private void comfysatmosphere$blockChanged(BlockPos pos, BlockState oldState, BlockState newState, int flags, CallbackInfo ci) {
        if (oldState != newState) {
            ShadowCasters.markBlock(pos);
            // ¿Ha aparecido o se ha apagado un fuego? (marcas de quemado, brasas, humo)
            FireTracker.onBlockChanged(pos, oldState, newState);
            // ¿Y un bloque que brilla (una antorcha, un farol...)?
            com.comfyghoster.comfysatmosphere.glow.GlowTracker.onBlockChanged(pos, oldState, newState);
            // Y la luz de las luces dinámicas (un muro nuevo la corta; uno roto la deja pasar)
            com.comfyghoster.comfysatmosphere.glow.DynamicLights.onBlockChanged(pos);
        }
    }
}
