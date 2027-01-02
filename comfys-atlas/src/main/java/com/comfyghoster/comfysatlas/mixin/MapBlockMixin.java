package com.comfyghoster.comfysatlas.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysatlas.client.map.MapScanner;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

// Cambia un bloque a la vista (un creeper, lo que construyes...): su trozo del mapa se vuelve a dibujar enseguida
@Mixin(ClientLevel.class)
public abstract class MapBlockMixin {
    @Inject(method = "sendBlockUpdated", at = @At("HEAD"))
    private void comfysatlas$redraw(BlockPos pos, BlockState before, BlockState after, int flags, CallbackInfo info) {
        if (before != after) {
            MapScanner.blockChanged((ClientLevel) (Object) this, pos);
        }
    }
}
