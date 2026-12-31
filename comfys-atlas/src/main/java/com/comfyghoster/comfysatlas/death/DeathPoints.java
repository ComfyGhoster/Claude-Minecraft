package com.comfyghoster.comfysatlas.death;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

// LOS VIAJES DEL MAPA (a un punto de muerte o a cualquier lugar explorado), en el servidor. El cliente solo PIDE; quien decide es el servidor (si no, un cliente tramposo podría
// viajar a cualquier sitio)
public final class DeathPoints {
    private DeathPoints() {
    }

    // Hacen falta PERMISOS, en cualquier modo de juego: "Permitir trucos" activado u operador (nivel 2, el mismo que pide /tp). Lo usan el
    // servidor, para decidir, y el cliente, para enseñar la opción en el menú
    public static boolean canTeleport(Player player) {
        return player.hasPermissions(2);
    }

    public static void teleport(ServerPlayer player, GlobalPos death) {
        if (!allowed(player)) {
            return;
        }
        ServerLevel level = player.server.getLevel(death.dimension());
        arrive(player, level, level == null ? null : safeSpot(level, death.pos()));
    }

    // A un lugar cualquiera del mapa, en la dimensión del jugador
    public static void teleportToMap(ServerPlayer player, int x, int z) {
        if (!allowed(player)) {
            return;
        }
        ServerLevel level = player.serverLevel();
        BlockPos target = new BlockPos(x, player.getBlockY(), z);
        // (fuera del borde del mundo no se busca: obligaría a crear terreno para nada)
        arrive(player, level, !level.getWorldBorder().isWithinBounds(target) ? null
                : level.dimensionType().hasCeiling() ? caveSpot(level, target) : surfaceSpot(level, target));
    }

    private static boolean allowed(ServerPlayer player) {
        if (!player.isAlive()) {
            return false;
        }
        if (!canTeleport(player)) {
            player.displayClientMessage(Component.translatable("comfysatlas.teleport.denied"), true);
            return false;
        }
        return true;
    }

    // (spot null = no hay sitio seguro: se avisa y no se mueve)
    private static void arrive(ServerPlayer player, @Nullable ServerLevel level, @Nullable Vec3 spot) {
        if (level == null || spot == null) {
            player.displayClientMessage(Component.translatable("comfysatlas.teleport.unsafe"), true);
            return;
        }
        player.teleportTo(level, spot.x, spot.y, spot.z, player.getYRot(), player.getXRot());
        player.resetFallDistance();
        level.playSound(null, spot.x, spot.y, spot.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.7f, 1.0f);
    }

    // En la superficie, lo más cerca posible de la columna pedida (nunca en una cueva de debajo). En el mar se llega flotando
    @Nullable
    private static Vec3 surfaceSpot(ServerLevel level, BlockPos target) {
        for (BlockPos column : BlockPos.withinManhattan(target, 16, 0, 16)) {
            level.getChunk(column);
            BlockPos pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
            if (pos.getY() <= level.getMinBuildHeight() || burning(level, pos)) {
                continue;
            }
            if (level.getFluidState(pos.below()).is(FluidTags.WATER) && level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()) {
                return Vec3.atBottomCenterOf(pos.below());
            }
            Vec3 spot = DismountHelper.findSafeDismountLocation(EntityType.PLAYER, level, pos, true);
            if (spot != null) {
                return spot;
            }
        }
        return null;
    }

    // En dimensiones con techo (el Nether) el mapa enseña el suelo de las cuevas a la altura del jugador: se baja igual que al dibujarlo
    // (MapScanner), por la roca hasta el aire y por el aire hasta el suelo
    @Nullable
    private static Vec3 caveSpot(ServerLevel level, BlockPos target) {
        int min = level.getMinBuildHeight() + 1;
        BlockPos.MutableBlockPos pos = target.mutable().setY(Math.clamp(target.getY() + 2, min, min + level.getLogicalHeight() - 3));
        while (pos.getY() > min && !level.getBlockState(pos).isAir()) {
            pos.move(0, -1, 0);
        }
        while (pos.getY() > min && level.getBlockState(pos.below()).isAir()) {
            pos.move(0, -1, 0);
        }
        // Si debajo solo había roca, se busca alrededor de la altura del jugador
        BlockPos floor = pos.getY() > min ? pos.immutable() : target;
        Vec3 spot = search(level, floor, 6, 6);
        return spot != null ? spot : search(level, floor, 24, 12);
    }

    // El sitio seguro más cercano (con suelo, sin lava ni fuego y donde quepas). Si moriste en el vacío o en un mar de lava, se busca más
    // lejos y en la superficie. null = no hay ninguno
    @Nullable
    private static Vec3 safeSpot(ServerLevel level, BlockPos death) {
        BlockPos start = death.atY(Math.clamp(death.getY(), level.getMinBuildHeight() + 1, level.getMaxBuildHeight() - 2));
        Vec3 spot = search(level, start, 6, 6);
        if (spot == null && !level.dimensionType().hasCeiling()) {
            level.getChunk(start);
            BlockPos surface = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, start);
            if (surface.getY() > level.getMinBuildHeight()) {
                spot = search(level, surface, 6, 4);
            }
        }
        return spot != null ? spot : search(level, start, 24, 12);
    }

    // ¿Hay lava o fuego a menos de 2 bloques? La lava se extiende y prende al que está al lado
    private static boolean burning(ServerLevel level, BlockPos pos) {
        for (BlockPos near : BlockPos.betweenClosed(pos.offset(-2, -1, -2), pos.offset(2, 2, 2))) {
            if (level.getFluidState(near).is(FluidTags.LAVA) || level.getBlockState(near).is(net.minecraft.tags.BlockTags.FIRE)) {
                return true;
            }
        }
        return false;
    }

    // (withinManhattan da los bloques de más cerca a más lejos: el primero que valga es el mejor)
    @Nullable
    private static Vec3 search(ServerLevel level, BlockPos center, int side, int height) {
        for (BlockPos pos : BlockPos.withinManhattan(center, side, height, side)) {
            if (pos.getY() <= level.getMinBuildHeight() || pos.getY() >= level.getMinBuildHeight() + level.getLogicalHeight() - 1
                    || level.getFluidState(pos).is(FluidTags.LAVA) || level.getFluidState(pos.above()).is(FluidTags.LAVA)) {
                continue;
            }
            if (burning(level, pos)) {
                continue;
            }
            Vec3 spot = DismountHelper.findSafeDismountLocation(EntityType.PLAYER, level, pos, true);
            if (spot != null) {
                return spot;
            }
        }
        return null;
    }
}
