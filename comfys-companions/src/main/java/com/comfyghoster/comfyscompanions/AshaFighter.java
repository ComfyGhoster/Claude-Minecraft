package com.comfyghoster.comfyscompanions;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

// Asha pelea y se mueve como el jugador con Comfy's Combat y Comfy's Movements (ver FightLinks). Todo en el servidor; lo que se ve (las
// animaciones del jugador, las estelas, la pausa de impacto) lo ponen esos mods en los clientes:
// - pelea con los mismos combos que tú (a mano, del estilo normal o del ágil con patadas; con espada, los de espada), uno tras otro mientras
//   acierta (si falla, el combo se corta, como el tuyo), con empujones, aturdimiento y pausa de impacto
// - golpes especiales: la patada voladora o la barrida deslizándose (a mano) y la estocada del salto o el barrido con dash (con espada) para
//   entrar desde media distancia; rodeada, el barrido giratorio; cayendo encima de un enemigo, el martillazo con su voltereta al rebotar
// - se cubre a veces cuando tiene a un enemigo encima entre combo y combo (lo de delante le hace mucho menos daño)
// - esquiva (a un lado o hacia atrás) algunos golpes, las flechas que le vienen y a los creepers a punto de explotar
// - dash para acercarse a un enemigo lejano o alcanzarte si se queda atrás; y a veces se desliza cuando corres
// - los saltos, las caídas desde alto y los aterrizajes con las animaciones de Movements
// Sin esos mods (o con sus opciones apagadas), CompanionEntity sigue con su golpe de siempre
final class AshaFighter {
    // Entre combo y combo, un respiro (ticks)
    private static final int RECOVERY_MIN = 8;
    private static final int RECOVERY_EXTRA = 9;
    private static final int SPECIAL_COOLDOWN = 70;
    private static final int DASH_COOLDOWN = 60;
    private static final int DODGE_COOLDOWN = 40;
    private static final int GUARD_COOLDOWN = 50;
    private static final int SLIDE_COOLDOWN = 160;
    private static final int SLIDE_TICKS = 12;
    private static final double DASH_SPEED = 1.15;
    private static final double DODGE_SPEED = 0.8;
    // Los golpes de un combo pegan algo menos que su golpe de siempre: son muchos más (y aturden)
    private static final float COMBO_DAMAGE = 0.75f;
    // Lo que le hace a Asha un golpe de frente estando cubierta
    private static final float GUARD_DAMAGE = 0.3f;

    private final CompanionEntity asha;

    // El golpe en curso (número de golpe de Combat; -1 = ninguno), su combo (-1 = suelto) y cuál dentro del combo
    private int strike = -1;
    private int combo = -1;
    private int step;
    // Cuándo empezó (se retrasa con cada pausa de impacto, como el del jugador) y qué impacto toca
    private int strikeStart;
    private int nextImpact;
    private boolean connected;
    @Nullable
    private LivingEntity target;
    private int lastCombo = -1;
    // Desde cuándo puede empezar otro combo, y cuándo puede usar cada cosa
    private int readyAt;
    private int specialReadyAt;
    private int dashReadyAt;
    private int dodgeReadyAt;
    private int guardReadyAt;
    private int slideReadyAt;
    private int guardUntil = -1;
    private int slideEndAt = -1;
    // El golpe en curso es el martillazo (al acertar, rebota con un mortal hacia atrás)
    private boolean airSmash;
    // Los números de los golpes especiales (se piden una vez a Combat)
    private int spinSweep = -2;

    // Saltos y caídas
    private boolean wasOnGround = true;
    private float lastFall;
    private boolean fallingShown;
    private boolean leftFoot;
    private boolean lastFlip;
    // Mientras dura un dash o un esquive, sus impulsos no se toman por saltos
    private int moveLockUntil;

    AshaFighter(CompanionEntity asha) {
        this.asha = asha;
    }

    private int now() {
        return asha.tickCount;
    }

    private RandomSource random() {
        return asha.getRandom();
    }

    boolean striking() {
        return strike >= 0;
    }

    // (para la herramienta de pruebas: un golpe especial ya)
    boolean devSpecial(String name, @Nullable LivingEntity on) {
        specialReadyAt = 0;
        readyAt = 0;
        strike = -1;
        return startSpecial(name, on);
    }

    // (para la herramienta de pruebas)
    String debugState() {
        return "golpe=" + strike + " combo=" + combo + " paso=" + step + " guardia=" + guarding() + " suelo=" + asha.onGround();
    }

