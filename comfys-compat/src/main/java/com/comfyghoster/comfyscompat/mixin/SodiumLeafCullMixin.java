package com.comfyghoster.comfyscompat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfyscompat.client.InnerLeaves;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

// Sodium pregunta, cara por cara, "¿dibujo esta cara?". Si al otro lado hay una hoja de dentro (que ahora es un cubo OPACO, ver
// SodiumLeafLayerMixin), esa cara queda tapada del todo y nunca se ve: no se dibuja. Solo se mira cuando el vecino es una hoja, para
// no añadir trabajo al resto del terreno
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockOcclusionCache")
public abstract class SodiumLeafCullMixin {
    @Inject(method = "shouldDrawSide", at = @At("HEAD"), cancellable = true, require = 0)
    private void comfyscompat$hiddenByInnerLeaf(BlockState state, BlockGetter level, BlockPos pos, Direction side,
            CallbackInfoReturnable<Boolean> cir) {
        if (!InnerLeaves.enabled) {
            return;
        }
        BlockPos other = pos.relative(side);
        BlockState otherState = level.getBlockState(other);
        if (otherState.getBlock() instanceof LeavesBlock && InnerLeaves.isInner(level, otherState, other)) {
            cir.setReturnValue(false);
        }
    }
}
