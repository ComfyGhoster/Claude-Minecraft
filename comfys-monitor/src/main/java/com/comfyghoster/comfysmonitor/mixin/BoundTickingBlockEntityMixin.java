package com.comfyghoster.comfysmonitor.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysmonitor.core.EntityStats;
import com.comfyghoster.comfysmonitor.core.Hotspots;
import com.comfyghoster.comfysmonitor.core.Monitor;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

// Cronómetro de la LÓGICA de cada bloque con datos que "piensa" (hornos, tolvas, máquinas...). En Minecraft, cada uno va envuelto en un
// objeto interno de LevelChunk (BoundTickingBlockEntity) que tiene un método tick()
@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$BoundTickingBlockEntity")
public abstract class BoundTickingBlockEntityMixin {
    @Shadow
    @Final
    private BlockEntity blockEntity;

    @Inject(method = "tick", at = @At("HEAD"))
    private void comfysmonitor$start(CallbackInfo ci) {
        if (Monitor.detail) {
            Level level = blockEntity.getLevel();
            EntityStats.blockTickStart(level != null && level.isClientSide);
        }
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void comfysmonitor$end(CallbackInfo ci) {
        if (Monitor.detail) {
            try {
                Level level = blockEntity.getLevel();
                boolean client = level != null && level.isClientSide;
                long dt = EntityStats.blockTickEnd(client, blockEntity.getType());
                if (dt > 0 && !client && Hotspots.tracking) {
                    Hotspots.addTick(blockEntity.getBlockPos().getX() >> 4, blockEntity.getBlockPos().getZ() >> 4, dt);
                }
            } catch (Throwable ignored) {
                // (medir nunca debe romper el juego)
            }
        }
    }
}
