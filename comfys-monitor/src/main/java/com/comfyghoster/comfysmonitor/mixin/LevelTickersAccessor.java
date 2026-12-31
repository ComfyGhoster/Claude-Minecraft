package com.comfyghoster.comfysmonitor.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.TickingBlockEntity;

// Para el mapa de puntos calientes: la lista de bloques con datos que "piensan" en cada tick (Minecraft la guarda sin dar acceso)
@Mixin(Level.class)
public interface LevelTickersAccessor {
    @Accessor("blockEntityTickers")
    List<TickingBlockEntity> comfysmonitor$tickers();
}
