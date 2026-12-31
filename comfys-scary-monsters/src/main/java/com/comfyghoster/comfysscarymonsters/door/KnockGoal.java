package com.comfyghoster.comfysscarymonsters.door;

import java.util.EnumSet;

import com.comfyghoster.comfysscarymonsters.Config;
import com.comfyghoster.comfysscarymonsters.MobAnim;
import com.comfyghoster.comfysscarymonsters.MobAnimPayload;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.DoorBlock;
import net.neoforged.neoforge.event.EventHooks;

// Tarea de IA: ir a llamar a una puerta (la orden la da KnockDirector). El zombi camina hasta el lado de fuera, se para
// mirando a la puerta, llama 3 veces (toc... toc... toc), se queda quieto en silencio unos segundos y, a veces, vuelve a
// llamar. Luego se va. Si en cualquier momento ve a alguien (por ejemplo, porque abres la puerta), deja esto y ataca
public class KnockGoal extends Goal {
    private enum Phase { WALK, KNOCK, WAIT, BASH }

    // Si en 30 s no ha llegado, se olvida
    private static final int WALK_TIMEOUT = 600;
    // Golpes: en estos ticks de la tanda
    private static final int FIRST_KNOCK = 6;
    private static final int KNOCKS = 3;
    private static final int KNOCK_ANIM_TICKS = FIRST_KNOCK + KNOCKS * KnockDirector.KNOCK_GAP + 6;
    private static final float SECOND_ROUND_CHANCE = 0.3F;

    private final Mob mob;
    private KnockDirector.Door door;
    private Phase phase;
    private int ticks;
    private int waitTicks;
    private int rounds;
    private boolean finished;

    public KnockGoal(Mob mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return KnockDirector.orderOf(mob) != null && mob.getTarget() == null;
    }

    @Override
    public boolean canContinueToUse() {
        return !finished && mob.getTarget() == null && door != null && mob.level() instanceof ServerLevel level
                && DoorBlock.isWoodenDoor(level.getBlockState(door.pos()))
                // El que viene por haberte visto entrar a una casa solo se acuerda de la puerta un tiempo
                && (!door.isSiege() || level.getGameTime() < door.siegeUntil());
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        door = KnockDirector.orderOf(mob);
        phase = Phase.WALK;
        ticks = 0;
        rounds = 0;
        finished = false;
        walk();
    }

    @Override
    public void tick() {
        ticks++;
        BlockPos outside = door.outside();
        switch (phase) {
            case WALK -> {
                if (mob.distanceToSqr(outside.getX() + 0.5, outside.getY(), outside.getZ() + 0.5) < 1.5 * 1.5) {
                    startRound();
                } else if (ticks > WALK_TIMEOUT) {
                    finished = true;
                } else if (ticks % 20 == 0 && mob.getNavigation().isDone()) {
                    walk();
                }
            }
            case KNOCK -> {
                hold();
                int k = ticks - FIRST_KNOCK;
                if (k >= 0 && k % KnockDirector.KNOCK_GAP == 0 && k / KnockDirector.KNOCK_GAP < KNOCKS
                        && mob.level() instanceof ServerLevel level) {
                    KnockDirector.knockSound(level, door.pos());
                }
                if (ticks >= KNOCK_ANIM_TICKS) {
                    ticks = 0;
                    if (door.isSiege() && Config.DOOR_BREAKING.get() && mob.level() instanceof ServerLevel level
                            && EventHooks.canEntityGrief(level, mob)) {
                        // Te vio entrar: tras llamar, no se va, aporrea la puerta (con las mismas reglas que DoorBashGoal)
                        phase = Phase.BASH;
                        MobAnimPayload.send(mob, MobAnim.DOOR_BASH, DoorBashGoal.MAX_TICKS);
                    } else {
                        phase = Phase.WAIT;
                        waitTicks = 60 + mob.getRandom().nextInt(50);
                    }
                }
            }
            case BASH -> {
                hold();
                if (!(mob.level() instanceof ServerLevel level) || DoorBreaking.closedWoodenDoor(level, door.pos()) == null
                        || ticks > DoorBashGoal.MAX_TICKS || !EventHooks.canEntityGrief(level, mob)) {
                    // Rota o abierta (o cansado): se acabó la puerta, ahora va a por ti (ver stop)
                    finished = true;
                } else if (ticks % DoorBashGoal.HIT_INTERVAL == DoorBashGoal.HIT_TICK) {
                    DoorBreaking.hit(level, door.pos(), mob);
                }
            }
            case WAIT -> {
                // Silencio... quieto, mirando a la puerta
                hold();
                if (ticks >= waitTicks) {
                    if (rounds < 2 && mob.getRandom().nextFloat() < SECOND_ROUND_CHANCE) {
                        startRound();
                    } else {
                        finished = true;
                    }
                }
            }
        }
    }

    @Override
    public void stop() {
        if (phase == Phase.KNOCK || phase == Phase.BASH) {
            MobAnimPayload.send(mob, MobAnim.NONE, 0);
        }
        // Si venía por haberte visto entrar y todavía se acuerda: sabe que estás ahí dentro, así que va a por ti
        // (a partir de aquí manda su ataque normal: perseguir, rugir, abalanzarse...)
        if (door.isSiege() && mob.getTarget() == null && mob.level() instanceof ServerLevel level
                && level.getGameTime() < door.siegeUntil() && phase != Phase.WALK
                && level.getPlayerByUUID(door.siegePlayer()) instanceof Player player
                && player.isAlive() && !player.isCreative() && !player.isSpectator()) {
            // (para el sigilo: sabe dónde estás, así que te ha descubierto)
            com.comfyghoster.comfysscarymonsters.stealth.Stealth.alert(mob, player);
            mob.setTarget(player);
        }
        KnockDirector.clearOrder(mob);
        door = null;
        finished = false;
    }

    private void walk() {
        BlockPos outside = door.outside();
        // Ruta EXACTA hasta ese bloque (precisión 0): con la normal (moveTo con coordenadas) Minecraft se conforma con llegar a 1 bloque,
        // y si llegaba de frente se quedaba parado justo antes, sin llegar nunca a llamar
        net.minecraft.world.level.pathfinder.Path path = mob.getNavigation().createPath(outside, 0);
        if (path != null) {
            mob.getNavigation().moveTo(path, 0.9);
        } else {
            mob.getNavigation().moveTo(outside.getX() + 0.5, outside.getY(), outside.getZ() + 0.5, 0.9);
        }
    }

    private void startRound() {
        rounds++;
        phase = Phase.KNOCK;
        ticks = 0;
        MobAnimPayload.send(mob, MobAnim.KNOCK, KNOCK_ANIM_TICKS);
    }

    // Quieto delante de la puerta, mirándola
    private void hold() {
        BlockPos pos = door.pos();
        mob.getLookControl().setLookAt(pos.getX() + 0.5, pos.getY() + 1.3, pos.getZ() + 0.5);
        mob.getNavigation().stop();
        mob.getMoveControl().setWantedPosition(mob.getX(), mob.getY(), mob.getZ(), 0.0);
    }
}