    boolean guarding() {
        return now() < guardUntil;
    }

    // ---------------------------------------------------------------- golpes

    // Llega el momento de pegar a "target" (lo tiene al alcance): empieza un combo. false si no pelea como el jugador (sin Combat, la opción
    // apagada o con un arco en la mano): entonces CompanionEntity da su golpe de siempre
    boolean startMelee(LivingEntity target) {
        if (!FightLinks.combat()) {
            return false;
        }
        int kind = FightLinks.kindOf(asha.getMainHandItem());
        if (kind == 0) {
            return false;
        }
        if (striking() || now() < readyAt) {
            return true;
        }
        boolean sword = kind == 2;
        // Rodeada (3 o más pegados): un barrido que los alcanza a todos
        if (now() >= specialReadyAt && enemiesAround(3.0).size() >= 3 && random().nextFloat() < 0.5f
                && startSpecial(sword ? "DASH_SLASH" : "SPIN_SWEEP", target)) {
            return true;
        }
        boolean agile = !sword && random().nextFloat() < 0.4f;
        int picked = FightLinks.pickCombo(sword, agile, lastCombo, random());
        int first = picked < 0 ? -1 : FightLinks.strikeOf(picked, 0);
        if (first < 0) {
            return false;
        }
        lastCombo = picked;
        startStrike(first, picked, 0, target);
        return true;
    }

    private void startStrike(int id, int comboId, int stepIndex, @Nullable LivingEntity on) {
        endGuard(false);
        strike = id;
        combo = comboId;
        step = stepIndex;
        target = on;
        strikeStart = now();
        nextImpact = 0;
        connected = false;
        face(on);
        FightLinks.play(asha, id, comboId, stepIndex);
        // Mientras dura, el golpe de siempre espera
        asha.fighterCooldown(FightLinks.length(id) + 2);
        // Un pasito hacia el enemigo con cada golpe, como el jugador
        if (on != null && asha.onGround() && comboId >= 0 && asha.distanceTo(on) > 1.6) {
            push(towards(on), 0.18, 0.0);
        }
    }

    // Un golpe especial suelto por su nombre en Combat (con su impulso). false si no existe
    private boolean startSpecial(String name, @Nullable LivingEntity on) {
        int id = FightLinks.strikeByName(name);
        if (id < 0) {
            return false;
        }
        Vec3 dir = on != null ? towards(on) : forward();
        startStrike(id, -1, 0, on);
        specialReadyAt = now() + SPECIAL_COOLDOWN;
        airSmash = false;
        switch (name) {
            // La patada voladora y la estocada del salto: un salto hacia el enemigo
            case "DROPKICK" -> push(dir, 0.85, 0.32);
            case "JUMP_STAB" -> push(dir, 0.75, 0.5);
            // El barrido con dash y la barrida deslizándose: lanzada por el suelo
            case "DASH_SLASH" -> push(dir, 1.1, 0.0);
            case "SLIDE_KICK" -> push(dir, 0.8, 0.0);
            // El martillazo: hacia abajo, de golpe
            case "AIR_SMASH", "AIR_STOMP" -> {
                airSmash = true;
                Vec3 motion = asha.getDeltaMovement();
                asha.setDeltaMovement(motion.x * 0.5, Math.min(motion.y, -0.6), motion.z * 0.5);
                asha.hurtMarked = true;
            }
            default -> {
            }
        }
        return true;
    }

    private void tickStrike() {
        int count = FightLinks.impactCount(strike);
        while (strike >= 0 && nextImpact < count && now() - strikeStart >= FightLinks.impactTick(strike, nextImpact)) {
            impact(nextImpact);
            nextImpact++;
        }
        if (strike < 0) {
            return;
        }
        face(target);
        int elapsed = now() - strikeStart;
        int length = FightLinks.length(strike);
        boolean last = combo < 0 || step >= FightLinks.comboLength(combo) - 1;
        // El siguiente golpe del combo, cuando este casi ha acabado (si acertó y el enemigo sigue al alcance; si falló, se corta)
        if (!last && nextImpact >= count && elapsed >= Math.max(FightLinks.chainTick(strike), length - 4)) {
            if (connected && target != null && target.isAlive() && inReach(target, FightLinks.reach(strike) + 1.2)) {
                int next = FightLinks.strikeOf(combo, step + 1);
                if (next >= 0) {
                    startStrike(next, combo, step + 1, target);
                    return;
                }
            }
            finish();
            return;
        }
        if (elapsed >= length) {
            finish();
        }
    }

