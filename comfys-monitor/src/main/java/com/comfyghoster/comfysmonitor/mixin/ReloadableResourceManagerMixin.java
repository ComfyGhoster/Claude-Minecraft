package com.comfyghoster.comfysmonitor.mixin;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfysmonitor.core.ReloadMemory;

import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.util.Unit;

// RECARGAS DE RECURSOS (solo las del cliente: este administrador de recursos solo lo usa el juego, no el servidor).
// Al empezar: arranca la medida de memoria (ReloadMemory), le pasa la lista de oyentes (para reconocerlos luego) y envuelve el
// ejecutor de fondo para saber de qué oyente es cada tarea.
// Al acabar de crear la recarga: le pide a ReloadMemory que escriba el informe cuando termine
@Mixin(ReloadableResourceManager.class)
public abstract class ReloadableResourceManagerMixin {
    @Shadow
    @Final
    private List<PreparableReloadListener> listeners;

    @ModifyVariable(method = "createReload", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private Executor comfysmonitor$beginReload(Executor background) {
        return ReloadMemory.begin(background, listeners);
    }

    @Inject(method = "createReload", at = @At("RETURN"))
    private void comfysmonitor$created(Executor background, Executor game, CompletableFuture<Unit> waiting, List<PackResources> packs,
            CallbackInfoReturnable<ReloadInstance> cir) {
        ReloadMemory.created(cir.getReturnValue());
    }
}
