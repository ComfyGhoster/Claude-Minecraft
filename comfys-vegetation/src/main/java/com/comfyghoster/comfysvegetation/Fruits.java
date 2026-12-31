package com.comfyghoster.comfysvegetation;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemNameBlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

// LOS FRUTOS de Comfy's Vegetation:
//  - MANZANAS COLGANTES (rojas o verdes) bajo las hojas de algunos robles. Clic derecho o romperlas = la manzana. De vez en cuando CAEN y
//    quedan en el suelo como MANZANA CAÍDA (se recoge con clic derecho)
//  - MONTONES DE MANZANAS en el suelo junto a los bosques (se recogen enteros)
//  - ARBUSTOS DE BAYAS SILVESTRES (moradas y azules): crecen por etapas como las bayas dulces, pero NO pinchan. Maduros muestran sus
//    bayas; clic derecho las cosecha. Las bayas se comen y se plantan
// Todo con modelos 3D en JSON (se abren en Blockbench) y texturas de herramientas/GenerarFrutos.java
public final class Fruits {
    private static final BlockBehaviour.Properties FRUIT = BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).noCollission()
            .instabreak().sound(SoundType.WOOD).pushReaction(PushReaction.DESTROY).randomTicks();

    public static final DeferredBlock<HangingApple> HANGING_APPLE = VegBlocks.BLOCKS.register("hanging_apple",
            () -> new HangingApple(FRUIT));
    public static final DeferredBlock<FallenApple> FALLEN_APPLE = VegBlocks.BLOCKS.register("fallen_apple",
            () -> new FallenApple(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).noCollission().instabreak()
                    .sound(SoundType.WOOD).pushReaction(PushReaction.DESTROY).offsetType(BlockBehaviour.OffsetType.XZ)));
    public static final DeferredBlock<ApplePile> APPLE_PILE = VegBlocks.BLOCKS.register("apple_pile",
            () -> new ApplePile(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).noCollission().instabreak()
                    .sound(SoundType.WOOD).pushReaction(PushReaction.DESTROY)));
    public static final DeferredBlock<WildBerryBush> PURPLE_BERRY_BUSH = VegBlocks.BLOCKS.register("purple_berry_bush",
            () -> new WildBerryBush(bushProps(MapColor.COLOR_PURPLE), true));
    public static final DeferredBlock<WildBerryBush> BLUE_BERRY_BUSH = VegBlocks.BLOCKS.register("blue_berry_bush",
            () -> new WildBerryBush(bushProps(MapColor.COLOR_BLUE), false));

    public static final DeferredItem<Item> GREEN_APPLE = VegItems.ITEMS.register("green_apple",
            () -> new Item(new Item.Properties().food(new FoodProperties.Builder().nutrition(3).saturationModifier(0.25f)
                    .effect(() -> new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200, 0), 0.3f).build())));
    public static final DeferredItem<ItemNameBlockItem> PURPLE_BERRIES = VegItems.ITEMS.register("purple_berries",
            () -> new ItemNameBlockItem(PURPLE_BERRY_BUSH.get(), berryProps()));
    public static final DeferredItem<ItemNameBlockItem> BLUE_BERRIES = VegItems.ITEMS.register("blue_berries",
            () -> new ItemNameBlockItem(BLUE_BERRY_BUSH.get(), berryProps()));
    public static final DeferredItem<net.minecraft.world.item.BlockItem> APPLE_PILE_ITEM = VegItems.ITEMS.registerSimpleBlockItem(APPLE_PILE);

    private Fruits() {
    }

    // (para que la clase se cargue y registre todo antes del registro)
    static void init() {
    }

    private static BlockBehaviour.Properties bushProps(MapColor color) {
        return BlockBehaviour.Properties.of().mapColor(color).noCollission().randomTicks().sound(SoundType.SWEET_BERRY_BUSH)
                .pushReaction(PushReaction.DESTROY).strength(0.1f);
    }

    private static Item.Properties berryProps() {
        return new Item.Properties().food(new FoodProperties.Builder().nutrition(2).saturationModifier(0.15f).fast().build());
    }

    private static void give(Level level, BlockPos pos, ItemStack stack) {
        Block.popResource(level, pos, stack);
    }

    // ---- Manzana colgante (GREEN = verde)
    public static final class HangingApple extends Block {
        public static final MapCodec<HangingApple> CODEC = simpleCodec(HangingApple::new);
        public static final BooleanProperty GREEN = BooleanProperty.create("green");
        private static final VoxelShape SHAPE = Block.box(5.5, 7.0, 5.5, 10.5, 16.0, 10.5);

        public HangingApple(BlockBehaviour.Properties props) {
            super(props);
            registerDefaultState(stateDefinition.any().setValue(GREEN, false));
        }

        @Override
        protected MapCodec<? extends Block> codec() {
            return CODEC;
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(GREEN);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        // Cuelga de unas hojas
        @Override
        protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            return level.getBlockState(pos.above()).is(BlockTags.LEAVES);
        }

        @Override
        protected BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos npos) {
            return dir == Direction.UP && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
                    : super.updateShape(state, dir, neighbor, level, pos, npos);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide) {
                give(level, pos, appleOf(state.getValue(GREEN)));
                level.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, 0.8f, 1.1f);
                level.removeBlock(pos, false);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        // De vez en cuando, se cae y queda en el suelo
        @Override
        protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (random.nextInt(Math.max(1, Config.APPLE_FALL_RARITY.get())) != 0) {
                return;
            }
            BlockPos ground = pos.below();
            for (int i = 0; i < 16 && level.isEmptyBlock(ground) && ground.getY() > level.getMinBuildHeight(); i++) {
                ground = ground.below();
            }
            BlockPos at = ground.above();
            level.removeBlock(pos, false);
            BlockState fallen = FALLEN_APPLE.get().defaultBlockState().setValue(FallenApple.GREEN, state.getValue(GREEN));
            if (level.isEmptyBlock(at) && fallen.canSurvive(level, at)) {
                level.setBlock(at, fallen, 3);
                level.playSound(null, at, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.5f, 1.4f);
            } else {
                give(level, at, appleOf(state.getValue(GREEN)));
            }
        }
    }

    static ItemStack appleOf(boolean green) {
        return new ItemStack(green ? GREEN_APPLE.get() : Items.APPLE);
    }

    // ---- Manzana en el suelo (caída). Clic derecho la recoge
    public static final class FallenApple extends Block {
        public static final MapCodec<FallenApple> CODEC = simpleCodec(FallenApple::new);
        public static final BooleanProperty GREEN = BooleanProperty.create("green");
        private static final VoxelShape SHAPE = Block.box(5.0, 0.0, 5.0, 11.0, 5.0, 11.0);

        public FallenApple(BlockBehaviour.Properties props) {
            super(props);
            registerDefaultState(stateDefinition.any().setValue(GREEN, false));
        }

        @Override
        protected MapCodec<? extends Block> codec() {
            return CODEC;
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(GREEN);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE.move(state.getOffset(level, pos).x, 0.0, state.getOffset(level, pos).z);
        }

        @Override
        protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
        }

        @Override
        protected BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos npos) {
            return dir == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
                    : super.updateShape(state, dir, neighbor, level, pos, npos);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide) {
                give(level, pos, appleOf(state.getValue(GREEN)));
                level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.6f, 1.2f);
                level.removeBlock(pos, false);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    // ---- Montón de manzanas en el suelo: se recoge entero (rojas y alguna verde)
    public static final class ApplePile extends Block {
        public static final MapCodec<ApplePile> CODEC = simpleCodec(ApplePile::new);
        private static final VoxelShape SHAPE = Block.box(2.0, 0.0, 2.0, 14.0, 7.0, 14.0);

        public ApplePile(BlockBehaviour.Properties props) {
            super(props);
        }

        @Override
        protected MapCodec<? extends Block> codec() {
            return CODEC;
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
        }

        @Override
        protected BlockState updateShape(BlockState state, Direction dir, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos npos) {
            return dir == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState()
                    : super.updateShape(state, dir, neighbor, level, pos, npos);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide) {
                give(level, pos, new ItemStack(Items.APPLE, 3 + level.random.nextInt(3)));
                give(level, pos, new ItemStack(GREEN_APPLE.get(), 1 + level.random.nextInt(2)));
                level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.8f, 0.9f);
                level.removeBlock(pos, false);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    // ---- Arbusto de bayas silvestres (AGE 0-3, como las bayas dulces pero sin pinchar)
    public static final class WildBerryBush extends BushBlock {
        public static final IntegerProperty AGE = BlockStateProperties.AGE_3;
        private static final VoxelShape YOUNG = Block.box(3.0, 0.0, 3.0, 13.0, 8.0, 13.0);
        private static final VoxelShape GROWN = Block.box(1.0, 0.0, 1.0, 15.0, 15.0, 15.0);
        private final boolean purple;

        public WildBerryBush(BlockBehaviour.Properties props, boolean purple) {
            super(props);
            this.purple = purple;
            registerDefaultState(stateDefinition.any().setValue(AGE, 0));
        }

        @Override
        protected MapCodec<? extends BushBlock> codec() {
            return purple ? MapCodec.unit(() -> PURPLE_BERRY_BUSH.get()) : MapCodec.unit(() -> BLUE_BERRY_BUSH.get());
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(AGE);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return state.getValue(AGE) == 0 ? YOUNG : GROWN;
        }

        @Override
        public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
            return new ItemStack(berry());
        }

        private Item berry() {
            return purple ? PURPLE_BERRIES.get() : BLUE_BERRIES.get();
        }

        @Override
        protected boolean isRandomlyTicking(BlockState state) {
            return state.getValue(AGE) < 3;
        }

        @Override
        protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            int age = state.getValue(AGE);
            if (age < 3 && random.nextInt(5) == 0 && level.getRawBrightness(pos.above(), 0) >= 9) {
                level.setBlock(pos, state.setValue(AGE, age + 1), 2);
            }
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            int age = state.getValue(AGE);
            if (age < 2) {
                return InteractionResult.PASS;
            }
            if (!level.isClientSide) {
                int count = 1 + level.random.nextInt(2) + (age == 3 ? 1 + level.random.nextInt(2) : 0);
                give(level, pos, new ItemStack(berry(), count));
                level.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, 1.0f,
                        0.8f + level.random.nextFloat() * 0.4f);
                level.setBlock(pos, state.setValue(AGE, 1), 2);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }
}