    // El impacto "index" del golpe en curso: a su enemigo si está al alcance y delante; los golpes amplios, además a los enemigos de
    // alrededor (el barrido giratorio, en redondo)
    private void impact(int index) {
        double reach = FightLinks.reach(strike) + 0.6;
        boolean wide = FightLinks.isWide(strike);
        boolean round = strike == spinSweepId();
        List<LivingEntity> victims = new ArrayList<>();
        if (target != null && target.isAlive() && inReach(target, airSmash ? reach + 1.0 : reach)
                && (airSmash || inFront(target, wide ? 100.0 : 70.0))) {
            victims.add(target);
        }
        if (wide || round) {
            for (LivingEntity enemy : enemiesAround(reach)) {
                if (!victims.contains(enemy) && (round || inFront(enemy, 100.0))) {
                    victims.add(enemy);
                }
            }
        }
        int pause = -1;
        float scale = FightLinks.damageScale(strike) * COMBO_DAMAGE;
        for (LivingEntity victim : victims) {
            int result = FightLinks.hit(asha, victim, strike, index, asha.fighterDamage(victim) * scale);
            if (result >= 0) {
                asha.fighterAfterHit(victim);
                pause = Math.max(pause, result);
            }
        }
        if (pause < 0) {
            FightLinks.whiff(asha);
            return;
        }
        connected = true;
        // La pausa de impacto también retrasa lo que le queda del golpe (como al jugador)
        strikeStart += pause;
        asha.fighterCooldown(FightLinks.length(strike) - (now() - strikeStart) + 2);
        if (airSmash) {
            bounceFlip(victims.get(0));
        }
    }

    private int spinSweepId() {
        if (spinSweep == -2) {
            spinSweep = FightLinks.strikeByName("SPIN_SWEEP");
        }
        return spinSweep;
    }

    // Tras el martillazo: rebota hacia atrás con un mortal (como el jugador)
    private void bounceFlip(LivingEntity from) {
        Vec3 away = new Vec3(asha.getX() - from.getX(), 0.0, asha.getZ() - from.getZ());
        away = away.lengthSqr() < 1.0E-4 ? forward().scale(-1.0) : away.normalize();
        asha.setDeltaMovement(away.x * 0.2, 0.55, away.z * 0.2);
        asha.hurtMarked = true;
        asha.resetFallDistance();
        airSmash = false;
        if (FightLinks.moves()) {
            FightLinks.move(asha, "WALL_BACKFLIP");
            moveLockUntil = now() + 12;
        }
    }

    private void finish() {
        boolean wasSpecial = combo < 0;
        strike = -1;
        combo = -1;
        airSmash = false;
        int recovery = RECOVERY_MIN + random().nextInt(RECOVERY_EXTRA) + (wasSpecial ? 6 : 0);
        readyAt = now() + recovery;
        asha.fighterCooldown(recovery);
    }

    // Cortar lo que esté haciendo (al comer, irse, guardar...)
    void cancel() {
        if (striking() || guarding()) {
            FightLinks.stop(asha);
        }
        strike = -1;
        combo = -1;
        airSmash = false;
        guardUntil = -1;
    }

    // Cada tick, mientras persigue a un enemigo (AttackGoal): los golpes para entrar desde media distancia y el dash para acercarse
    void approach(LivingEntity enemy, double distance, boolean sight) {
        if (striking() || !asha.onGround() || now() < moveLockUntil || now() % 5 != 0 || !sight) {
            return;
        }
        if (FightLinks.combat() && now() >= specialReadyAt && now() >= readyAt && distance > 3.2 && distance < 6.0
                && random().nextFloat() < 0.35f) {
            int kind = FightLinks.kindOf(asha.getMainHandItem());
            if (kind == 2 && startSpecial(random().nextBoolean() ? "JUMP_STAB" : "DASH_SLASH", enemy)) {
                return;
            }
            if (kind == 1 && startSpecial(random().nextFloat() < 0.6f ? "DROPKICK" : "SLIDE_KICK", enemy)) {
                return;
            }
        }
        if (FightLinks.moves() && now() >= dashReadyAt && distance > 6.5 && distance < 16.0 && random().nextFloat() < 0.3f) {
            dash(towards(enemy));
        }
    }

