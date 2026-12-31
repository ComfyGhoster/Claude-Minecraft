package com.comfyghoster.comfysmonitor.mixin;

import java.util.function.Consumer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysmonitor.core.EntityStats;
import com.comfyghoster.comfysmonitor.core.Hotspots;
import com.comfyghoster.comfysmonitor.core.Monitor;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

// Cronómetro de la LÓGICA de cada entidad (su "tick": moverse, pensar, buscar camino...). Minecraft hace el tick de cada entidad a
// través de guardEntityTick, en el servidor (ServerLevel) y también en el cliente (ClientLevel)
@Mixin(Level.class)
public abstract class LevelMixin {
    @Inject(method = "guardEntityTick", at = @At("HEAD"))
    private void comfysmonitor$start(Consumer<Entity> consumer, Entity entity, CallbackInfo ci) {
        if (Monitor.detail) {
            EntityStats.entityTickStart(((Level) (Object) this).isClientSide);
        }
    }

    @Inject(method = "guardEntityTick", at = @At("RETURN"))
    private void comfysmonitor$end(Consumer<Entity> consumer, Entity entity, CallbackInfo ci) {
        if (Monitor.detail) {
            try {
                boolean client = ((Level) (Object) this).isClientSide;
                long dt = EntityStats.entityTickEnd(client, entity.getType());
                // (con la pestaña Mundo abierta: lo que tarda cada chunk, para los puntos calientes)
                if (dt > 0 && !client && Hotspots.tracking) {
                    Hotspots.addTick(entity.getBlockX() >> 4, entity.getBlockZ() >> 4, dt);
                }
            } catch (Throwable ignored) {
                // (medir nunca debe romper el juego)
            }
        }
    }
}
