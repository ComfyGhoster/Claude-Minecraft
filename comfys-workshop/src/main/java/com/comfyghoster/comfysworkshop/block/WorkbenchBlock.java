package com.comfyghoster.comfysworkshop.block;

import com.comfyghoster.comfysworkshop.TableTarget;
import com.comfyghoster.comfysworkshop.menu.WorkshopMenu;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

// La mesa de trabajo del mod: una estructura de 4 bloques de ancho, 2 de fondo y 3 de alto.
// - Abajo (altura 0): la mesa, de 4 x 2 bloques.
// - Detrás (fondo 1) y en alturas 1 y 2: el tablero de herramientas, con sus estantes.
// En total son 16 bloques. FACING = hacia dónde "mira" el frente (hacia el jugador que la colocó).
// Cada bloque sabe qué pieza es con tres números, vistos desde el frente de la mesa:
//   U = columna, de 0 (izquierda) a 3 (derecha)    D = fondo, 0 (delante) o 1 (detrás)    H = altura, 0, 1 o 2
// La pieza "raíz" es (0, 0, 0): delante a la izquierda y abajo. Es la que suelta el objeto al romperla y la que apunta el menú
public class WorkbenchBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<WorkbenchBlock> CODEC = simpleCodec(WorkbenchBlock::new);
    public static final int WIDTH = 4;
    public static final int DEPTH = 2;
    public static final int HEIGHT = 3;
    public static final IntegerProperty U = IntegerProperty.create("u", 0, WIDTH - 1);
    public static final IntegerProperty D = IntegerProperty.create("d", 0, DEPTH - 1);
    public static final IntegerProperty H = IntegerProperty.create("h", 0, HEIGHT - 1);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;

    private static final Component TITLE = Component.translatable("container.comfysworkshop.workbench");

    // Formas (en 16avos de bloque, con el frente hacia el sur). Abajo: la mesa de 14 de alto. Arriba: el tablero, que es
    // una pared delgada pegada al fondo del bloque
    private static final VoxelShape TABLE_SOUTH = Block.box(0, 0, 0, 16, 15, 16);
    private static final VoxelShape BOARD_SOUTH = Block.box(0, 0, 0, 16, 16, 4);
    // El tablero termina a 42 de altura: en el bloque de arriba del todo solo llena 10 de los 16
    private static final VoxelShape BOARD_TOP_SOUTH = Block.box(0, 0, 0, 16, 10, 4);

    public WorkbenchBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(U, 0).setValue(D, 0).setValue(H, 0));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, U, D, H);
    }

    // --- Geometría de la estructura --------------------------------------------------------------------------------------

    // Qué piezas existen: toda la mesa (altura 0) y, en las alturas de arriba, solo la fila de atrás (el tablero)
    public static boolean isPart(int u, int d, int h) {
        return u >= 0 && u < WIDTH && d >= 0 && d < DEPTH && h >= 0 && h < HEIGHT && (h == 0 || d == DEPTH - 1);
    }

    // La derecha de la mesa vista desde su frente (donde se pone el jugador). Para una mesa que mira al sur, es el este
    public static Direction rightOf(Direction facing) {
        return facing.getCounterClockWise();
    }

    // Posición de la pieza (u, d, h) a partir de la raíz
    public static BlockPos partPos(BlockPos root, Direction facing, int u, int d, int h) {
        return root.relative(rightOf(facing), u).relative(facing.getOpposite(), d).above(h);
    }

    // Posición de la pieza raíz a partir de cualquier pieza
    public static BlockPos rootOf(BlockState state, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        return pos.relative(rightOf(facing), -state.getValue(U)).relative(facing, state.getValue(D)).below(state.getValue(H));
    }

    // Coloca las 16 piezas a partir de la raíz (de abajo arriba, para que cada una tenga su soporte)
    public void placeAll(Level level, BlockPos root, Direction facing) {
        BlockState base = defaultBlockState().setValue(FACING, facing);
        for (int h = 0; h < HEIGHT; h++) {
            for (int d = 0; d < DEPTH; d++) {
                for (int u = 0; u < WIDTH; u++) {
                    if (isPart(u, d, h)) {
                        level.setBlock(partPos(root, facing, u, d, h), base.setValue(U, u).setValue(D, d).setValue(H, h), 3);
                    }
                }
            }
        }
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos root = context.getClickedPos();
        Direction facing = context.getHorizontalDirection().getOpposite();
        // Necesita sitio libre para todas las piezas y suelo firme debajo de la mesa
        for (int h = 0; h < HEIGHT; h++) {
            for (int d = 0; d < DEPTH; d++) {
                for (int u = 0; u < WIDTH; u++) {
                    if (!isPart(u, d, h)) {
                        continue;
                    }
                    BlockPos pos = partPos(root, facing, u, d, h);
                    if (pos.getY() >= level.getMaxBuildHeight() - 1 || !level.getBlockState(pos).canBeReplaced(context)) {
                        return null;
                    }
                    if (h == 0 && !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
                        return null;
                    }
                }
            }
        }
        return defaultBlockState().setValue(FACING, facing);
    }

    // La raíz ya está colocada por el objeto: se colocan las otras 15 piezas
    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        Direction facing = state.getValue(FACING);
        for (int h = 0; h < HEIGHT; h++) {
            for (int d = 0; d < DEPTH; d++) {
                for (int u = 0; u < WIDTH; u++) {
                    if (isPart(u, d, h) && (u != 0 || d != 0 || h != 0)) {
                        level.setBlock(partPos(pos, facing, u, d, h), state.setValue(U, u).setValue(D, d).setValue(H, h), 3);
                    }
                }
            }
        }
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos below = pos.below();
        BlockState belowState = level.getBlockState(below);
        if (state.getValue(H) == 0) {
            return belowState.isFaceSturdy(level, below, Direction.UP);
        }
        return belowState.is(this);
    }

    // Si falta alguna pieza vecina de la estructura, esta también desaparece: se rompe todo de golpe (en cascada)
    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState, LevelAccessor level,
            BlockPos pos, BlockPos neighborPos) {
        Direction facing = state.getValue(FACING);
        int u = state.getValue(U);
        int d = state.getValue(D);
        int h = state.getValue(H);
        Direction right = rightOf(facing);
        // Qué pieza debería haber en esa dirección (si la hay)
        int nu = u;
        int nd = d;
        int nh = h;
        if (direction == Direction.UP) {
            nh++;
        } else if (direction == Direction.DOWN) {
            nh--;
        } else if (direction == right) {
            nu++;
        } else if (direction == right.getOpposite()) {
            nu--;
        } else if (direction == facing.getOpposite()) {
            nd++;
        } else if (direction == facing) {
            nd--;
        }
        if (isPart(nu, nd, nh)) {
            boolean ok = neighborState.is(this) && neighborState.getValue(FACING) == facing && neighborState.getValue(U) == nu
                    && neighborState.getValue(D) == nd && neighborState.getValue(H) == nh;
            if (!ok) {
                return Blocks.AIR.defaultBlockState();
            }
        }
        if (h == 0 && direction == Direction.DOWN && !state.canSurvive(level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }
        return super.updateShape(state, direction, neighborState, level, pos, neighborPos);
    }

    // En creativo no se debe soltar nada: si se rompe una pieza que no es la raíz, se quita antes la raíz sin soltar objetos
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative()) {
            BlockPos root = rootOf(state, pos);
            if (!root.equals(pos)) {
                BlockState rootState = level.getBlockState(root);
                if (rootState.is(this)) {
                    level.setBlock(root, Blocks.AIR.defaultBlockState(), 35);
                    level.levelEvent(player, 2001, root, Block.getId(rootState));
                }
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        BlockPos root = rootOf(state, pos);
        BlockState rootState = level.getBlockState(root);
        if (!rootState.is(this)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            // El cliente apunta qué mesa va a abrirse: la cámara se moverá hacia ella
            TableTarget.set(root, rootState.getValue(FACING));
            return InteractionResult.SUCCESS;
        }
        player.openMenu(new SimpleMenuProvider(
                (id, inventory, p) -> new WorkshopMenu(id, inventory, ContainerLevelAccess.create(level, root)), TITLE));
        return InteractionResult.CONSUME;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int h = state.getValue(H);
        VoxelShape south = h == 0 ? TABLE_SOUTH : (h == 1 ? BOARD_SOUTH : BOARD_TOP_SOUTH);
        return rotateFromSouth(south, state.getValue(FACING));
    }

    // Gira una forma dibujada "mirando al sur" para que mire hacia otra dirección
    private static VoxelShape rotateFromSouth(VoxelShape shape, Direction facing) {
        if (facing == Direction.SOUTH) {
            return shape;
        }
        VoxelShape[] result = { Shapes.empty() };
        int turns = switch (facing) {
            case WEST -> 1;
            case NORTH -> 2;
            default -> 3;
        };
        shape.forAllBoxes((x1, y1, z1, x2, y2, z2) -> {
            double ax1 = x1, az1 = z1, ax2 = x2, az2 = z2;
            for (int i = 0; i < turns; i++) {
                // giro de 90 grados alrededor del centro del bloque: (x, z) -> (1 - z, x)
                double nx1 = 1 - az2, nz1 = ax1, nx2 = 1 - az1, nz2 = ax2;
                ax1 = nx1;
                az1 = nz1;
                ax2 = nx2;
                az2 = nz2;
            }
            result[0] = Shapes.or(result[0], Shapes.box(ax1, y1, az1, ax2, y2, az2));
        });
        return result[0];
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
}
