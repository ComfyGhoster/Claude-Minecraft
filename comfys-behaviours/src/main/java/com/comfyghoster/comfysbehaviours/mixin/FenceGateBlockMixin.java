package com.comfyghoster.comfysbehaviours.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfysbehaviours.mechanics.FenceHitbox;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

// Puertas de valla cerradas (abiertas no chocan: la forma vacía se deja igual)
@Mixin(FenceGateBlock.class)
public abstract class FenceGateBlockMixin {
    @Inject(method = "getCollisionShape", at = @At("RETURN"), cancellable = true)
    private void comfysbehaviours$jumpableGate(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context,
            CallbackInfoReturnable<VoxelShape> cir) {
        if (FenceHitbox.appliesTo(context)) {
            cir.setReturnValue(FenceHitbox.clip(cir.getReturnValue()));
        }
    }
}
