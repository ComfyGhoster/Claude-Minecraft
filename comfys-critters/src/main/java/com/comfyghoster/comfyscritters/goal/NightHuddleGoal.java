package com.comfyghoster.comfyscritters.goal;

import java.util.EnumSet;
import java.util.List;

import com.comfyghoster.comfyscritters.Config;

import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

// Dormir en grupo: de noche, el animal se acerca a los de su misma especie y se queda quieto con la cabeza agachada.
// Ojo: vanilla no tiene animación de "tumbarse" para estos animales, así que es una postura de descanso, no echarse
public class NightHuddleGoal extends CritterGoal {
    private static final double HUDDLE_RADIUS = 16.0;
    // A esta distancia (en bloques) del centro del grupo ya se considera "junto" y se queda quieto
    private static final double CLOSE_ENOUGH_SQ = 3.0 * 3.0;

    private Vec3 center;
    private int ticksLeft;
    private int recenterIn;

    public NightHuddleGoal(PathfinderMob mob) {
        super(mob);
        setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!Config.HUDDLE_ENABLED.get() || !isNight() || !isFree() || !roll(Config.HUDDLE_AVERAGE_SECONDS.get())) {
            return false;
        }
        center = findGroupCenter();
        return center != null;
    }

    @Override
    public boolean canContinueToUse() {
        return ticksLeft > 0 && center != null && isNight() && !mob.isInWaterOrBubble() && !isUpset();
    }

    @Override
    public void start() {
        // Entre 20 y 30 segundos
        ticksLeft = 400 + mob.getRandom().nextInt(200);
        recenterIn = 0;
    }

    @Override
    public void tick() {
        ticksLeft--;
        recenterIn--;
        if (recenterIn <= 0) {
            // Los demás también se mueven, así que recalculamos el centro de vez en cuando
            recenterIn = 20;
            Vec3 newCenter = findGroupCenter();
            if (newCenter == null) {
                ticksLeft = 0;
                return;
            }
            center = newCenter;
        }
        if (mob.distanceToSqr(center.x, mob.getY(), center.z) > CLOSE_ENOUGH_SQ) {
            if (mob.getNavigation().isDone()) {
                mob.getNavigation().moveTo(center.x, center.y, center.z, 0.9);
            }
        } else {
            mob.getNavigation().stop();
            // Cabeza agachada: miramos a un punto delante de él a la altura de sus pies
            Vec3 forward = mob.getViewVector(1.0F);
            mob.getLookControl().setLookAt(mob.getX() + forward.x, mob.getY() + 0.1, mob.getZ() + forward.z);
        }
    }

    @Override
    public void stop() {
        ticksLeft = 0;
        center = null;
        mob.getNavigation().stop();
    }

    // Noche de verdad: solo en dimensiones con ciclo día/noche, y entre el anochecer y poco antes del amanecer
    private boolean isNight() {
        Level level = mob.level();
        if (!level.dimensionType().hasSkyLight() || level.dimensionType().hasFixedTime()) {
            return false;
        }
        long time = level.getDayTime() % 24000L;
        return time >= 13000L && time < 23000L;
    }

    // Centro (media de posiciones) de los animales de su misma especie cercanos; null si está solo
    private Vec3 findGroupCenter() {
        List<? extends PathfinderMob> friends = mob.level().getEntitiesOfClass(mob.getClass(),
                mob.getBoundingBox().inflate(HUDDLE_RADIUS, 4.0, HUDDLE_RADIUS), e -> e != mob && e.isAlive());
        if (friends.isEmpty()) {
            return null;
        }
        double x = 0;
        double y = 0;
        double z = 0;
        for (PathfinderMob friend : friends) {
            x += friend.getX();
            y += friend.getY();
            z += friend.getZ();
        }
        int n = friends.size();
        return new Vec3(x / n, y / n, z / n);
    }
}
