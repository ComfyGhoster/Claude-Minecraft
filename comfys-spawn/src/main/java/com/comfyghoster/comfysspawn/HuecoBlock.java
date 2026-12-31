package com.comfyghoster.comfysspawn;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;

// EL HUECO de la gran puerta: un bloque INVISIBLE pero sólido. Llena el vano (5 x 7) mientras la puerta está cerrada, para que nadie
// pase a través de las hojas dibujadas. Si le haces clic derecho, busca el núcleo de su puerta y la abre/cierra
public class HuecoBlock extends Block {
    public HuecoBlock(Properties properties) {
        super(properties);
    }

    // INVISIBLE: no tiene modelo; lo que se ve es la hoja de la puerta que dibuja el núcleo
    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    // Deja pasar la luz del cielo (si no, las hojas se verían negras)
    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0f;
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        BlockPos core = GranPuertaBlock.findCore(level, pos);
        if (core == null) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide && level.getBlockEntity(core) instanceof GranPuertaBlockEntity door) {
            door.toggle();
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
