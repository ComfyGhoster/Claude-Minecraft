package com.comfyghoster.comfysmovements.mixin;

import java.util.Optional;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfysmovements.ClimbableBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

// onClimbable() es la pregunta de Minecraft "¿está en una escalera?". Al final de ella (si la respuesta era "no"), para los
// JUGADORES miramos si tocan una valla, bambú, cadena... (ClimbableBlocks) y entonces respondemos "sí".
// Va en los dos lados (cliente y servidor): el cliente mueve al jugador y el servidor evita el daño de caída al bajar
@Mixin(LivingEntity.class)
public abstract class LivingEntityClimbMixin {
    // Dónde estaba la última "escalera" (Minecraft lo usa en el mensaje de muerte "se cayó de...")
    @Shadow
    private Optional<BlockPos> lastClimbablePos;

    @Inject(method = "onClimbable", at = @At("RETURN"), cancellable = true)
    private void comfysmovements$climbFencesAndBamboo(CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() || !((Object) this instanceof Player player)) {
            return;
        }
        BlockPos pos = ClimbableBlocks.touching(player);
        if (pos != null) {
            this.lastClimbablePos = Optional.of(pos);
            cir.setReturnValue(true);
        }
    }
}
