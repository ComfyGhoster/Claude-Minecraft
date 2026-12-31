package com.comfyghoster.comfysreload.mixin;

import java.util.concurrent.CompletableFuture;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.comfyghoster.comfysreload.reload.PartialReload;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

// El ÚNICO sitio donde se cuela Comfy's Reload: Options.updateResourcePacks, que es lo que llaman la pantalla de paquetes de
// recursos (al pulsar "Hecho") y la opción de "alto contraste" cuando la lista de paquetes cambia. En vez de la recarga completa,
// PartialReload mira qué ha cambiado y decide. F3+T, el cambio de idioma, los paquetes de servidor y la carga inicial NO pasan por
// aquí: siguen siendo la recarga completa de siempre (F3+T sirve justamente para "rehazlo todo").
// (WrapOperation, de MixinExtras, se puede apilar con otros mods que toquen la misma llamada: un @Redirect chocaría)
@Mixin(Options.class)
public abstract class OptionsMixin {
    @WrapOperation(method = "updateResourcePacks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Minecraft;reloadResourcePacks()Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<Void> comfysreload$partialReload(Minecraft minecraft, Operation<CompletableFuture<Void>> original) {
        return PartialReload.onPackListChanged(minecraft, () -> original.call(minecraft));
    }
}
