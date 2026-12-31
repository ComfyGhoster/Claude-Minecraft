package com.comfyghoster.comfysscarymonsters.horde;

import java.util.EnumSet;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import com.comfyghoster.comfysscarymonsters.ModSounds;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

// Zombis de una horda "de caza": durante un tiempo van a por un jugador concreto aunque no lo vean (cada 2 s recalculan
// el camino hasta donde está AHORA). En cuanto lo ven, su IA normal se encarga (perseguir, rugir, saltar...).
// Algunos contestan al llegar con un gruñido (los de la horda del rugido "responden" a quien rugió)
public final class HordeHunt {
    // Si el jugador se aleja más que esto o cambia de mundo, lo dejan
    private static final double GIVE_UP_DISTANCE = 96.0;

    static final class Hunt {
        UUID player;
        long until;
        long answerAt = -1;
    }

    private static final Map<Mob, Hunt> HUNTS = new WeakHashMap<>();

    private HordeHunt() {
    }

    // Al cerrar el mundo
    static void clear() {
        HUNTS.clear();
    }

    // Este zombi caza a este jugador durante tantos ticks; answerDelay >= 0 = gruñe al cabo de ese tiempo
    public static void hunt(Mob mob, Player player, int ticks, int answerDelay) {
        Hunt hunt = new Hunt();
        hunt.player = player.getUUID();
        long now = mob.level().getGameTime();
        hunt.until = now + ticks;
        if (answerDelay >= 0) {
            hunt.answerAt = now + answerDelay;
        }
        HUNTS.put(mob, hunt);
    }

    // ---- Tarea: cazar (prioridad 3, como acudir a un rugido: por detrás del ataque, por delante de pasear)

    public static final class HuntGoal extends Goal {
        private final Mob mob;
        private Hunt hunt;
        private int repathTicks;

        public HuntGoal(Mob mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        private Player prey(Hunt h) {
            if (h == null || mob.level().getGameTime() >= h.until || mob.getTarget() != null) {
                return null;
            }
            Player player = mob.level().getPlayerByUUID(h.player);
            if (player == null || !player.isAlive() || player.isSpectator() || player.isCreative()
                    || player.distanceToSqr(mob) > GIVE_UP_DISTANCE * GIVE_UP_DISTANCE) {
                return null;
            }
            return player;
        }

        @Override
        public boolean canUse() {
            return prey(HUNTS.get(mob)) != null;
        }

        @Override
        public boolean canContinueToUse() {
            return HUNTS.get(mob) == hunt && prey(hunt) != null;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            hunt = HUNTS.get(mob);
            repathTicks = 0;
        }

        @Override
        public void tick() {
            if (hunt.answerAt > 0 && mob.level().getGameTime() >= hunt.answerAt) {
                hunt.answerAt = -1;
                if (!mob.isSilent()) {
                    mob.playSound(ModSounds.ZOMBIE_ANSWER.get(), 1.8F, 0.9F + mob.getRandom().nextFloat() * 0.2F);
                }
            }
            Player player = prey(hunt);
            if (player != null && --repathTicks <= 0) {
                // (un poco al azar: si no, toda la horda buscaría camino en el mismo tick, y eso se nota como un tirón)
                repathTicks = 35 + mob.getRandom().nextInt(11);
                mob.getNavigation().moveTo(player, 1.0);
            }
        }

        @Override
        public void stop() {
            mob.getNavigation().stop();
            if (hunt != null && mob.level().getGameTime() >= hunt.until) {
                HUNTS.remove(mob);
            }
            hunt = null;
        }
    }
}
