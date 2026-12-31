package com.comfyghoster.comfyscore.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.comfyghoster.comfyscore.client.FirstPersonArms;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.AnimationStack;
import dev.kosmx.playerAnim.api.layered.IAnimation;

// En la pasada de primera persona, Player Animator solo aplica las capas que piden primera persona. Mientras una primera persona de los
// mods Comfy's está encendida (la de Core, FirstPersonArms, o la de Comfy's First Person), se aplican TODAS las capas activas (los
// puñetazos, el dash... no la piden una a una) y esa primera persona encuadra el resultado.
// Antes había tres copias iguales de este Mixin (Combat, Movements y First Person); ahora es uno
@Mixin(value = AnimationStack.class, remap = false)
public abstract class AnimationStackMixin {
    @WrapOperation(method = "get3DTransform", at = @At(value = "INVOKE",
            target = "Ldev/kosmx/playerAnim/api/layered/IAnimation;getFirstPersonMode(F)Ldev/kosmx/playerAnim/api/firstPerson/FirstPersonMode;"))
    private FirstPersonMode comfyscore$allLayersInFirstPerson(IAnimation layer, float tickDelta, Operation<FirstPersonMode> original) {
        FirstPersonMode mode = original.call(layer, tickDelta);
        if (!mode.isEnabled() && FirstPersonArms.allLayers()) {
            return FirstPersonMode.THIRD_PERSON_MODEL;
        }
        return mode;
    }
}
