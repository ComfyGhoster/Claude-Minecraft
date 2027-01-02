package com.comfyghoster.comfystales.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfystales.client.ClientLooks;
import com.mojang.authlib.GameProfile;

import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.PlayerSkin;

// La skin elegida en "Personalizar" (ClientLooks) es la skin de ese jugador para todo: su personaje, su brazo, la lista de jugadores...
@Mixin(PlayerInfo.class)
public abstract class PlayerInfoMixin {
    @Shadow
    @Final
    private GameProfile profile;

    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void comfystales$chosenSkin(CallbackInfoReturnable<PlayerSkin> cir) {
        PlayerSkin own = cir.getReturnValue();
        PlayerSkin chosen = ClientLooks.skin(profile.getId(), own);
        if (chosen != own) {
            cir.setReturnValue(chosen);
        }
    }
}
