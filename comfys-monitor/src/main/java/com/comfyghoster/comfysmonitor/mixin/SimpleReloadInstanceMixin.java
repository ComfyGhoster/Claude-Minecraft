package com.comfyghoster.comfysmonitor.mixin;

import java.util.concurrent.Executor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.comfyghoster.comfysmonitor.core.ReloadMemory;

import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleReloadInstance;

// RECARGAS DE RECURSOS, oyente por oyente: justo antes de que cada oyente empiece, le damos una "barrera" envuelta (para saber cuándo
// acaba de PREPARAR) y un ejecutor del hilo principal envuelto (para medir su fase de APLICAR). No cambia nada de lo que hace el oyente.
// Solo actúa en las recargas del cliente que está midiendo ReloadMemory (las del servidor pasan sin tocar)
@Mixin(SimpleReloadInstance.class)
public abstract class SimpleReloadInstanceMixin {
    private static final String CREATE = "Lnet/minecraft/server/packs/resources/SimpleReloadInstance$StateFactory;create("
            + "Lnet/minecraft/server/packs/resources/PreparableReloadListener$PreparationBarrier;Lnet/minecraft/server/packs/resources/ResourceManager;"
            + "Lnet/minecraft/server/packs/resources/PreparableReloadListener;Ljava/util/concurrent/Executor;Ljava/util/concurrent/Executor;)"
            + "Ljava/util/concurrent/CompletableFuture;";

    @ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = CREATE), index = 0)
    private PreparableReloadListener.PreparationBarrier comfysmonitor$barrier(PreparableReloadListener.PreparationBarrier barrier,
            ResourceManager manager, PreparableReloadListener listener, Executor background, Executor game) {
        return ReloadMemory.wrapBarrier(barrier, listener);
    }

    @ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = CREATE), index = 4)
    private Executor comfysmonitor$game(PreparableReloadListener.PreparationBarrier barrier, ResourceManager manager,
            PreparableReloadListener listener, Executor background, Executor game) {
        return ReloadMemory.wrapGameExecutor(game, listener);
    }

    @ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z"), index = 0)
    private Object comfysmonitor$started(Object future) {
        return ReloadMemory.listenerStarted(future);
    }
}
