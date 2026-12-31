package com.comfyghoster.comfyscore.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.comfyghoster.comfyscore.client.BendGate;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import dev.kosmx.playerAnim.impl.animation.BendHelper;
import net.minecraft.client.model.geom.ModelPart;

// Un Mixin "engancha" código nuestro a un método de otro (aquí, de Player Animator). Por BendHelper.bend pasan TODOS los dobleces de
// Player Animator (de cualquier mod) antes de llegar a bendy-lib. Aquí se hacen dos cosas:
//  1) cheaperBend: se cambia el doblez por 0 cuando no se iba a notar o los dobleces están apagados (ver BendGate), y bendy-lib no
//     recalcula la pieza.
//  2) safeBend: si la pieza no tiene su "doblez" preparado (pasa cuando EMF o ETF rehacen los modelos, o con modelos de otros mods),
//     bendy-lib fallaba con "getAndActivateMutator is null" y el muñeco del retrato del HUD dejaba de dibujarse a ratos. Ahora la pieza
//     simplemente se queda recta.
// "require = 0": si otra versión de Player Animator cambia este método, no pasa nada (solo se pierde esto)
@Mixin(value = BendHelper.class, remap = false)
public abstract class BendHelperMixin {
    @ModifyVariable(method = "bend(Lnet/minecraft/client/model/geom/ModelPart;FF)V", at = @At("HEAD"), argsOnly = true, ordinal = 1,
            require = 0, remap = false)
    private float comfyscore$cheaperBend(float rotation) {
        return BendGate.filter(rotation);
    }

    @WrapMethod(method = "bend(Lnet/minecraft/client/model/geom/ModelPart;FF)V", require = 0, remap = false)
    private void comfyscore$safeBend(ModelPart part, float axis, float rotation, Operation<Void> original) {
        try {
            original.call(part, axis, rotation);
        } catch (NullPointerException e) {
            // (sin doblez: recta)
        }
    }
}
