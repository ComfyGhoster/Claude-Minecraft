package com.comfyghoster.comfyscombat.duel;

import java.util.EnumSet;

import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.DuelFxPayload;
import com.comfyghoster.comfyscombat.ServerFists;
import com.comfyghoster.comfyscombat.Strike;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// El cerebro de un zombi duelista: se acerca, da golpes y combos como el jugador (los mismos Strike: puños, o espada si lleva), y mientras
// el jugador le va a golpear decide si esquivar, cubrirse (parada perfecta si lo hace justo) o aguantar. Tras esquivar o parar contraataca
// al instante. Cede el paso a la secuencia de golpes seguidos (Duel.Tangle)
public class ZombieDuelGoal extends Goal {
    private final Zombie mob;

    public ZombieDuelGoal(Zombie mob) {
        this.mob = mob;
        setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
    }

    private boolean validTarget(LivingEntity target) {
        return target != null && target.isAlive() && !(target instanceof Player player && (player.isCreative() || player.isSpectator()));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = mob.getTarget();
        return !com.comfyghoster.comfyscombat.AirCombo.helpless(mob) && Duel.isDuelist(mob) && validTarget(target) && mob.distanceTo(target) < 18.0f && !Duel.inTangle(mob);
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
    }

    @Override
    public void stop() {
        mob.setAggressive(false);
        mob.getNavigation().stop();
        Duel.State st = Duel.state(mob);
        if (st.mode != Duel.IDLE) {
            st.mode = Duel.IDLE;
        }
        // Deja la cuadrilla: al volver a pelear decidirá su papel de nuevo
        Tactics.release(mob, mob.getTarget());
        st.role = -1;
    }

    // Alcance del golpe medido de borde a borde del cuerpo (la espada llega algo más; desde la silla de un caballo, más aún: la montura
    // lo pone por delante). Lo que mide de verdad el brazo o la espada: antes era 1,9 / 2,5 (más 0,9 al impactar), y un zombi sin arma
    // llegaba más lejos que el jugador con los puños (2,2) y casi como con espada (3)
    private static final double FIST_GAP = 0.9;
    private static final double SWORD_GAP = 1.6;
    // Lo que puedes haberte alejado desde que empezó el golpe y que aún te alcance
    private static final double IMPACT_MARGIN = 0.3;
    // La zambullida: tiene que tocarte
    private static final double POUNCE_GAP = 0.6;

    private double reach() {
        return (Duel.hasSword(mob) ? SWORD_GAP : FIST_GAP) + com.comfyghoster.comfyscombat.Riders.saddleReach(mob);
    }

    private double gap(LivingEntity target) {
        // Fuera de su alcance EN ALTURA (subido a un árbol, a un pilar, en lo alto de un muro... o muy abajo): como si estuviera lejísimos.
        // Ni le pega ni empieza golpes al aire; intenta acercarse, como los zombis normales de Minecraft (antes solo contaba la distancia
        // en horizontal, y con el jugador justo encima le llegaban los golpes)
        AABB own = mob.getBoundingBox();
        AABB other = target.getBoundingBox();
        if (other.minY > own.maxY + REACH_ABOVE || other.maxY < own.minY - REACH_BELOW) {
            return Double.MAX_VALUE;
        }
        double dx = target.getX() - mob.getX();
        double dz = target.getZ() - mob.getZ();
        return Math.sqrt(dx * dx + dz * dz) - target.getBbWidth() / 2.0 - mob.getBbWidth() / 2.0;
    }

    // Hasta dónde llegan sus golpes por encima de su cabeza y por debajo de sus pies (bloques)
    private static final double REACH_ABOVE = 0.1;
    private static final double REACH_BELOW = 0.5;

