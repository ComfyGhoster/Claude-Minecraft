package com.comfyghoster.comfysvegetation;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

// Los bloques: la planta de hoja grande y la flor lanzadora (las dos son plantas sin colisión, como las flores)
public final class VegBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ComfysVegetation.MODID);

    public static final DeferredBlock<GreatLeafPlant> GREAT_LEAF_PLANT = BLOCKS.register("great_leaf_plant",
            () -> new GreatLeafPlant(plantProps(MapColor.PLANT)));
    public static final DeferredBlock<LaunchBlossom> LAUNCH_BLOSSOM = BLOCKS.register("launch_blossom",
            () -> new LaunchBlossom(plantProps(MapColor.COLOR_PINK).lightLevel(state -> 4)));

    private VegBlocks() {
    }

    private static BlockBehaviour.Properties plantProps(MapColor color) {
        return BlockBehaviour.Properties.of().mapColor(color).noCollission().instabreak().sound(SoundType.GRASS)
                .offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY);
    }

    // La planta de hoja grande: al romperla suelta una Hoja grande (ver su tabla de botín)
    public static final class GreatLeafPlant extends BushBlock {
        public static final MapCodec<GreatLeafPlant> CODEC = simpleCodec(GreatLeafPlant::new);
        private static final VoxelShape SHAPE = Block.box(2.0, 0.0, 2.0, 14.0, 15.0, 14.0);

        public GreatLeafPlant(BlockBehaviour.Properties props) {
            super(props);
        }

        @Override
        protected MapCodec<? extends BushBlock> codec() {
            return CODEC;
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE.move(state.getOffset(level, pos).x, 0.0, state.getOffset(level, pos).z);
        }
    }

    // La flor lanzadora. CLOSED = alguien está dentro agachado, cargándola (ver Blossoms). Se vuelve a abrir sola poco después
    public static final class LaunchBlossom extends BushBlock {
        public static final MapCodec<LaunchBlossom> CODEC = simpleCodec(LaunchBlossom::new);
        public static final BooleanProperty CLOSED = BooleanProperty.create("closed");
        private static final VoxelShape SHAPE = Block.box(3.0, 0.0, 3.0, 13.0, 12.0, 13.0);

        public LaunchBlossom(BlockBehaviour.Properties props) {
            super(props);
            registerDefaultState(stateDefinition.any().setValue(CLOSED, false));
        }

        @Override
        protected MapCodec<? extends BushBlock> codec() {
            return CODEC;
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(CLOSED);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE.move(state.getOffset(level, pos).x, 0.0, state.getOffset(level, pos).z);
        }

        // Si nadie la mantiene cerrada, se abre (Blossoms la vuelve a programar mientras alguien carga)
        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (state.getValue(CLOSED) && !Blossoms.isCharging(level, pos)) {
                level.setBlock(pos, state.setValue(CLOSED, false), 3);
            }
        }
    }

}