    // ---------------------------------------------------------------- guardia y esquives

    // Daño que le llega: cubierta, lo que viene de frente (golpes y flechas) le hace mucho menos
    float reduceIncoming(DamageSource source, float amount) {
        if (!guarding() || source.is(DamageTypeTags.BYPASSES_SHIELD)) {
            return amount;
        }
        Entity from = source.getDirectEntity() != null ? source.getDirectEntity() : source.getEntity();
        if (from == null || !inFront(from, 75.0)) {
            return amount;
        }
        asha.level().playSound(null, asha.getX(), asha.getY(), asha.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.NEUTRAL, 0.8f,
                0.9f + random().nextFloat() * 0.2f);
        return amount * GUARD_DAMAGE;
    }

    // Le han hecho daño: a veces esquiva el siguiente (a un lado o hacia atrás)
    void onHurt(DamageSource source) {
        if (!FightLinks.moves() || striking() || now() < dodgeReadyAt || !asha.onGround()) {
            return;
        }
        if (source.getEntity() instanceof LivingEntity attacker && asha.distanceTo(attacker) < 4.0 && random().nextFloat() < 0.35f) {
            dodgeFrom(attacker.position());
        }
    }

    // Esquiva lo que viene de "from": a un costado (al azar) o, a veces, hacia atrás
    private void dodgeFrom(Vec3 from) {
        Vec3 toward = new Vec3(from.x - asha.getX(), 0.0, from.z - asha.getZ());
        if (toward.lengthSqr() < 1.0E-4) {
            toward = forward();
        }
        toward = toward.normalize();
        endGuard(true);
        String move;
        Vec3 dir;
        if (random().nextFloat() < 0.3f) {
            move = "DODGE_BACK";
            dir = toward.scale(-1.0);
        } else {
            boolean left = random().nextBoolean();
            // (la izquierda de quien mira hacia "toward")
            Vec3 side = left ? new Vec3(toward.z, 0.0, -toward.x) : new Vec3(-toward.z, 0.0, toward.x);
            move = left ? "DODGE_LEFT" : "DODGE_RIGHT";
            dir = side;
        }
        face(from);
        push(dir, DODGE_SPEED, 0.12);
        FightLinks.move(asha, move);
        dodgeReadyAt = now() + DODGE_COOLDOWN;
        moveLockUntil = now() + 10;
    }

    private void dash(Vec3 dir) {
        endGuard(true);
        push(dir, DASH_SPEED, 0.05);
        FightLinks.move(asha, "DASH_FORWARD");
        dashReadyAt = now() + DASH_COOLDOWN;
        moveLockUntil = now() + 10;
    }

    private void endGuard(boolean showStop) {
        if (guarding() && showStop) {
            FightLinks.stop(asha);
        }
        guardUntil = -1;
    }

    // ---------------------------------------------------------------- cada tick

    void tick() {
        if (!asha.isAlive()) {
            return;
        }
        boolean combat = FightLinks.combat();
        boolean moves = FightLinks.moves();
        if (moves) {
            tickJumps();
        }
        if (striking()) {
            if (!combat) {
                cancel();
            } else {
                tickStrike();
            }
            return;
        }
        if (guardUntil >= 0 && now() >= guardUntil) {
            guardUntil = -1;
        }
        if (asha.fighterBusy()) {
            return;
        }
        LivingEntity enemy = asha.getTarget();
        if (combat) {
            tryAirSmash();
            tryGuard(enemy);
        }
        if (moves) {
            tryEvade();
            tryFollowMoves(enemy);
        }
    }

    // Cayendo encima de un enemigo (a mano, desde 3+ bloques): el martillazo
    private void tryAirSmash() {
        if (asha.onGround() || asha.isInWater() || asha.fallDistance < 3.0f || asha.getDeltaMovement().y >= 0.0 || now() < readyAt) {
            return;
        }
        if (FightLinks.kindOf(asha.getMainHandItem()) != 1) {
            return;
        }
        for (LivingEntity enemy : enemiesAround(3.5)) {
            double below = asha.getY() - (enemy.getY() + enemy.getBbHeight());
            double flat = Math.hypot(enemy.getX() - asha.getX(), enemy.getZ() - asha.getZ());
            if (below > -0.5 && below < 4.0 && flat < 2.0) {
                startSpecial(random().nextFloat() < 0.4f ? "AIR_STOMP" : "AIR_SMASH", enemy);
                return;
            }
        }
    }

