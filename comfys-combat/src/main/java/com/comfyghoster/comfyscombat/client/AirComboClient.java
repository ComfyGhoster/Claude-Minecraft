package com.comfyghoster.comfyscombat.client;

import static com.comfyghoster.comfyscombat.client.ComboPicker.*;
import static com.comfyghoster.comfyscombat.client.FistController.*;

import com.comfyghoster.comfyscombat.Combo;
import com.comfyghoster.comfyscombat.Config;
import com.comfyghoster.comfyscombat.Strike;
import com.comfyghoster.comfyscombat.Styles;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

// LOS COMBOS AÉREOS, en tu ordenador: el remate según la mirada (finisher), el salto hasta el enemigo lanzado y quedarse flotando mientras se
// le golpea. Lo que le pasa al enemigo lo decide el servidor (AirCombo)
final class AirComboClient {
    // Hasta dónde se salta a por un enemigo lanzado, y a qué distancia ya se le puede golpear
    private static final double LEAP_RANGE = 9.0;
    private static final double CLOSE = 1.3;
    // Al que se acaba de mandar arriba, y hasta cuándo se puede ir a por él
    private static int launched = -1;
    private static long launchedUntil;
    // Saltando hacia él
    private static int leapTo = -1;
    private static long leapUntil;
    private static long floatUntil;
    private static long dashUntil;
    // El último enemigo al que se apuntó, y cuándo
    private static int lastAim = -1;
    private static long lastAimAt = Long.MIN_VALUE / 2;

    private AirComboClient() {
    }

    // ---- El remate variable: el último golpe del combo es el de la dirección en la que se mira. -1 = el suyo de siempre
    static int finisher(LocalPlayer player, int comboId, int next) {
        Combo current = Combo.byId(comboId);
        int direction = lookDirection(player);
        if (current == null || !Config.AIR_COMBOS.get() || direction == 0 || boxing || next < 1 || !current.isLast(next) || current.isWater()
                || current.keepsGuard() || current.look() == direction) {
            return -1;
        }
        if (current.isSkyfight() && direction < 0) {
            return Combo.spike(currentKind(player), Styles.local()).id;
        }
        if (direction > 0 && com.comfyghoster.comfyscombat.Weapons.of(player.getMainHandItem()) == com.comfyghoster.comfyscombat.Weapons.Weapon.MACE) {
            return Combo.MACE_FINISH_UP.id;
        }
        return Combo.directional(currentKind(player), Styles.local(), direction).id;
    }

    // ---- ¿Este clic es para pelear en el aire?
    static boolean wants(LocalPlayer player) {
        return inSkyfight() || leapTo >= 0 || target(player) != null;
    }

    private static boolean inSkyfight() {
        return state == State.STRIKING && Combo.byId(combo) != null && Combo.byId(combo).isSkyfight();
    }

    // Dando ahora mismo el golpe que lanza (el del combo del mazo hacia arriba no: ese sigue con el bumerán)
    private static boolean sendingUp() {
        Combo current = state == State.STRIKING ? Combo.byId(combo) : null;
        return current != null && current.sendsUp(step) && current.isLast(step) && ticks < launchedUntil;
    }

    private static boolean free(LocalPlayer player) {
        return Config.AIR_COMBOS.get() && !player.isInWater() && !player.onClimbable() && !player.getAbilities().flying && !evading
                && state != State.GUARDING && state != State.SPECIAL && !MovementsCompat.isBusyInAir();
    }

    // El enemigo del aire al que se puede ir: el recién lanzado o, si ya se está en el aire, el que esté delante, alto y a mano
    private static LivingEntity target(LocalPlayer player) {
        if (!free(player)) {
            return null;
        }
        if (ticks < launchedUntil && player.level().getEntity(launched) instanceof LivingEntity enemy && airborne(enemy)
                && enemy.distanceTo(player) < LEAP_RANGE) {
            return enemy;
        }
        // Clic adelantado, en pleno golpe que lo lanza: se recuerda y se salta en cuanto acabe
        if (sendingUp() && player.level().getEntity(launched) instanceof LivingEntity enemy && enemy.isAlive()) {
            return enemy;
        }
        // (mirando abajo, no: eso es la estocada en picado)
        if (player.onGround() || lookDirection(player) < 0) {
            return null;
        }
        LivingEntity ahead = StrikeSteps.strikeTarget(player);
        return ahead != null && airborne(ahead) && Math.abs(ahead.getY() - player.getY()) < 2.0 ? ahead : null;
    }

    // En el aire de verdad: con hueco debajo (no el saltito de un empujón)
    private static boolean airborne(LivingEntity enemy) {
        return enemy.isAlive() && !enemy.onGround() && !enemy.isInWater()
                && enemy.level().noCollision(enemy, enemy.getBoundingBox().move(0.0, -0.9, 0.0));
    }

