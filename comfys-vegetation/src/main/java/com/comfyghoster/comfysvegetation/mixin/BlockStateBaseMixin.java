package com.comfyghoster.comfysvegetation.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.comfyghoster.comfysvegetation.Config;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

// Un Mixin "engancha" código nuestro a un método de Minecraft. Aquí, a la pregunta "¿qué forma tiene este bloque para chocar con
// él?" (getCollisionShape): las hojas (las de Minecraft y las de otros mods, que están en la etiqueta minecraft:leaves) no tienen
// forma, así que se atraviesan desde cualquier lado. La única excepción es su cara de ARRIBA, si está al descubierto (si encima
// hay otras hojas o algo sólido, no cuenta): ahí sí se puede estar de pie, para subirse a los árboles. Solo vale para quien está
// con los pies a la altura de esa cara o por encima, y no si se agacha: agachado se hunde entre las hojas y baja por dentro
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStateBaseMixin {
    @Inject(method = "getCollisionShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;"
            + "Lnet/minecraft/world/phys/shapes/CollisionContext;)Lnet/minecraft/world/phys/shapes/VoxelShape;",
            at = @At("HEAD"), cancellable = true)
    private void comfysvegetation$passableLeaves(BlockGetter level, BlockPos pos, CollisionContext context,
            CallbackInfoReturnable<VoxelShape> cir) {
        BlockState self = (BlockState) (Object) this;
        if (!self.is(BlockTags.LEAVES) || !Config.PASSABLE_LEAVES.get()) {
            return;
        }
        BlockPos above = pos.above();
        BlockState aboveState = level.getBlockState(above);
        boolean uncovered = !aboveState.is(BlockTags.LEAVES) && !aboveState.isFaceSturdy(level, above, Direction.DOWN);
        if (uncovered && context.isAbove(Shapes.block(), pos, false) && !context.isDescending() && !comfysvegetation$sinking(context)) {
            cir.setReturnValue(Shapes.block());
        } else {
            cir.setReturnValue(Shapes.empty());
        }
    }

    // ¿Es alguien que se está hundiendo (cayó de alto sobre hojas)? Entonces la cara de arriba tampoco es sólida para él
    private static boolean comfysvegetation$sinking(CollisionContext context) {
        return context instanceof net.minecraft.world.phys.shapes.EntityCollisionContext ec && ec.getEntity() != null
                && com.comfyghoster.comfysvegetation.LeafFall.SINKERS.contains(ec.getEntity().getUUID());
    }
}