    // Entre combo y combo, con su enemigo encima: a veces se cubre un momento
    private void tryGuard(@Nullable LivingEntity enemy) {
        if (enemy == null || guarding() || now() < guardReadyAt || now() >= readyAt || now() % 5 != 0 || !asha.onGround()
                || asha.distanceTo(enemy) > 3.0 || FightLinks.kindOf(asha.getMainHandItem()) == 0) {
            return;
        }
        if (random().nextFloat() < 0.3f) {
            int ticks = 10 + random().nextInt(12);
            guardUntil = now() + ticks;
            guardReadyAt = now() + GUARD_COOLDOWN;
            // (mientras se cubre, no ataca)
            readyAt = Math.max(readyAt, guardUntil);
            asha.fighterCooldown(ticks);
            FightLinks.guard(asha, ticks);
        }
    }

    // Esquiva las flechas que le vienen y se aparta de los creepers a punto de explotar
    private void tryEvade() {
        if (now() < dodgeReadyAt || now() % 2 != 0 || !asha.onGround()) {
            return;
        }
        for (Projectile shot : asha.level().getEntitiesOfClass(Projectile.class, asha.getBoundingBox().inflate(7.0),
                p -> p instanceof AbstractArrow arrow && !arrow.onGround() && p.getOwner() != asha && !(p.getOwner() instanceof ServerPlayer))) {
            Vec3 velocity = shot.getDeltaMovement();
            Vec3 toAsha = asha.position().add(0.0, asha.getBbHeight() * 0.5, 0.0).subtract(shot.position());
            if (velocity.lengthSqr() > 0.04 && toAsha.lengthSqr() > 1.0E-4 && velocity.normalize().dot(toAsha.normalize()) > 0.9
                    && random().nextFloat() < 0.6f) {
                dodgeFrom(shot.position());
                return;
            }
        }
        for (Creeper creeper : asha.level().getEntitiesOfClass(Creeper.class, asha.getBoundingBox().inflate(3.5))) {
            if (creeper.getSwellDir() > 0 && creeper.getSwelling(1.0f) > 0.3f) {
                Vec3 away = new Vec3(asha.getX() - creeper.getX(), 0.0, asha.getZ() - creeper.getZ());
                if (now() >= dashReadyAt && away.lengthSqr() > 1.0E-4) {
                    dash(away.normalize());
                } else {
                    dodgeFrom(creeper.position());
                }
                return;
            }
        }
    }

    // Siguiéndote: dash si se queda atrás y, cuando corres, a veces se desliza
    private void tryFollowMoves(@Nullable LivingEntity enemy) {
        if (slideEndAt >= 0 && now() >= slideEndAt) {
            slideEndAt = -1;
            FightLinks.move(asha, "SLIDE_END");
        }
        ServerPlayer owner = asha.getOwner();
        if (enemy != null || owner == null || owner.level() != asha.level() || !asha.onGround() || now() < moveLockUntil
                || slideEndAt >= 0) {
            return;
        }
        double distance = asha.distanceTo(owner);
        if (now() >= dashReadyAt && distance > 12.0 && distance < 40.0 && asha.getNavigation().isInProgress() && now() % 10 == 0) {
            Vec3 flat = new Vec3(owner.getX() - asha.getX(), 0.0, owner.getZ() - asha.getZ());
            if (flat.lengthSqr() > 1.0E-4) {
                dash(flat.normalize());
                return;
            }
        }
        Vec3 motion = asha.getDeltaMovement();
        double speed = Math.hypot(motion.x, motion.z);
        if (owner.isSprinting() && speed > 0.18 && now() >= slideReadyAt && distance < 10.0 && random().nextInt(120) == 0) {
            push(new Vec3(motion.x, 0.0, motion.z).normalize(), 0.65, 0.0);
            FightLinks.move(asha, "SLIDE");
            slideEndAt = now() + SLIDE_TICKS;
            slideReadyAt = now() + SLIDE_COOLDOWN;
            moveLockUntil = now() + SLIDE_TICKS;
        }
    }

