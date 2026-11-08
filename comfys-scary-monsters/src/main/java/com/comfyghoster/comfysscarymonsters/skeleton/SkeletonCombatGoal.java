package com.comfyghoster.comfysscarymonsters.skeleton;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.comfyghoster.comfysscarymonsters.BowStatePayload;
import com.comfyghoster.comfysscarymonsters.Config;
import com.comfyghoster.comfysscarymonsters.MobAnim;
import com.comfyghoster.comfysscarymonsters.MobAnimPayload;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.phys.Vec3;

// Combate nuevo de los esqueletos (sustituye al de vanilla mientras tienen un objetivo y un arco):
// CON ARCO
// - se mantiene a skeletonKeepMin-skeletonKeepMax bloques (8-14): si te acercas retrocede mirándote; si estás lejos o
//   no te ve, se acerca; dentro de esa distancia se queda quieto apuntando (nada de pasos laterales torpes)
// - dispara más rápido cuanto más cerca estás (tensa menos el arco y espera menos entre flechas)
// - con skeletonLeadAim apunta adonde vas a estar (calcula hacia dónde te mueves) y con mejor puntería
// A PUÑETAZOS
// - si te pegas a él (<2,2 bloques) o está acorralado (<4 y sin sitio para retroceder), se echa el arco a la espalda y
//   te pega; cuando te alejas (>5) vuelve a sacar el arco. El cambio tiene su animación (MobAnim.SWAP_WEAPON)
// En el servidor el arco NUNCA sale de su mano (se guarda y se suelta al morir como siempre): solo los clientes lo
// dibujan a la espalda (BowStatePayload)
// Cede el paso a lo de vanilla si arde al sol (huye a la sombra) o hay lobos cerca (se aparta)
public class SkeletonCombatGoal extends Goal {
    private enum Mode { BOW, FISTS }

    public static final int SWAP_TICKS = 10;
    // Tick del cambio en que el arco pasa de la mano a la espalda (o al revés)
    private static final int SWAP_TOGGLE = 5;
    private static final double FISTS_DISTANCE = 2.2;
    private static final double CORNERED_DISTANCE = 4.0;
    private static final double BOW_AGAIN_DISTANCE = 5.0;
    private static final double MAX_SHOOT_DISTANCE = 24.0;
    // Velocidad de las flechas (la misma que vanilla)
    private static final float ARROW_SPEED = 1.6F;

    // Esqueletos que llevan ahora el arco a la espalda (para contárselo a quien empiece a verlos)
    private static final Map<Mob, Boolean> ON_BACK = new WeakHashMap<>();

    private final AbstractSkeleton mob;
    private Mode mode = Mode.BOW;
    private Mode swapTo;
    private int swapTicks = -1;
    private int shootCooldown;
    private int meleeCooldown;
    private int repathTicks;
    private int unseenTicks;
    private int checkTicks;
    private int cornerTicks;
    private boolean cornered;
    private boolean wolfNear;
    private Vec3 lastTargetPos = Vec3.ZERO;
    private Vec3 targetVelocity = Vec3.ZERO;

