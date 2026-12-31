package com.comfyghoster.comfyscompat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.comfyghoster.comfyscompat.client.InnerLeaves;
import com.comfyghoster.comfyscompat.client.SodiumBlockContext;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

// Sodium, al construir el terreno, elige para cada bloque su capa (con huecos o opaca) y luego le pide al modelo sus caras. Justo antes
// de pedirlas: si es una hoja rodeada por los 6 lados, se cambia a la capa OPACA ("modo rápido" solo para las hojas de dentro)
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer")
public abstract class SodiumLeafLayerMixin {
    @Inject(method = "renderModel", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/fabricmc/fabric/api/renderer/v1/model/FabricBakedModel;emitBlockQuads(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Ljava/util/function/Supplier;Lnet/fabricmc/fabric/api/renderer/v1/render/RenderContext;)V"))
    private void comfyscompat$innerLeavesOpaque(BakedModel model, BlockState state, BlockPos pos, BlockPos origin, CallbackInfo ci) {
        SodiumBlockContext context = (SodiumBlockContext) this;
        if (InnerLeaves.isInner(context.comfyscompat$level(), state, pos)) {
            context.comfyscompat$setType(RenderType.solid());
        }
    }
}