    // Saltos (parada, andando o corriendo, con un pie delante que se alterna, o a veces una voltereta), la caída desde alto y el aterrizaje
    private void tickJumps() {
        boolean onGround = asha.onGround();
        Vec3 motion = asha.getDeltaMovement();
        boolean water = asha.isInWater();
        if (wasOnGround && !onGround && motion.y > 0.2 && !water && now() >= moveLockUntil && !striking()) {
            double speedSqr = motion.x * motion.x + motion.z * motion.z;
            String move;
            int roll = random().nextInt(5);
            if (!lastFlip && random().nextFloat() < 0.15f) {
                move = "JUMP_FLIP";
            } else if (roll >= 2) {
                // (los otros saltos de Movements: tipo Mario, en estrella y de celebración)
                move = new String[] { "JUMP_MARIO", "JUMP_STAR", "JUMP_CHEER" }[roll - 2];
            } else {
                leftFoot = !leftFoot;
                String base = speedSqr > 0.04 ? "JUMP_RUN" : speedSqr < 0.0025 ? "JUMP_STAND" : "JUMP_WALK";
                move = leftFoot ? base + "_MIRROR" : base;
            }
            lastFlip = move.equals("JUMP_FLIP");
            FightLinks.move(asha, move);
        }
        if (!onGround && !water) {
            lastFall = asha.fallDistance;
            if (!fallingShown && motion.y < -0.3 && lastFall >= 4.0f && !striking() && now() >= moveLockUntil) {
                fallingShown = true;
                FightLinks.move(asha, "FALLING");
            }
        }
        if (water) {
            fallingShown = false;
            lastFall = 0.0f;
        }
        if (onGround && !wasOnGround) {
            float fall = lastFall;
            lastFall = 0.0f;
            fallingShown = false;
            if (!striking() && fall >= 3.0f) {
                FightLinks.move(asha, fall >= 10.0f ? "HARD_LANDING" : fall >= 6.0f ? "LAND_HEAVY" : "LAND_SOFT");
            }
        }
        wasOnGround = onGround;
    }

    // ---------------------------------------------------------------- ayudas

    private List<LivingEntity> enemiesAround(double radius) {
        List<LivingEntity> list = new ArrayList<>();
        for (Mob mob : asha.level().getEntitiesOfClass(Mob.class, asha.getBoundingBox().inflate(radius, 1.5, radius),
                e -> e instanceof Enemy && e.isAlive() && e != asha)) {
            if (asha.canAttack(mob) && asha.distanceTo(mob) - mob.getBbWidth() * 0.5 <= radius) {
                list.add(mob);
            }
        }
        LivingEntity enemy = asha.getTarget();
        if (enemy != null && enemy.isAlive() && !list.contains(enemy) && asha.distanceTo(enemy) - enemy.getBbWidth() * 0.5 <= radius) {
            list.add(enemy);
        }
        return list;
    }

    private boolean inReach(LivingEntity other, double reach) {
        double gap = asha.distanceTo(other) - other.getBbWidth() * 0.5 - asha.getBbWidth() * 0.5;
        return gap <= reach && Math.abs(other.getY() - asha.getY()) < 2.5;
    }

    private boolean inFront(Entity other, double maxDegrees) {
        Vec3 to = new Vec3(other.getX() - asha.getX(), 0.0, other.getZ() - asha.getZ());
        if (to.lengthSqr() < 0.25) {
            return true;
        }
        double dot = forward().dot(to.normalize());
        return dot >= Math.cos(Math.toRadians(maxDegrees));
    }

    private Vec3 forward() {
        float yaw = asha.getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
    }

    private Vec3 towards(Entity other) {
        Vec3 to = new Vec3(other.getX() - asha.getX(), 0.0, other.getZ() - asha.getZ());
        return to.lengthSqr() < 1.0E-4 ? forward() : to.normalize();
    }

    // Se gira del todo hacia "other" (cuerpo, cabeza y mirada): los golpes salen hacia donde mira
    private void face(@Nullable LivingEntity other) {
        if (other != null) {
            face(other.position());
        }
    }

    private void face(Vec3 point) {
        double dx = point.x - asha.getX();
        double dz = point.z - asha.getZ();
        if (dx * dx + dz * dz < 1.0E-4) {
            return;
        }
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0f;
        asha.setYRot(yaw);
        asha.setYHeadRot(yaw);
        asha.setYBodyRot(yaw);
    }

    private void push(Vec3 dir, double speed, double up) {
        Vec3 motion = asha.getDeltaMovement();
        asha.setDeltaMovement(dir.x * speed, Math.max(motion.y, up), dir.z * speed);
        asha.hurtMarked = true;
    }
}