    // Un clic con wants() = true
    static void click(LocalPlayer player) {
        if (inSkyfight()) {
            if (comboBroken || Strike.isLast(combo, step)) {
                return;
            }
            if (ticks - stepStartedAt >= chainOf(Strike.of(combo, step))) {
                advance(player);
            } else {
                queued = true;
                queuedCombo = -1;
            }
            return;
        }
        LivingEntity enemy = target(player);
        if (enemy != null && leapTo < 0) {
            leapTo = enemy.getId();
            leapUntil = ticks + 30;
        }
    }

    // ---- Cada tick: el salto hasta el enemigo y flotar
    static void tick(LocalPlayer player) {
        if (ticks < dashUntil) {
            if (sendingUp() && player.onGround() && player.level().getEntity(launched) instanceof LivingEntity enemy && enemy.isAlive()) {
                dashTo(player, enemy);
            } else {
                dashUntil = 0;
            }
        }
        if (leapTo >= 0) {
            if (ticks > leapUntil || !free(player) || !(player.level().getEntity(leapTo) instanceof LivingEntity enemy)
                    || state == State.IDLE && !airborne(enemy)) {
                leapTo = -1;
            } else if (state == State.IDLE) {
                // A su altura y a un paso de él, del lado desde el que se llega
                Vec3 side = new Vec3(player.getX() - enemy.getX(), 0.0, player.getZ() - enemy.getZ());
                side = side.lengthSqr() < 1.0E-4 ? player.getLookAngle().multiply(-1.0, 0.0, -1.0) : side;
                Vec3 to = enemy.position().add(side.normalize().scale(1.0 + (enemy.getBbWidth() + player.getBbWidth()) * 0.5)).subtract(player.position());
                double distance = to.length();
                player.setDeltaMovement(to.scale(distance < 0.01 ? 0.0 : Math.min(0.95, distance * 0.55) / distance));
                player.resetFallDistance();
                if (distance < CLOSE && !player.onGround() && ticks >= recoveryUntil) {
                    leapTo = -1;
                    startStep(player, Combo.skyfight(currentKind(player), Styles.local()).id, 0);
                }
                return;
            }
        }
        if (ticks < floatUntil && !player.onGround() && free(player)) {
            Vec3 motion = player.getDeltaMovement();
            player.setDeltaMovement(motion.x * 0.6, 0.0, motion.z * 0.6);
            player.resetFallDistance();
        }
    }

    // El remate hacia arriba va a por el enemigo que se venía golpeando, aunque el golpe anterior lo haya empujado fuera del alcance
    static LivingEntity chase(LocalPlayer player, int comboId, int newStep) {
        Combo current = Combo.byId(comboId);
        if (current == null || !current.sendsUp(newStep) || !Config.AIR_COMBOS.get() || ticks - lastAimAt > 30
                || !(player.level().getEntity(lastAim) instanceof LivingEntity enemy) || !enemy.isAlive() || enemy.distanceTo(player) > 7.0) {
            return null;
        }
        return enemy;
    }

    // ...con un paso rápido hasta él, siguiéndolo hasta que llega el golpe
    private static void dashTo(LocalPlayer player, LivingEntity enemy) {
        Vec3 to = new Vec3(enemy.getX() - player.getX(), 0.0, enemy.getZ() - player.getZ());
        double missing = to.length() - 1.7;
        if (missing > 0.2) {
            Vec3 speed = to.normalize().scale(Math.min(1.2, missing * 0.6));
            player.setDeltaMovement(speed.x, player.getDeltaMovement().y, speed.z);
        }
    }

    // Lo llama FistController al empezar cada golpe
    static void onStrike(LocalPlayer player, int comboId, int newStep, Strike strike, LivingEntity aim) {
        if (aim != null) {
            lastAim = aim.getId();
            lastAimAt = ticks;
        }
        Combo current = Combo.byId(comboId);
        if (current == null || !Config.AIR_COMBOS.get()) {
            floatUntil = 0;
            return;
        }
        boolean up = current.sendsUp(newStep);
        if (current.isSkyfight() && aim != null) {
            // (si un golpe se escapa, se puede volver a por él)
            launched = aim.getId();
            launchedUntil = ticks + 34;
        }
        if (up && aim != null) {
            launched = aim.getId();
            launchedUntil = ticks + strike.impact + 48;
            if (player.onGround()) {
                dashUntil = ticks + strike.impact;
                dashTo(player, aim);
            }
        }
        if (!player.onGround() && (current.isSkyfight() || current.isSpike() || up)) {
            // Lo que dura el golpe y un margen para el siguiente clic (tras mandarlo más arriba, algo más: hay que ir a por él)
            floatUntil = ticks + lengthOf(strike) + (up ? 16 : current.isLast(newStep) ? 2 : 8);
        } else {
            floatUntil = 0;
        }
    }

    static void reset() {
        launched = -1;
        launchedUntil = 0;
        leapTo = -1;
        floatUntil = 0;
        dashUntil = 0;
    }
}
