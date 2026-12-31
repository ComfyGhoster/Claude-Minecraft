package com.comfyghoster.comfyshud.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfyshud.PouchBag;

import net.minecraft.server.level.ServerPlayer;

// Los huecos de la mochila en el servidor: justo antes de mandarle el inventario al jugador (al entrar y al reaparecer), cuando ya se han
// cargado sus datos y ya se sabe si su juego también tiene la mochila
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerPouchMixin {
    @Inject(method = "initInventoryMenu", at = @At("HEAD"))
    private void comfyshud$addPouch(CallbackInfo ci) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        if (self.connection != null && self.connection.hasChannel(PouchBag.CreativeSet.TYPE)) {
            PouchBag.addSlots(self);
        }
    }
}