    public SkeletonCombatGoal(AbstractSkeleton mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    public static boolean isBowOnBack(Mob mob) {
        return ON_BACK.containsKey(mob);
    }

    // ---- Cuándo funciona

    private boolean validTarget(LivingEntity target) {
        return target != null && target.isAlive() && !(target instanceof Player player && (player.isCreative() || player.isSpectator()));
    }

    private boolean holdsBow() {
        return mob.getMainHandItem().getItem() instanceof BowItem;
    }

    // ¿Debe dejar paso a lo de vanilla? (arde al sol → huir a la sombra; lobos cerca → apartarse)
    private boolean shouldYield() {
        if (mob.isOnFire() && mob.level().isDay() && mob.level().canSeeSky(mob.blockPosition())) {
            return true;
        }
        if (--checkTicks <= 0) {
            checkTicks = 10;
            wolfNear = !mob.level().getEntitiesOfClass(Wolf.class, mob.getBoundingBox().inflate(6.0)).isEmpty();
        }
        return wolfNear;
    }

    @Override
    public boolean canUse() {
        return Config.SKELETON_COMBAT.get() && validTarget(mob.getTarget()) && holdsBow() && !shouldYield();
    }

    @Override
    public boolean canContinueToUse() {
        return canUse();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        mob.setAggressive(true);
        mode = Mode.BOW;
        swapTicks = -1;
        shootCooldown = 10;
        repathTicks = 0;
        LivingEntity target = mob.getTarget();
        lastTargetPos = target != null ? target.position() : mob.position();
        targetVelocity = Vec3.ZERO;
    }

    @Override
    public void stop() {
        mob.setAggressive(false);
        mob.stopUsingItem();
        mob.getNavigation().stop();
        if (isBowOnBack(mob)) {
            setOnBack(false);
        }
        mode = Mode.BOW;
        swapTicks = -1;
    }

    // ---- Cada tick

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        if (target == null) {
            return;
        }
        // Hacia dónde se mueve el objetivo (media suave de lo que avanzó en cada tick)
        Vec3 pos = target.position();
        targetVelocity = targetVelocity.scale(0.6).add(pos.subtract(lastTargetPos).scale(0.4));
        lastTargetPos = pos;
        double dist = mob.distanceTo(target);
        boolean sees = mob.getSensing().hasLineOfSight(target);
        mob.getLookControl().setLookAt(target, 30.0F, 30.0F);
        if (swapTicks >= 0) {
            swapTick();
        } else if (mode == Mode.BOW) {
            bowTick(target, dist, sees);
        } else {
            fistTick(target, dist, sees);
        }
    }

    private void bowTick(LivingEntity target, double dist, boolean sees) {
        // ¿Acorralado? (sin sitio al que retroceder): se mira cada medio segundo cuando estás cerca
        if (--cornerTicks <= 0) {
            cornerTicks = 10;
            cornered = dist < CORNERED_DISTANCE && DefaultRandomPos.getPosAway(mob, 6, 3, target.position()) == null;
        }
        if (Config.SKELETON_MELEE.get() && (dist < FISTS_DISTANCE || (dist < CORNERED_DISTANCE && cornered))) {
            startSwap(Mode.FISTS);
            return;
        }
        double keepMin = Config.SKELETON_KEEP_MIN.get();
        double keepMax = Math.max(keepMin + 1.0, Config.SKELETON_KEEP_MAX.get());
        if (--repathTicks <= 0) {
            repathTicks = 10;
            if (!sees || dist > keepMax) {
                mob.getNavigation().moveTo(target, 1.0);
            } else if (dist < keepMin) {
                // Retrocede (alejándose de ti) sin dejar de mirarte
                Vec3 away = DefaultRandomPos.getPosAway(mob, 8, 4, target.position());
                if (away != null) {
                    mob.getNavigation().moveTo(away.x, away.y, away.z, 1.15);
                } else {
                    mob.getNavigation().stop();
                }
            } else {
                mob.getNavigation().stop();
            }
        }
        if (shootCooldown > 0) {
            shootCooldown--;
        }
        if (mob.isUsingItem()) {
            unseenTicks = sees ? 0 : unseenTicks + 1;
            if (unseenTicks > 40) {
                mob.stopUsingItem();
                return;
            }
            int drawn = mob.getTicksUsingItem();
            if (sees && drawn >= drawTicks(dist)) {
                mob.stopUsingItem();
                shoot(target, BowItem.getPowerForTime(drawn), dist);
                shootCooldown = cooldownTicks(dist);
            }
        } else if (sees && shootCooldown <= 0 && dist <= MAX_SHOOT_DISTANCE) {
            mob.startUsingItem(ProjectileUtil.getWeaponHoldingHand(mob, item -> item instanceof BowItem));
        }
    }

