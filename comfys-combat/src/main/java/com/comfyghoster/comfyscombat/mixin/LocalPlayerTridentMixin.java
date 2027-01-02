package com.comfyghoster.comfyscombat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.comfyghoster.comfyscombat.client.TridentAim;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import net.minecraft.client.player.LocalPlayer;

// APUNTAR CON EL TRIDENTE NO FRENA (como alzar el mazo). Minecraft pregunta "¿está usando un objeto?" para dejarte al 20 % de la velocidad y para no
// dejarte correr: apuntando con el tridente se le contesta que no. (Con el arco y lo demás, igual que siempre)
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerTridentMixin {
    @ModifyExpressionValue(method = { "aiStep", "canStartSprinting" }, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z"))
    private boolean comfyscombat$freeTrident(boolean using) {
        return using && !TridentAim.movesFreely((LocalPlayer) (Object) this);
    }
}
