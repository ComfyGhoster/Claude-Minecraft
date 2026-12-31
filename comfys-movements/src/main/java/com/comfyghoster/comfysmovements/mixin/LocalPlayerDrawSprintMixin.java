package com.comfyghoster.comfysmovements.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import com.comfyghoster.comfysmovements.client.DrawSprint;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

// CORRER MIENTRAS SE TENSA (DrawSprint). Minecraft pregunta tres veces "¿está usando un objeto?": para frenarlo, y dos para no dejarle empezar a
// correr. Tensando un arco o una ballesta se le contesta que no; a la primera, solo si corre o quiere correr
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerDrawSprintMixin {
    @Shadow
    protected int sprintTriggerTime;

    @Shadow
    private boolean hasEnoughFoodToStartSprinting() {
        throw new AssertionError();
    }

    @ModifyExpressionValue(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z", ordinal = 0))
    private boolean comfysmovements$noSlowdown(boolean using) {
        LocalPlayer player = (LocalPlayer) (Object) this;
        boolean twice = DrawSprint.doubleTap(player);
        if (!using || !DrawSprint.allows(player)
                || !DrawSprint.runs(player, twice || Minecraft.getInstance().options.keySprint.isDown(), hasEnoughFoodToStartSprinting())) {
            return using;
        }
        if (twice) {
            sprintTriggerTime = 7;
        }
        // (Comfy's Combat multiplica por 5 al cargar la ballesta para compensar ese freno: sin freno, sobra)
        player.input.forwardImpulse = Mth.clamp(player.input.forwardImpulse, -1.0f, 1.0f);
        player.input.leftImpulse = Mth.clamp(player.input.leftImpulse, -1.0f, 1.0f);
        return false;
    }

    @ModifyExpressionValue(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z", ordinal = 1))
    private boolean comfysmovements$startWithKey(boolean using) {
        return using && !DrawSprint.allows((LocalPlayer) (Object) this);
    }

    @ModifyExpressionValue(method = "canStartSprinting", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z"))
    private boolean comfysmovements$canStart(boolean using) {
        return using && !DrawSprint.allows((LocalPlayer) (Object) this);
    }
}
