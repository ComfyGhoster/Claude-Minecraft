package com.comfyghoster.comfysbehaviours.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfysbehaviours.mechanics.FenceHitbox;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

// Vallas (FenceBlock hereda la colisión de CrossCollisionBlock, que también usan los paneles y barrotes: esos ya miden 1 y no se tocan)
@Mixin(CrossCollisionBlock.class)
public abstract class CrossCollisionBlockMixin {
    @Inject(method = "getCollisionShape", at = @At("RETURN"), cancellable = true)
    private void comfysbehaviours$jumpableFence(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context,
            CallbackInfoReturnable<VoxelShape> cir) {
        if ((Object) this instanceof FenceBlock && FenceHitbox.appliesTo(context)) {
            cir.setReturnValue(FenceHitbox.clip(cir.getReturnValue()));
        }
    }
}
