package com.comfyghoster.comfysspawn;

import javax.annotation.Nullable;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

// EL NÚCLEO DE LA GRAN PUERTA: el bloque de abajo, en el centro del vano. La puerta entera mide 5 bloques de ancho y 7 de alto:
//  - FACING = hacia dónde mira la puerta (hacia FUERA): las hojas se abren hacia ese lado
//  - OPEN = si el paso está libre (cambia cuando la animación de abrir ya va avanzada, o nada más empezar a cerrar)
// El bloque en sí no tiene modelo: lo dibuja GranPuertaRenderer (en el cliente) a partir de su BlockEntity
public class GranPuertaBlock extends BaseEntityBlock {
    public static final MapCodec<GranPuertaBlock> CODEC = simpleCodec(GranPuertaBlock::new);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty OPEN = BooleanProperty.create("open");
    // Medidas de la puerta (en bloques): mitad del ancho (2 → de -2 a +2 = 5 bloques) y alto
    public static final int HALF_WIDTH = 2;
    public static final int HEIGHT = 7;
    // Abierta, del núcleo solo queda el UMBRAL: una losa fina de madera en el suelo (y se le puede hacer clic para cerrar)
    private static final VoxelShape THRESHOLD = Block.box(0.0, 0.0, 0.0, 16.0, 2.0, 16.0);

    public GranPuertaBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.SOUTH).setValue(OPEN, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, OPEN);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new GranPuertaBlockEntity(pos, state);
    }

    // ENTITYBLOCK_ANIMATED = "no tengo modelo normal, me dibuja mi BlockEntityRenderer cada fotograma"
    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(OPEN) ? THRESHOLD : Shapes.block();
    }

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
        return state.getValue(OPEN);
    }

    // El "ticker": código que se ejecuta cada tick (20 veces por segundo). En el servidor quita/pone los huecos a su tiempo;
    // en el cliente lanza los sonidos, el polvo y la sacudida de cámara mientras la puerta se mueve
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, ComfysSpawn.GRAN_PUERTA_ENTITY.get(),
                level.isClientSide ? GranPuertaBlockEntity::clientTick : GranPuertaBlockEntity::serverTick);
    }

    // CLIC DERECHO: abre o cierra (lo decide el servidor; el cliente solo dice "hecho" para que el brazo se mueva)
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof GranPuertaBlockEntity door) {
            door.toggle();
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    // Colocarla a mano: mira hacia el jugador, y solo si las 35 casillas del vano están libres
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getOpposite();
        BlockPos core = context.getClickedPos();
        for (BlockPos p : cells(core, facing)) {
            if (!p.equals(core) && !context.getLevel().getBlockState(p).canBeReplaced()) {
                return null;
            }
        }
        return defaultBlockState().setValue(FACING, facing);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide) {
            fillGap(level, pos, state.getValue(FACING));
        }
    }

    // Si el núcleo desaparece (roto, explotado...), se quitan también sus huecos invisibles
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!newState.is(this)) {
            clearGap(level, pos, state.getValue(FACING));
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    // ---------------------------------------------------------------- ayudas (también las usa el generador de la cúpula)

    // Las 35 casillas del vano: de -2 a +2 a lo ancho (perpendicular a FACING) y de 0 a 6 hacia arriba
    public static Iterable<BlockPos> cells(BlockPos core, Direction facing) {
        Direction side = facing.getClockWise();
        java.util.List<BlockPos> list = new java.util.ArrayList<>();
        for (int i = -HALF_WIDTH; i <= HALF_WIDTH; i++) {
            for (int j = 0; j < HEIGHT; j++) {
                list.add(core.relative(side, i).above(j));
            }
        }
        return list;
    }

    // Pone los huecos invisibles (puerta cerrada)
    public static void fillGap(Level level, BlockPos core, Direction facing) {
        for (BlockPos p : cells(core, facing)) {
            if (!p.equals(core) && level.getBlockState(p).canBeReplaced()) {
                level.setBlock(p, ComfysSpawn.HUECO.get().defaultBlockState(), Block.UPDATE_ALL);
            }
        }
    }

    // Quita los huecos invisibles (puerta abierta o rota)
    public static void clearGap(Level level, BlockPos core, Direction facing) {
        for (BlockPos p : cells(core, facing)) {
            if (level.getBlockState(p).is(ComfysSpawn.HUECO.get())) {
                level.setBlock(p, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
    }

    // Desde un hueco, busca el núcleo de su puerta (está como mucho 2 bloques al lado y 6 más abajo)
    @Nullable
    public static BlockPos findCore(Level level, BlockPos from) {
        for (int dy = 0; dy < HEIGHT; dy++) {
            for (int dx = -HALF_WIDTH; dx <= HALF_WIDTH; dx++) {
                for (int dz = -HALF_WIDTH; dz <= HALF_WIDTH; dz++) {
                    BlockPos p = from.offset(dx, -dy, dz);
                    BlockState s = level.getBlockState(p);
                    if (s.getBlock() instanceof GranPuertaBlock) {
                        for (BlockPos c : cells(p, s.getValue(FACING))) {
                            if (c.equals(from)) {
                                return p;
                            }
                        }
                    }
                }
            }
        }
        return null;
    }
}
