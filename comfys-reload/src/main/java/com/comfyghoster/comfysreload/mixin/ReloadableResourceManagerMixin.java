package com.comfyghoster.comfysreload.mixin;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfysreload.reload.MemoryGuard;

import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.util.Unit;

// Cada recarga COMPLETA del cliente (el arranque, F3+T, la pantalla de paquetes...): la guardia de memoria mide cuánta memoria libre
// necesitó, para saber la próxima vez si cabe. (Solo mira: no cambia nada de la recarga)
@Mixin(ReloadableResourceManager.class)
public abstract class ReloadableResourceManagerMixin {
    @Inject(method = "createReload", at = @At("RETURN"))
    private void comfysreload$watch(Executor background, Executor game, CompletableFuture<Unit> waiting, List<PackResources> packs,
            CallbackInfoReturnable<ReloadInstance> cir) {
        MemoryGuard.watch(cir.getReturnValue());
    }
}