    @Override
    public void tick() {
        LivingEntity target = mob.getTarget();
        if (target == null) {
            return;
        }
        Duel.State st = Duel.state(mob);
        int now = Duel.now(mob);
        Tactics.touch(mob, target, now);
        // Al alejarse mira hacia donde corre (no de espaldas): así se nota que se aparta de verdad
        if (st.role != Tactics.RETREAT || st.mode != Duel.IDLE) {
            mob.getLookControl().setLookAt(target, 40.0f, 40.0f);
        }
        if (st.attackCooldown > 0) {
            st.attackCooldown--;
        }
        if (st.guardCooldown > 0) {
            st.guardCooldown--;
        }
        if (st.dodgeCooldown > 0) {
            st.dodgeCooldown--;
        }
        if (now < st.staggerUntil) {
            mob.getNavigation().stop();
            return;
        }
        switch (st.mode) {
            case Duel.STRIKE -> strikeTick(target, st, now);
            case Duel.GUARD -> {
                mob.getNavigation().stop();
                if (now >= st.guardUntil) {
                    st.mode = Duel.IDLE;
                }
            }
            case Duel.DODGE -> {
                if (now >= st.dodgeUntil) {
                    st.mode = Duel.IDLE;
                }
            }
            case Duel.POUNCE -> pounceTick(target, st, now);
            default -> {
                if (st.windupUntil == 0 || now > st.windupUntil + 2) {
                    st.windupUntil = 0;
                    idleTick(target, st, now);
                } else {
                    // Tomando impulso: el destello ya ha salido y el primer golpe del combo llega a su tiempo
                    mob.getNavigation().stop();
                    if (now >= st.windupUntil) {
                        st.windupUntil = 0;
                        beginStep(st, now);
                    }
                }
            }
        }
    }

    private void idleTick(LivingEntity target, Duel.State st, int now) {
        Tactics.update(mob, target, st, now);
        double gap = gap(target);
        boolean runner = Duel.isRunner(mob);
        if (target instanceof ServerPlayer player) {
            int in = ServerFists.nextImpactIn(player);
            // Reacciona a un golpe del jugador que va a llegar: cada zombi decide por su cuenta si esquiva, se cubre o aguanta (y no todos
            // a la vez: si otro acaba de esquivar, es mucho menos probable que este también lo haga)
            if (gap < 3.2 && now >= st.reactUntil && in >= 2 && in <= 8) {
                st.reactUntil = now + 10;
                // (malherido se lo piensa todo mucho más: casi siempre intenta esquivar o cubrirse)
                boolean wounded = ZombieFeedGoal.wounded(mob);
                if (mob.getRandom().nextFloat() < (wounded ? 0.95f : 0.5f + 0.5f * Tactics.hesitant(mob))) {
                    float roll = mob.getRandom().nextFloat();
                    float dodgeChance = 0.08f + 0.4f * Tactics.dodgy(mob);
                    if (wounded) {
                        dodgeChance = Math.min(0.5f, dodgeChance * 1.8f);
                    }
                    if (Tactics.dodgedRecently(target, now)) {
                        dodgeChance *= 0.3f;
                    }
                    float guardChance = (0.10f + 0.35f * (1.0f - Tactics.dodgy(mob))) * Config.MOB_GUARD_SCALE.get().floatValue();
                    if (wounded) {
                        guardChance = Math.min(0.5f, guardChance * 1.8f);
                    }
                    if (roll < dodgeChance && st.dodgeCooldown <= 0) {
                        Tactics.noteDodge(target, now);
                        dodge(target, st, now);
                        return;
                    } else if (roll < dodgeChance + guardChance && st.guardCooldown <= 0) {
                        guard(st, now);
                        return;
                    }
                }
            }
            // El jugador se acerca a pegar: algunos se apartan por su cuenta y se reposicionan (los miedosos más, los que rodean más aún)
            if (Config.MOB_TACTICS.get() && now >= st.threatCheckAt && now >= st.retreatCooldownUntil && gap < 4.2
                    && (in >= 0 || player.swinging)) {
                st.threatCheckAt = now + 8;
                float chance = 0.08f + 0.32f * Tactics.skittish(mob);
                if (st.role == Tactics.ENGAGE && Tactics.boldness(mob) > 0.6f) {
                    chance *= 0.5f;
                }
                if (st.role == Tactics.CIRCLE) {
                    chance *= 1.6f;
                }
                if (Tactics.crowd(mob, target, now) >= 3) {
                    chance *= 1.3f;
                }
                if (mob.getRandom().nextFloat() < chance && Tactics.retreat(mob, target, st, now)) {
                    mob.getNavigation().stop();
                }
            }
        }
        if (st.role == Tactics.RETREAT) {
            if (now >= st.roleUntil || gap > 7.0 || (st.retreatPos != null && mob.position().distanceTo(st.retreatPos) < 1.5)) {
                st.role = -1;
            } else {
                if (mob.tickCount % 5 == 0 && st.retreatPos != null) {
                    // (casi a la velocidad de correr del jugador)
                    mob.getNavigation().moveTo(st.retreatPos.x, st.retreatPos.y, st.retreatPos.z, runner ? 1.7 : 1.45);
                }
                return;
            }
        }
        if (st.role == Tactics.CIRCLE) {
            circleTick(target, st, now, gap, runner);
            return;
        }
        if (gap > reach()) {
            if (mob.tickCount % 5 == 0) {
                mob.getNavigation().moveTo(target, Duel.isRunner(mob) ? 1.3 : 1.05);
            }
            return;
        }
        mob.getNavigation().stop();
        if ((st.counter || st.attackCooldown <= 0) && mob.getSensing().hasLineOfSight(target)) {
            startCombo(st, now);
        }
    }

