package com.comfyghoster.comfysmovements;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

// Vallas, bambú, cadenas, barrotes... que el JUGADOR puede trepar como si fueran una escalera.
// Minecraft ya sabe trepar: si estás "en una escalera" y empujas contra algo (o saltas), subes; si te agachas, te quedas
// quieto; y no te haces daño al bajar. Solo hay que decirle que sí estás en una escalera cuando tocas uno de estos bloques
// (lo hace mixin/LivingEntityClimbMixin, solo para jugadores: así los animales no se escapan de los corrales).
// Qué bloques: la etiqueta comfysmovements:player_climbable (data/comfysmovements/tags/block/player_climbable.json)
//
// Ojo: en una escalera Minecraft limita la velocidad horizontal (0,15). Para no frenarte al pasar junto a una valla, solo
// cuenta si TOCAS su parte sólida (el poste, no el hueco del bloque) y estás MIRANDO hacia ella (no al correr en paralelo)
public final class ClimbableBlocks {
    public static final TagKey<Block> PLAYER_CLIMBABLE = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(ComfysMovements.MODID, "player_climbable"));
    // Margen alrededor del jugador para "tocar" el bloque
    private static final double TOUCH_MARGIN = 0.06;
    // Mirando hacia el bloque: dentro de unos 60° a cada lado
    private static final double FACING_DOT = 0.5;

    private ClimbableBlocks() {
    }

    // ¿El jugador está agarrado a algún bloque trepable? Devuelve dónde, o null
    public static BlockPos touching(Player player) {
        if (!Config.CLIMBABLE_BLOCKS.get() || player.isSpectator() || player.getAbilities().flying) {
            return null;
        }
        // Desde un pelín por encima de los pies (para no contar la valla sobre la que estás DE PIE) hasta la cabeza
        AABB box = player.getBoundingBox().inflate(TOUCH_MARGIN, 0.0, TOUCH_MARGIN);
        AABB grip = new AABB(box.minX, box.minY + 0.01, box.minZ, box.maxX, box.maxY, box.maxZ);
        Level level = player.level();
        Vec3 facing = Vec3.directionFromRotation(0.0F, player.getYRot());
        int minX = Mth.floor(grip.minX);
        int maxX = Mth.floor(grip.maxX);
        int minY = Mth.floor(grip.minY);
        int maxY = Mth.floor(grip.maxY);
        int minZ = Mth.floor(grip.minZ);
        int maxZ = Mth.floor(grip.maxZ);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = minY; y <= maxY; y++) {
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    pos.set(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (state.is(PLAYER_CLIMBABLE) && touchesSolidPart(state, level, pos, grip) && faces(player, facing, pos)) {
                        return pos.immutable();
                    }
                }
            }
        }
        return null;
    }

    // ¿La caja del jugador toca la parte sólida del bloque? (una puerta de valla ABIERTA no tiene parte sólida: no se trepa)
    private static boolean touchesSolidPart(BlockState state, Level level, BlockPos pos, AABB grip) {
        VoxelShape shape = state.getCollisionShape(level, pos);
        if (shape.isEmpty()) {
            return false;
        }
        for (AABB part : shape.toAabbs()) {
            if (part.move(pos).intersects(grip)) {
                return true;
            }
        }
        return false;
    }

    // ¿Está mirando (en horizontal) hacia ese bloque?
    private static boolean faces(Player player, Vec3 facing, BlockPos pos) {
        double dx = pos.getX() + 0.5 - player.getX();
        double dz = pos.getZ() + 0.5 - player.getZ();
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length < 0.2) {
            return true; // prácticamente encima (cadenas, bambú): vale mire donde mire
        }
        return (facing.x * dx + facing.z * dz) / length > FACING_DOT;
    }
}
