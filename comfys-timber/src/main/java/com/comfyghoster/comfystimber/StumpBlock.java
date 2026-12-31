package com.comfyghoster.comfystimber;

import java.util.List;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

// EL TOCÓN: lo que queda en la base de un árbol talado. Recuerda de qué tronco era (StumpBlockEntity) y se dibuja como ese tronco pero
// más bajo (StumpRenderer), así sirve para la madera de cualquier mod. Se quita con el hacha y suelta su tronco
public class StumpBlock extends BaseEntityBlock {
    public static final MapCodec<StumpBlock> CODEC = simpleCodec(StumpBlock::new);
    // Altura del tocón (en bloques); el árbol que cae parte de aquí
    public static final float HEIGHT = 13.0f / 16.0f;
    private static final VoxelShape SHAPE = Block.box(0.0, 0.0, 0.0, 16.0, 13.0, 16.0);

    public StumpBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new StumpBlockEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof StumpBlockEntity stump && !stump.log().isAir()) {
            return List.of(new ItemStack(stump.log().getBlock()));
        }
        return List.of();
    }
}