    // Rodea al jugador en círculos a su distancia, sin atacar; cuando le apetece (y más si hay otros rodeando) se lanza encima de un salto
    private void circleTick(LivingEntity target, Duel.State st, int now, double gap, boolean runner) {
        if (gap > st.ring + 3.0) {
            if (mob.tickCount % 5 == 0) {
                mob.getNavigation().moveTo(target, runner ? 1.3 : 1.05);
            }
        } else if (mob.tickCount % 6 == 0) {
            Vec3 p = Tactics.circlePoint(mob, target, st);
            mob.getNavigation().moveTo(p.x, p.y, p.z, runner ? 1.2 : 1.0);
        }
        // (a quien va montado, en un caballo o en lo que sea, no se le tira encima)
        // (montado en un caballo, una araña o lo que sea, no se lanza: saldría disparado con montura y todo)
        if (now >= st.pounceCooldownUntil && !mob.isPassenger() && !target.isPassenger() && !Duel.playerInTangle(target) && gap >= 2.2 && gap <= 5.5 && mob.onGround() && --st.pounceRoll <= 0) {
            st.pounceRoll = 10;
            if (mob.getSensing().hasLineOfSight(target) && mob.getRandom().nextDouble() < Tactics.pounceChance(mob, target, now)) {
                startPounce(target, st, now);
            }
        }
    }

    private void startPounce(LivingEntity target, Duel.State st, int now) {
        double dx = target.getX() - mob.getX();
        double dz = target.getZ() - mob.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        if (horizontal < 1.0E-3) {
            return;
        }
        double speed = Math.min(0.95, 0.35 + horizontal * 0.13);
        mob.setDeltaMovement(dx / horizontal * speed, 0.45, dz / horizontal * speed);
        mob.hurtMarked = true;
        mob.getNavigation().stop();
        st.mode = Duel.POUNCE;
        st.pounceStart = now;
        st.pounceUntil = now + 25;
        st.pounceHit = false;
        st.pounceCooldownUntil = now + 120 + mob.getRandom().nextInt(100);
        mob.swing(InteractionHand.MAIN_HAND);
        mob.level().playSound(null, mob.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 0.7f, 0.8f);
    }

