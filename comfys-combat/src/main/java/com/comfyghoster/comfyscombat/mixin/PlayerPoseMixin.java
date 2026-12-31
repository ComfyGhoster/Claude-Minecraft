package com.comfyghoster.comfyscombat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfyscombat.Downed;

import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;

// Minecraft decide la postura del jugador en cada tick con "updatePlayerPose" (de pie, agachado, nadando...). Derribado,
// la postura es siempre la de gatear (Minecraft la llama SWIMMING): 0,6 bloques de alto y despacio. Se hace aquí y no con la
// "postura forzada" porque otros mods la borran por su cuenta. En los dos lados: el servidor y tu ordenador
@Mixin(Player.class)
public abstract class PlayerPoseMixin {
    @Inject(method = "updatePlayerPose", at = @At("HEAD"), cancellable = true)
    private void comfyscombat$downedPose(CallbackInfo ci) {
        Player self = (Player) (Object) this;
        if (Downed.isDowned(self)) {
            self.setPose(Pose.SWIMMING);
            ci.cancel();
        }
    }
}
