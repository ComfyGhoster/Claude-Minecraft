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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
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
    // A qué distancia (bloques) de ti puede echar a correr para reposicionarse
    private static final double REPOSITION_TRIGGER = 7.0;
    // Velocidad de las flechas (la misma que vanilla)
    private static final float ARROW_SPEED = 1.6F;

    // Esqueletos que llevan ahora el arco a la espalda (para contárselo a quien empiece a verlos)
    private static final Map<Mob, Boolean> ON_BACK = new WeakHashMap<>();

    // Al cerrar el mundo
    public static void clear() {
        ON_BACK.clear();
    }

    private final AbstractSkeleton mob;
    private Mode mode = Mode.BOW;
    private Mode swapTo;
    private int swapTicks = -1;
    private int shootCooldown;
    private int meleeCooldown;
    // El puñetazo: primero mueve el brazo y, estos ticks después, te da si sigues a su alcance (-1 = no está pegando)
    private static final int PUNCH_TICKS = 4;
    private int punchTicks = -1;
    // Alcance del puño, de borde a borde del cuerpo (bloques), y lo que puedes haberte alejado mientras baja el brazo
    private static final double PUNCH_GAP = 0.7;
    private static final double PUNCH_MARGIN = 0.3;
    private int repathTicks;
    private int unseenTicks;
    private int checkTicks;
    private int cornerTicks;
    // La carga: de vez en cuando guarda el arco y va a pegarte. Cuánto le queda de carga y cuánto falta para poder cargar otra vez
    private int chargeTicks;
    private int chargeCooldown = 100;
    private int chargeRoll = 20;
    // Reposicionarse corriendo: ticks que le quedan, adónde va, espera hasta poder repetirlo y cuenta atrás de la próxima tirada
    private boolean meleeRole;
    private int roleCheck = 1;
    private int repositionTicks;
    private int repositionCooldown = 40;
    private int repositionRoll = 5;
    private Vec3 repositionPos = Vec3.ZERO;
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
        punchTicks = -1;
        chargeTicks = 0;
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
        chargeTicks = 0;
        repositionTicks = 0;
        meleeRole = false;
        roleCheck = 1;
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
        updateRole(target);
        if (swapTicks >= 0) {
            swapTick();
        } else if (mode == Mode.BOW) {
            bowTick(target, dist, sees);
        } else {
            fistTick(target, dist, sees);
        }
    }

    // Tiradores y cuerpo a cuerpo: de los esqueletos con arco que van contra el mismo objetivo, solo una parte (skeletonShooterRatio, al
    // menos uno) sigue disparando; el resto guarda el arco y va a pegarte. Se reparte por el número de cada esqueleto (siempre los mismos)
    // y se revisa cada segundo, así que si muere un tirador otro ocupa su sitio
    private void updateRole(LivingEntity target) {
        if (--roleCheck > 0) {
            return;
        }
        roleCheck = 20;
        boolean before = meleeRole;
        if (!Config.SKELETON_MELEE.get()) {
            meleeRole = false;
        } else {
            List<AbstractSkeleton> group = mob.level().getEntitiesOfClass(AbstractSkeleton.class, mob.getBoundingBox().inflate(24.0),
                    s -> s.isAlive() && s.getTarget() == target && s.getMainHandItem().getItem() instanceof BowItem);
            int shooters = Math.max(1, (int) Math.round(group.size() * Config.SKELETON_SHOOTER_RATIO.get()));
            int rank = 0;
            for (AbstractSkeleton other : group) {
                if (other.getId() < mob.getId()) {
                    rank++;
                }
            }
            meleeRole = group.size() > 1 && rank >= shooters;
        }
        if (before && !meleeRole) {
            // Vuelve a ser tirador: el arco, de nuevo (acaba la carga)
            chargeTicks = 1;
        }
    }

    private void bowTick(LivingEntity target, double dist, boolean sees) {
        // Los de cuerpo a cuerpo no disparan: guardan el arco y van a pegarte
        if (meleeRole && Config.SKELETON_MELEE.get()) {
            chargeTicks = 100;
            startSwap(Mode.FISTS);
            return;
        }
        // ¿Acorralado? (sin sitio al que retroceder): se mira cada medio segundo cuando estás cerca
        if (--cornerTicks <= 0) {
            cornerTicks = 10;
            cornered = dist < CORNERED_DISTANCE && DefaultRandomPos.getPosAway(mob, 6, 3, target.position()) == null;
        }
        if (Config.SKELETON_MELEE.get() && (dist < FISTS_DISTANCE || (dist < CORNERED_DISTANCE && cornered))) {
            startSwap(Mode.FISTS);
            return;
        }
        // Reposicionarse: si te acercas, a veces sale CORRIENDO con el arco en la mano a otro sitio a buena distancia (con línea de visión
        // hacia ti) y desde allí vuelve a disparar. Mientras corre no tensa el arco
        if (repositionCooldown > 0) {
            repositionCooldown--;
        }
        if (repositionTicks > 0) {
            repositionTick(target, dist);
            return;
        }
        if (repositionCooldown <= 0 && dist < REPOSITION_TRIGGER && dist >= FISTS_DISTANCE && --repositionRoll <= 0) {
            repositionRoll = 10;
            if (mob.getRandom().nextDouble() < Config.SKELETON_REPOSITION_CHANCE.get() && startReposition(target)) {
                return;
            }
        }
        // De vez en cuando guarda el arco y se lanza a pegarte (cada segundo tira los dados, si te ve y no está muy lejos ni pegado)
        if (chargeCooldown > 0) {
            chargeCooldown--;
        }
        if (Config.SKELETON_MELEE.get() && chargeCooldown <= 0 && sees && dist >= 4.0 && dist <= 20.0 && --chargeRoll <= 0) {
            chargeRoll = 20;
            if (mob.getRandom().nextDouble() < Config.SKELETON_CHARGE_CHANCE.get()) {
                chargeTicks = 160 + mob.getRandom().nextInt(140);
                startSwap(Mode.FISTS);
                return;
            }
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

    // Busca un sitio al que huir (lejos de ti, desde donde te vea) y echa a correr hacia él. false = no hay a dónde ir
    private boolean startReposition(LivingEntity target) {
        double keepMin = Config.SKELETON_KEEP_MIN.get();
        double keepMax = Math.max(keepMin + 1.0, Config.SKELETON_KEEP_MAX.get());
        Vec3 best = null;
        double bestScore = -1.0;
        for (int i = 0; i < 6; i++) {
            Vec3 p = DefaultRandomPos.getPosAway(mob, 14, 6, target.position());
            if (p == null) {
                continue;
            }
            double d = p.distanceTo(target.position());
            if (d < keepMin + 1.0) {
                continue;
            }
            boolean los = mob.level().clip(new ClipContext(target.getEyePosition(), p.add(0.0, 1.6, 0.0), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, target)).getType() == HitResult.Type.MISS;
            double score = (los ? 10.0 : 0.0) + Math.min(d, keepMax + 2.0) + mob.getRandom().nextDouble() * 3.0;
            if (score > bestScore) {
                bestScore = score;
                best = p;
            }
        }
        if (best == null || !mob.getNavigation().moveTo(best.x, best.y, best.z, 1.5)) {
            repositionCooldown = 40;
            return false;
        }
        mob.stopUsingItem();
        repositionPos = best;
        repositionTicks = 60;
        return true;
    }

    private void repositionTick(LivingEntity target, double dist) {
        repositionTicks--;
        mob.stopUsingItem();
        if (repositionTicks % 4 == 0) {
            mob.getNavigation().moveTo(repositionPos.x, repositionPos.y, repositionPos.z, 1.5);
        }
        if (repositionTicks <= 0 || mob.position().distanceTo(repositionPos) < 1.6 || mob.getNavigation().isDone()) {
            repositionTicks = 0;
            repositionCooldown = Config.SKELETON_REPOSITION_COOLDOWN_SECONDS.get() * 20 + mob.getRandom().nextInt(40);
            mob.getNavigation().stop();
            shootCooldown = 6;
        }
    }

    private void fistTick(LivingEntity target, double dist, boolean sees) {
        boolean charging = chargeTicks > 0;
        // (siendo de cuerpo a cuerpo de la cuadrilla, la carga no se acaba)
        if (charging && !meleeRole && --chargeTicks <= 0) {
            chargeCooldown = Config.SKELETON_CHARGE_COOLDOWN_SECONDS.get() * 20;
            charging = false;
        } else if (meleeRole) {
            charging = true;
        }
        // Cargando no vuelve al arco por estar lejos: corre hacia ti hasta que se le acaba la carga
        if (!charging && dist > BOW_AGAIN_DISTANCE) {
            startSwap(Mode.BOW);
            return;
        }
        if (--repathTicks <= 0) {
            repathTicks = 5;
            mob.getNavigation().moveTo(target, charging ? 1.3 : 1.2);
        }
        if (meleeCooldown > 0) {
            meleeCooldown--;
        }
        if (punchTicks >= 0) {
            if (--punchTicks == PUNCH_TICKS - 1) {
                mob.swing(InteractionHand.MAIN_HAND);
            }
            if (punchTicks < 0 && sees && inPunchRange(target, PUNCH_GAP + PUNCH_MARGIN)) {
                mob.doHurtTarget(target);
            }
        } else if (meleeCooldown <= 0 && sees && inPunchRange(target, PUNCH_GAP)) {
            // (con Comfy's Combat, su destello avisa del puñetazo y el brazo espera ese instante)
            int wait = com.comfyghoster.comfysscarymonsters.attack.CombatCompat.announce(mob, target, PUNCH_TICKS);
            if (wait <= 0) {
                mob.swing(InteractionHand.MAIN_HAND);
            }
            punchTicks = PUNCH_TICKS - 1 + wait;
            meleeCooldown = 20 + wait;
        }
    }

    // (en redondo: la caja de ataque de Minecraft llega bastante más lejos en diagonal; se usa solo para la altura)
    private boolean inPunchRange(LivingEntity target, double reach) {
        double dx = target.getX() - mob.getX();
        double dz = target.getZ() - mob.getZ();
        double gap = Math.sqrt(dx * dx + dz * dz) - (target.getBbWidth() + mob.getBbWidth()) / 2.0;
        return gap <= reach && target.getBoundingBox().minY <= mob.getBoundingBox().maxY && target.getBoundingBox().maxY >= mob.getBoundingBox().minY;
    }

    // ---- Cambiar de arma

    private void startSwap(Mode to) {
        mob.stopUsingItem();
        mob.getNavigation().stop();
        swapTo = to;
        swapTicks = 0;
        punchTicks = -1;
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
        int ticks = Mth.floor(Mth.lerp(t, 8.0F, 25.0F) * Config.SKELETON_FIRE_DELAY_SCALE.get().floatValue());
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