    private void pounceTick(LivingEntity target, Duel.State st, int now) {
        int elapsed = now - st.pounceStart;
        if (!st.pounceHit && elapsed >= 3 && gap(target) < POUNCE_GAP) {
            st.pounceHit = true;
            // (el zarpazo, al caerte encima)
            mob.swing(InteractionHand.MAIN_HAND);
            float damage = (float) mob.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.9f;
            if (target.hurt(mob.damageSources().mobAttack(mob), damage)) {
                target.knockback(0.5f * Config.KNOCKBACK_SCALE.get().floatValue(), mob.getX() - target.getX(), mob.getZ() - target.getZ());
                target.hurtMarked = true;
                mob.level().playSound(null, target.blockPosition(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.HOSTILE, 0.9f, 0.8f);
                Duel.noteMobHit(mob, target, now);
            }
            // Rebota un poco contra él
            mob.setDeltaMovement(mob.getDeltaMovement().scale(0.3));
        }
        if (elapsed >= 25 || (elapsed >= 6 && mob.onGround())) {
            st.mode = Duel.IDLE;
            st.attackCooldown = 15;
            st.role = -1;
        }
    }

    private void dodge(LivingEntity target, Duel.State st, int now) {
        // (montado no esquiva de un salto: la montura se mueve sola)
        if (mob.isPassenger()) {
            return;
        }
        Duel.STATS[1] += 0;
        Vec3 away = new Vec3(mob.getX() - target.getX(), 0.0, mob.getZ() - target.getZ());
        away = away.lengthSqr() > 1.0E-4 ? away.normalize() : new Vec3(0.0, 0.0, 1.0);
        double sign = mob.getRandom().nextBoolean() ? 1.0 : -1.0;
        Vec3 side = new Vec3(-away.z * sign, 0.0, away.x * sign);
        // Paso lateral hacia atrás en diagonal (a veces, solo hacia atrás)
        Vec3 direction = mob.getRandom().nextFloat() < 0.25f ? away : side.scale(0.85).add(away.scale(0.45)).normalize();
        mob.setDeltaMovement(direction.x * 0.65, 0.2, direction.z * 0.65);
        mob.hurtMarked = true;
        mob.getNavigation().stop();
        st.mode = Duel.DODGE;
        st.iframesUntil = now + 8;
        st.dodgeUntil = now + 11;
        st.dodgeCooldown = 70;
        Duel.pose(mob, direction == away ? DuelFxPayload.DODGE_BACK : sign > 0 ? DuelFxPayload.DODGE_LEFT : DuelFxPayload.DODGE_RIGHT, 11);
        mob.level().playSound(null, mob.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 0.5f, 1.5f);
    }

    private void guard(Duel.State st, int now) {
        Duel.STATS[2]++;
        mob.getNavigation().stop();
        st.mode = Duel.GUARD;
        st.guardStart = now;
        st.guardUntil = now + 14;
        st.guardCooldown = 45;
        Duel.pose(mob, DuelFxPayload.GUARD, 14);
    }

    // ---- Golpes y combos

    private static int scaled(Duel.State st, int ticks) {
        return Math.max(1, Math.round(ticks * st.timeScale));
    }

    private void startCombo(Duel.State st, int now) {
        Strike.Kind kind = Duel.hasSword(mob) ? Strike.Kind.SWORD : Strike.Kind.FIST;
        int[] combos = Strike.combosOf(kind, Strike.Style.DEFAULT, false);
        if (combos.length == 0) {
            return;
        }
        st.combo = combos[mob.getRandom().nextInt(combos.length)];
        st.step = 0;
        st.counter = false;
        // Cada zombi golpea a su ritmo: los rápidos, rápido; los pesados, lento (también la animación)
        st.timeScale = Duel.timeScale(Duel.attackTrait(mob));
        // Contra un jugador, primero el destello del parry y luego el combo (Parry.announce)
        int wait = com.comfyghoster.comfyscombat.Parry.announce(mob, mob.getTarget(), scaled(st, Strike.of(st.combo, 0).impactTick(0)));
        if (wait > 0) {
            st.windupUntil = now + wait;
        } else {
            beginStep(st, now);
        }
    }

    private void beginStep(Duel.State st, int now) {
        Strike strike = Strike.of(st.combo, st.step);
        if (strike == null) {
            st.mode = Duel.IDLE;
            return;
        }
        Duel.STATS[0]++;
        st.mode = Duel.STRIKE;
        st.stepStart = now;
        st.nextImpact = 0;
        st.stepConnected = false;
        st.impactDue = now + scaled(st, strike.impactTick(0));
        mob.getNavigation().stop();
        mob.swing(InteractionHand.MAIN_HAND);
        Duel.pose(mob, strike.ordinal(), scaled(st, strike.length), Math.round(100.0f / st.timeScale));
        // Los golpes siguientes del combo avisan solo si son lentos (en los rápidos no da tiempo a reaccionar); el primero ya ha avisado
        if (st.step > 0) {
            com.comfyghoster.comfyscombat.Parry.cue(mob, mob.getTarget(), scaled(st, strike.impactTick(0)));
        }
    }

    private void strikeTick(LivingEntity target, Duel.State st, int now) {
        Strike strike = Strike.of(st.combo, st.step);
        if (strike == null) {
            st.mode = Duel.IDLE;
            return;
        }
        int elapsed = now - st.stepStart;
        mob.getNavigation().stop();
        if (st.nextImpact < strike.impactCount() && elapsed >= scaled(st, strike.impactTick(st.nextImpact))) {
            impact(target, st, strike, now);
            st.nextImpact++;
            if (st.mode != Duel.STRIKE) {
                return;
            }
            if (st.nextImpact < strike.impactCount()) {
                st.impactDue = st.stepStart + scaled(st, strike.impactTick(st.nextImpact));
            }
        }
        if (elapsed >= scaled(st, strike.length)) {
            // El combo sigue mientras los golpes aciertan; si uno falla (o es el último), se acaba
            if (st.stepConnected && !Strike.isLast(st.combo, st.step)) {
                st.step++;
                beginStep(st, now);
            } else {
                st.mode = Duel.IDLE;
                st.attackCooldown = Math.round((25 + mob.getRandom().nextInt(40)) * st.timeScale);
            }
        }
    }

    private void impact(LivingEntity target, Duel.State st, Strike strike, int now) {
        if (gap(target) > reach() + IMPACT_MARGIN) {
            return;
        }
        // CHOQUE si los dos golpean a la vez (espada contra espada), o a veces contra la guardia del jugador
        if (target instanceof ServerPlayer player && Duel.hasSword(mob) && Duel.hasSword(player)) {
            int window = Config.CLASH_WINDOW_TICKS.get();
            int in = ServerFists.nextImpactIn(player);
            double chance = Config.SWORD_CLASH_CHANCE.get();
            if ((in >= 0 && in <= window && mob.getRandom().nextDouble() < chance)
                    || (ServerFists.isGuarding(player) && !com.comfyghoster.comfyscombat.LowBlows.passesUnder(player, mob)
                            && mob.getRandom().nextDouble() < Config.GUARD_CLASH_CHANCE.get())) {
                Duel.clash(mob, player);
                return;
            }
        }
        float multiplier = switch (strike.power) {
            case NORMAL -> 0.7f;
            case FINISHER -> 1.0f;
            case KICK -> 0.9f;
            case HEAVY -> 1.2f;
            case FLURRY -> 0.4f;
            default -> 0.8f;
        };
        // (los pesados pegan más fuerte; los rápidos, algo menos)
        float weight = st.timeScale > 1.2f ? 1.3f : st.timeScale < 0.9f ? 0.85f : 1.0f;
        float damage = (float) mob.getAttributeValue(Attributes.ATTACK_DAMAGE) * multiplier * weight;
        if (target.hurt(mob.damageSources().mobAttack(mob), damage)) {
            st.stepConnected = true;
            target.knockback(strike.knockback * 0.5f * Config.KNOCKBACK_SCALE.get().floatValue(), mob.getX() - target.getX(), mob.getZ() - target.getZ());
            target.hurtMarked = true;
            mob.level().playSound(null, target.blockPosition(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.HOSTILE, 0.9f, 0.9f);
            Duel.noteMobHit(mob, target, now);
        }
    }
}
