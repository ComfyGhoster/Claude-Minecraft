package com.comfyghoster.comfyscombat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfyscombat.client.ReachHighlight;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

// Minecraft pregunta con "shouldEntityAppearGlowing" si cada entidad se dibuja con el contorno del efecto Brillo. Aquí se le
// añade una respuesta: "sí" también para los enemigos al alcance de tu golpe (ReachHighlight). Como es una pregunta de tu
// pantalla, nadie más ve ese contorno. El color es el blanco del Brillo (o el de su equipo, si está en uno)
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void comfyscombat$reachOutline(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (ReachHighlight.isHighlighted(entity)) {
            if (entity.isCurrentlyGlowing()) {
                ReachHighlight.markRealGlow();
            }
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "shouldEntityAppearGlowing", at = @At("RETURN"))
    private void comfyscombat$realGlow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && !ReachHighlight.isHighlighted(entity)) {
            ReachHighlight.markRealGlow();
        }
    }
}