    private void fistTick(LivingEntity target, double dist, boolean sees) {
        if (dist > BOW_AGAIN_DISTANCE) {
            startSwap(Mode.BOW);
            return;
        }
        if (--repathTicks <= 0) {
            repathTicks = 5;
            mob.getNavigation().moveTo(target, 1.2);
        }
        if (meleeCooldown > 0) {
            meleeCooldown--;
        }
        if (meleeCooldown <= 0 && sees && mob.isWithinMeleeAttackRange(target)) {
            mob.swing(InteractionHand.MAIN_HAND);
            mob.doHurtTarget(target);
            meleeCooldown = 20;
        }
    }

    // ---- Cambiar de arma

    private void startSwap(Mode to) {
        mob.stopUsingItem();
        mob.getNavigation().stop();
        swapTo = to;
        swapTicks = 0;
        MobAnimPayload.send(mob, MobAnim.SWAP_WEAPON, SWAP_TICKS);
    }

    private void swapTick() {
        swapTicks++;
        if (swapTicks == SWAP_TOGGLE) {
            setOnBack(swapTo == Mode.FISTS);
        }
        if (swapTicks >= SWAP_TICKS) {
            mode = swapTo;
            swapTicks = -1;
            repathTicks = 0;
            meleeCooldown = 5;
            shootCooldown = 5;
        }
    }

    private void setOnBack(boolean onBack) {
        if (onBack) {
            ON_BACK.put(mob, Boolean.TRUE);
        } else {
            ON_BACK.remove(mob);
        }
        BowStatePayload.send(mob, onBack);
        mob.playSound(SoundEvents.ARMOR_EQUIP_GENERIC.value(), 0.8F, onBack ? 0.8F : 1.1F);
    }

    // ---- Disparo

    // Cuánto tensa el arco: 12 ticks si estás cerca (≤5 bloques), 20 (como vanilla) si estás lejos (≥15)
    private static int drawTicks(double dist) {
        float t = Mth.clamp((float) ((dist - 5.0) / 10.0), 0.0F, 1.0F);
        return Mth.floor(Mth.lerp(t, 12.0F, 20.0F));
    }

    // Espera entre flechas: 8 ticks cerca, 25 lejos (y algo más en fácil)
    private int cooldownTicks(double dist) {
        float t = Mth.clamp((float) ((dist - 5.0) / 10.0), 0.0F, 1.0F);
        int ticks = Mth.floor(Mth.lerp(t, 8.0F, 25.0F));
        return mob.level().getDifficulty() == Difficulty.EASY ? ticks + 10 : ticks;
    }

    private void shoot(LivingEntity target, float power, double dist) {
        // El disparo de vanilla (así cada esqueleto usa su flecha: las de los stray ralentizan, las de los bogged envenenan)
        mob.performRangedAttack(target, power);
        if (!Config.SKELETON_LEAD_AIM.get()) {
            return;
        }
        // ...y luego la reorientamos hacia donde vas a estar cuando llegue, con mejor puntería
        List<AbstractArrow> arrows = mob.level().getEntitiesOfClass(AbstractArrow.class, mob.getBoundingBox().inflate(2.0),
                arrow -> arrow.getOwner() == mob && arrow.tickCount == 0);
        double flightTicks = dist / ARROW_SPEED * 1.1;
        Vec3 lead = targetVelocity.scale(flightTicks);
        if (lead.length() > 6.0) {
            lead = lead.normalize().scale(6.0);
        }
        float inaccuracy = Math.max(0.0F, (14 - mob.level().getDifficulty().getId() * 4) * 0.4F);
        for (AbstractArrow arrow : arrows) {
            double dx = target.getX() + lead.x - arrow.getX();
            double dy = target.getY(0.3333) + lead.y - arrow.getY();
            double dz = target.getZ() + lead.z - arrow.getZ();
            double horizontal = Math.sqrt(dx * dx + dz * dz);
            arrow.shoot(dx, dy + horizontal * 0.2, dz, ARROW_SPEED, inaccuracy);
        }
    }
}
