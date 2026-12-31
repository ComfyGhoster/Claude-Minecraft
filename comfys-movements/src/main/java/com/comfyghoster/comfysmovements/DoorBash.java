package com.comfyghoster.comfysmovements;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

// Abrir una puerta de un golpe al llegar corriendo, como en Fortnite. Solo las que se abren con la mano (las de madera, no
// las de hierro). Lo usan tu ordenador (para abrirla al instante, sin esperar al servidor, y no chocar con ella) y el
// servidor (que es quien la abre de verdad para todos)
public final class DoorBash {
    // Distancias por delante de los pies y alturas a las que se busca la puerta
    private static final double[] AHEAD = { 0.4, 0.7, 1.0, 1.3, 1.6 };
    private static final double[] HEIGHTS = { 0.2, 1.2 };

    private DoorBash() {
    }

    // La puerta cerrada que tiene justo delante, cortándole el paso en esa dirección (null si no hay). "reach" = hasta qué
    // distancia se mira
    public static BlockPos findDoor(Level level, Vec3 feet, Vec3 direction, double reach) {
        for (double ahead : AHEAD) {
            if (ahead > reach) {
                break;
            }
            for (double height : HEIGHTS) {
                BlockPos pos = BlockPos.containing(feet.x + direction.x * ahead, feet.y + height, feet.z + direction.z * ahead);
                BlockState state = level.getBlockState(pos);
                if (isClosedWoodenDoor(state) && blocksTheWay(state, direction)) {
                    return pos;
                }
            }
        }
        return null;
    }

    // La abre, y también la otra hoja si es una puerta doble (la de al lado, mirando hacia el mismo sitio)
    public static void open(Entity entity, Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!isClosedWoodenDoor(state)) {
            return;
        }
        ((DoorBlock) state.getBlock()).setOpen(entity, level, state, pos, true);
        Direction facing = state.getValue(DoorBlock.FACING);
        for (Direction side : new Direction[] { facing.getClockWise(), facing.getCounterClockWise() }) {
            BlockPos other = pos.relative(side);
            BlockState otherState = level.getBlockState(other);
            if (isClosedWoodenDoor(otherState) && otherState.getValue(DoorBlock.FACING) == facing) {
                ((DoorBlock) otherState.getBlock()).setOpen(entity, level, otherState, other, true);
            }
        }
    }

    // El cristal (bloque o panel, de cualquier color, tintado o de otros mods: las etiquetas c:glass_blocks y c:glass_panes) que
    // tiene justo delante, a la altura de los pies o de la cabeza (null si no hay)
    public static BlockPos findGlass(Level level, Vec3 feet, Vec3 direction, double reach) {
        for (double ahead : AHEAD) {
            if (ahead > reach) {
                break;
            }
            for (double height : HEIGHTS) {
                BlockPos pos = BlockPos.containing(feet.x + direction.x * ahead, feet.y + height, feet.z + direction.z * ahead);
                if (isGlass(level.getBlockState(pos))) {
                    return pos;
                }
            }
        }
        return null;
    }

    public static boolean isGlass(BlockState state) {
        return state.is(Tags.Blocks.GLASS_BLOCKS) || state.is(Tags.Blocks.GLASS_PANES);
    }

    // Rompe el cristal de ese hueco (y el de justo encima o debajo, para abrir un hueco por el que quepa el jugador). En el
    // servidor, además, suelta lo que era: en el juego normal el cristal no suelta nada, aquí sí. En el ordenador del jugador
    // solo desaparece (para no chocar con él), sin ruido: el sonido y las partículas llegan del servidor
    // Devuelve false si no rompió nada (modo aventura, zona protegida...)
    public static boolean breakGlass(Entity entity, Level level, BlockPos pos) {
        boolean broken = false;
        for (BlockPos target : new BlockPos[] { pos, pos.above(), pos.below() }) {
            BlockState state = level.getBlockState(target);
            if (!isGlass(state)) {
                continue;
            }
            if (level.isClientSide) {
                level.setBlock(target, Blocks.AIR.defaultBlockState(), 3);
                broken = true;
            } else {
                if (entity instanceof ServerPlayer player && !mayBreak(player, level, target, state)) {
                    // Su ordenador ya lo había quitado de su pantalla: se le devuelve
                    player.connection.send(new ClientboundBlockUpdatePacket(target, state));
                    continue;
                }
                ItemStack drop = new ItemStack(state.getBlock().asItem());
                level.destroyBlock(target, false, entity);
                broken = true;
                if (!drop.isEmpty()) {
                    Block.popResource(level, target, drop);
                }
            }
        }
        return broken;
    }

    // ¿Puede este jugador romper ese bloque? Como al picarlo: ni en aventura, ni en la zona de aparición protegida, ni donde otro mod no
    // deje (los de proteger terrenos cancelan el evento de romper)
    private static boolean mayBreak(ServerPlayer player, Level level, BlockPos pos, BlockState state) {
        if (!level.mayInteract(player, pos) || player.blockActionRestricted(level, pos, player.gameMode.getGameModeForPlayer())) {
            return false;
        }
        return !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player)).isCanceled();
    }

    private static boolean isClosedWoodenDoor(BlockState state) {
        return state.getBlock() instanceof DoorBlock door && door.type().canOpenByHand() && !state.getValue(DoorBlock.OPEN);
    }

    // Una puerta cerrada es una plancha delgada atravesada en la dirección a la que mira (FACING): corta el paso si se va
    // más o menos en esa dirección (no si se corre a su lado, en paralelo)
    private static boolean blocksTheWay(BlockState state, Vec3 direction) {
        Direction facing = state.getValue(DoorBlock.FACING);
        return Math.abs(direction.x * facing.getStepX() + direction.z * facing.getStepZ()) > 0.5;
    }
}
