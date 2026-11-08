package com.comfyghoster.comfysscarymonsters.door;

import java.util.EnumSet;

import com.comfyghoster.comfysscarymonsters.Config;
import com.comfyghoster.comfysscarymonsters.MobAnim;
import com.comfyghoster.comfysscarymonsters.MobAnimPayload;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.neoforged.neoforge.event.EventHooks;

// Tarea de IA: aporrear una puerta. Un zombi que persigue a alguien y choca con una puerta de madera cerrada que está en su
// camino se para delante y la golpea con los dos brazos (un golpe cada segundo) hasta romperla (DoorBreaking), hasta que
// alguien la abra o hasta que deje de perseguir. Para que los zombis "vean" las puertas como camino, al aparecer se les
// deja planear rutas a través de ellas (ver ZombieCalls.onJoin)
public class DoorBashGoal extends Goal {
    // Un golpe cada segundo; el golpe cae en este tick del ciclo (cuando los brazos bajan en la animación)
    public static final int HIT_INTERVAL = 20;
    public static final int HIT_TICK = 8;
    // Como mucho un minuto seguido golpeando
    private static final int MAX_TICKS = 1200;

    private final Mob mob;
    private BlockPos doorPos;
    private int ticks;

    public DoorBashGoal(Mob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!Config.DOOR_BREAKING.get() || mob.getTarget() == null || !mob.horizontalCollision
                || !(mob.level() instanceof ServerLevel level) || !EventHooks.canEntityGrief(level, mob)) {
            return false;
        }
        // Igual que hace Minecraft con las puertas: ¿alguno de los próximos pasos del camino es una puerta, aquí al lado?
        Path path = mob.getNavigation().getPath();
        if (path != null && !path.isDone()) {
            for (int i = 0; i < Math.min(path.getNextNodeIndex() + 2, path.getNodeCount()); i++) {
                Node node = path.getNode(i);
                BlockPos pos = new BlockPos(node.x, node.y + 1, node.z);
                if (mob.distanceToSqr(pos.getX(), mob.getY(), pos.getZ()) <= 2.25) {
                    doorPos = DoorBreaking.closedWoodenDoor(level, pos);
                    if (doorPos != null) {
                        return true;
                    }
                }
            }
        }
        doorPos = DoorBreaking.closedWoodenDoor(level, mob.blockPosition().above());
        return doorPos != null;
    }

    @Override
    public boolean canContinueToUse() {
        return ticks < MAX_TICKS && mob.getTarget() != null && mob.level() instanceof ServerLevel level
                && DoorBreaking.closedWoodenDoor(level, doorPos) != null
                && mob.distanceToSqr(doorPos.getX() + 0.5, mob.getY(), doorPos.getZ() + 0.5) < 2.5 * 2.5;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        ticks = 0;
        MobAnimPayload.send(mob, MobAnim.DOOR_BASH, MAX_TICKS);
    }

    @Override
    public void tick() {
        ticks++;
        mob.getLookControl().setLookAt(doorPos.getX() + 0.5, doorPos.getY() + 1.2, doorPos.getZ() + 0.5);
        mob.getNavigation().stop();
        mob.getMoveControl().setWantedPosition(mob.getX(), mob.getY(), mob.getZ(), 0.0);
        if (ticks % HIT_INTERVAL == HIT_TICK && mob.level() instanceof ServerLevel level) {
            DoorBreaking.hit(level, doorPos, mob);
        }
    }

    @Override
    public void stop() {
        MobAnimPayload.send(mob, MobAnim.NONE, 0);
        doorPos = null;
    }
}
