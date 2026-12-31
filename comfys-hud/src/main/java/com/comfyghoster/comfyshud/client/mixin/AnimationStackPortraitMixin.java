package com.comfyghoster.comfyshud.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.comfyghoster.comfyshud.client.PortraitLayers;

import dev.kosmx.playerAnim.api.layered.IAnimation;

// Player Animator (opcional: @Pseudo no falla si no está instalado): la pila de capas de animación de un jugador pregunta "isActive" a cada capa. Mientras se dibuja el retrato del HUD
// o el muñeco del inventario (PortraitLayers.layerShown), solo se dejan pasar las capas permitidas (los ataques y combos, la caída fuerte...):
// la escalada, el nadar, la zambullida, el dash y demás sacarían al muñeco de lugar. Fuera del retrato no cambia NADA (layerShown
// devuelve siempre true)
@Pseudo
@Mixin(targets = "dev.kosmx.playerAnim.api.layered.AnimationStack", remap = false)
public abstract class AnimationStackPortraitMixin {
    @Redirect(method = { "isActive", "get3DTransform" }, at = @At(value = "INVOKE",
            target = "Ldev/kosmx/playerAnim/api/layered/IAnimation;isActive()Z", remap = false), remap = false)
    private boolean comfyshud$portraitFilter(IAnimation layer) {
        return PortraitLayers.layerShown(layer) && layer.isActive();
    }
}
