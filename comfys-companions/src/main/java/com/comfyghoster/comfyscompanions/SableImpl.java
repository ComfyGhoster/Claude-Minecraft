package com.comfyghoster.comfyscompanions;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.companion.math.BoundingBox3ic;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

// El código que SÍ usa la API de Sable. Solo se carga si Sable está instalado (ver SableCompat)
final class SableImpl {
    // Tope de bloques que se revisan por sub-nivel (un árbol caído es pequeño; así un sub-nivel enorme no frena el servidor)
    private static final int MAX_SCAN_VOLUME = 60_000;
    // Un sub-nivel con menos velocidad que esto (bloques/s y rad/s) se considera quieto
    private static final double REST_SPEED_SQR = 0.04;

    private SableImpl() {
    }

    // Los sub-niveles cuyo cuadro (en coordenadas del mundo) queda a menos de "radius" de "center"
    private static List<ServerSubLevel> near(ServerLevel level, Vec3 center, double radius) {
        List<ServerSubLevel> result = new ArrayList<>();
        ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
        if (container == null) {
            return result;
        }
        double radiusSqr = radius * radius;
        for (ServerSubLevel sub : container.getAllSubLevels()) {
            if (sub.isRemoved()) {
                continue;
            }
            BoundingBox3dc box = sub.boundingBox();
            double dx = Math.max(Math.max(box.minX() - center.x, 0.0), center.x - box.maxX());
            double dy = Math.max(Math.max(box.minY() - center.y, 0.0), center.y - box.maxY());
            double dz = Math.max(Math.max(box.minZ() - center.z, 0.0), center.z - box.maxZ());
            if (dx * dx + dy * dy + dz * dz <= radiusSqr) {
                result.add(sub);
            }
        }
        return result;
    }

    static Set<UUID> subLevelIds(ServerLevel level, Vec3 center, double radius) {
        Set<UUID> ids = new HashSet<>();
        for (ServerSubLevel sub : near(level, center, radius)) {
            ids.add(sub.getUniqueId());
        }
        return ids;
    }

    static List<SableCompat.FallenLog> findFallenLogs(ServerLevel level, Vec3 center, double radius, Set<UUID> ignore) {
        List<SableCompat.FallenLog> logs = new ArrayList<>();
        for (ServerSubLevel sub : near(level, center, radius)) {
            if (ignore.contains(sub.getUniqueId())) {
                continue;
            }
            LevelPlot plot = sub.getPlot();
            BoundingBox3ic bounds = plot.getBoundingBox();
            if (bounds == null || (long) bounds.width() * bounds.height() * bounds.length() > MAX_SCAN_VOLUME) {
                continue;
            }
            Pose3dc pose = sub.logicalPose();
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int x = bounds.minX(); x <= bounds.maxX(); x++) {
                for (int y = bounds.minY(); y <= bounds.maxY(); y++) {
                    for (int z = bounds.minZ(); z <= bounds.maxZ(); z++) {
                        cursor.set(x, y, z);
                        BlockState state = plot.getEmbeddedLevelAccessor().getBlockState(cursor);
                        if (state.is(BlockTags.LOGS)) {
                            BlockPos plotPos = cursor.immutable();
                            logs.add(new SableCompat.FallenLog(plotPos, pose.transformPosition(Vec3.atCenterOf(plotPos)), sub.getUniqueId()));
                        }
                    }
                }
            }
        }
        return logs;
    }

    static boolean isSettled(ServerLevel level, Vec3 center, double radius, Set<UUID> ignore) {
        for (ServerSubLevel sub : near(level, center, radius)) {
            if (ignore.contains(sub.getUniqueId())) {
                continue;
            }
            if (sub.latestLinearVelocity.lengthSquared() > REST_SPEED_SQR || sub.latestAngularVelocity.lengthSquared() > REST_SPEED_SQR) {
                return false;
            }
        }
        return true;
    }
}
