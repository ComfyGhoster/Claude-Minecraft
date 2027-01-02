package com.comfyghoster.comfyscombat.duel;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// SIEMPRE PEGADOS: en los tres duelos (1 vs 1, Espada vs Espada y Confrontamiento) los dos se quedan cara a cara a un paso, pase lo que pase (un empujón,
// una cuesta, lo que traían de antes): no tiene sentido forcejear con espadas o puños a distancia. Se mueve al rival; si no cabe a tu lado, a ti
public final class DuelGap {
    // Lo que se pueden apartar antes de juntarlos otra vez, y la diferencia de altura (bloques)
    private static final double SLACK = 0.25;
    private static final double LEVEL = 0.8;
    private static final double[] STEPS = { 0.0, 0.5, 1.0, -0.5, -1.0 };

    private DuelGap() {
    }

    // Los deja a "gap" bloques (más si son anchos). false = no caben juntos en ningún lado: entonces no hay duelo
    public static boolean keep(ServerPlayer player, LivingEntity rival, double gap) {
        double want = Math.max(gap, (player.getBbWidth() + rival.getBbWidth()) * 0.5 + 0.5);
        Vec3 axis = new Vec3(rival.getX() - player.getX(), 0.0, rival.getZ() - player.getZ());
        double apart = axis.length();
        if (Math.abs(apart - want) <= SLACK && Math.abs(rival.getY() - player.getY()) <= LEVEL) {
            return true;
        }
        axis = apart < 0.05 ? Vec3.directionFromRotation(0.0f, player.getYRot()) : axis.scale(1.0 / apart);
        if (place(rival, player.position().add(axis.scale(want)))) {
            return true;
        }
        if (place(player, rival.position().subtract(axis.scale(want)))) {
            return true;
        }
        // (contra una pared o en un borde: vale estar un poco más cerca o más lejos, pero no separados)
        return apart <= want + 0.8 && Math.abs(rival.getY() - player.getY()) <= 1.3;
    }

    // Lo pone ahí, a la altura a la que haya suelo, si cabe
    private static boolean place(LivingEntity entity, Vec3 at) {
        AABB box = entity.getBoundingBox();
        for (double step : STEPS) {
            AABB there = box.move(at.x - entity.getX(), at.y + step - entity.getY(), at.z - entity.getZ()).deflate(0.05);
            if (entity.level().noCollision(entity, there) && !entity.level().noCollision(entity, there.move(0.0, -0.6, 0.0))) {
                entity.teleportTo(at.x, at.y + step, at.z);
                entity.setDeltaMovement(0.0, 0.0, 0.0);
                return true;
            }
        }
        return false;
    }
}
