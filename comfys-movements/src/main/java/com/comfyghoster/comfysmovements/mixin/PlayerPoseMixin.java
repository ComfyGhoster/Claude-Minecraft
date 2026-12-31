package com.comfyghoster.comfysmovements.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfysmovements.PlayerStates;

import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;

// Minecraft decide la postura del jugador en cada tick con "updatePlayerPose" (de pie, agachado, nadando...). Aquí, justo al
// empezar esa decisión: si está gateando (V) o deslizándose, la postura es la nuestra y no se decide nada más.
// Antes se hacía con la "postura forzada" de Player (setForcedPose), pero otros mods la borran por su cuenta: Reliquified
// Artifacts quita cualquier postura de nadar forzada en mitad del tick (su amuleto Helium Flamingo) y Block Factory's Bosses
// quita la de agachado. Por eso gatear nunca llegaba a verse. Así ya no depende de ellos
@Mixin(Player.class)
public abstract class PlayerPoseMixin {
    // Agachado, Minecraft frena al jugador en el borde de un bloque para que no se caiga. Deslizándose (que cuenta como agachado)
    // eso lo dejaba clavado en el borde: aquí se desactiva para poder bajar bloques y montañas deslizándose
    @Inject(method = "isStayingOnGroundSurface", at = @At("HEAD"), cancellable = true)
    private void comfysmovements$noEdgeBrake(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        if (PlayerStates.isSliding((Player) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "updatePlayerPose", at = @At("HEAD"), cancellable = true)
    private void comfysmovements$ownPose(CallbackInfo ci) {
        Player self = (Player) (Object) this;
        Pose pose = PlayerStates.ownPose(self);
        if (pose != null) {
            self.setPose(pose);
            ci.cancel();
        }
    }
}
