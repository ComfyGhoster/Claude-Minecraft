package com.comfyghoster.comfyscombat;

import java.util.List;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.network.PacketDistributor;

// Para otros mods: que un mob pelee como el jugador, con los mismos golpes, combos, animaciones, estelas, empujones, aturdimiento y
// pausa de impacto. Lo usa Comfy's Companions (Asha) por reflexión, así que todo va con tipos sencillos (int, boolean, float) y nada
// cambia de nombre sin cambiarlo también allí. Se llama en el SERVIDOR: lo que se ve (la animación y la estela) se manda a los
// clientes que tienen al mob a la vista, y allí lo pone DuelClient con Mob Player Animator.
// Un golpe se identifica por su número (Strike.ordinal); un combo, por su número de combo (Strike.of(combo, golpe))
public final class MobCombat {
    private MobCombat() {
    }

    // Con qué pelea con lo que lleva en la mano: 0 = no sirve (arco, herramienta...), 1 = a mano, 2 = con espada
    public static int kindOf(ItemStack stack) {
        Strike.Kind kind = Fists.kindOf(stack);
        return kind == null ? 0 : kind == Strike.Kind.SWORD ? 2 : 1;
    }

    // Un combo al azar: con espada, de los de espada; a mano, del estilo normal o (agile) del ágil, con patadas. Distinto de "avoid"
    // si hay más de uno. -1 si no hay ninguno
    public static int pickCombo(boolean sword, boolean agile, int avoid, RandomSource random) {
        int[] combos = Strike.combosOf(sword ? Strike.Kind.SWORD : Strike.Kind.FIST, agile ? Strike.Style.AGILE : Strike.Style.DEFAULT, false);
        if (combos.length == 0) {
            return -1;
        }
        int pick = combos[random.nextInt(combos.length)];
        if (pick == avoid && combos.length > 1) {
            pick = combos[(indexOf(combos, pick) + 1 + random.nextInt(combos.length - 1)) % combos.length];
        }
        return pick;
    }

    private static int indexOf(int[] values, int value) {
        for (int i = 0; i < values.length; i++) {
            if (values[i] == value) {
                return i;
            }
        }
        return 0;
    }

    public static int comboLength(int combo) {
        return combo < 0 || combo >= Strike.comboCount() ? 0 : Strike.comboLength(combo);
    }

    // El golpe "step" del combo (su número), o -1
    public static int strikeOf(int combo, int step) {
        Strike strike = Strike.of(combo, step);
        return strike == null ? -1 : strike.ordinal();
    }

    // Un golpe suelto por su nombre (DROPKICK, JUMP_STAB, SPIN_SWEEP...), o -1 si no existe en esta versión
    public static int strikeByName(String name) {
        try {
            return Strike.valueOf(name).ordinal();
        } catch (IllegalArgumentException e) {
            return -1;
        }
    }

    private static Strike strike(int id) {
        Strike[] all = Strike.values();
        return id >= 0 && id < all.length ? all[id] : null;
    }

    // Cuánto dura el golpe (ticks), desde cuándo se puede encadenar el siguiente y cuándo llega cada impacto
    public static int length(int id) {
        Strike strike = strike(id);
        return strike == null ? 10 : strike.length;
    }

    public static int chainTick(int id) {
        Strike strike = strike(id);
        // (los mobs conservan su ritmo de siempre: justo después del impacto)
        return strike == null ? 6 : strike.impact + 1;
    }

    public static int impactCount(int id) {
        Strike strike = strike(id);
        return strike == null ? 0 : strike.impactCount();
    }

    public static int impactTick(int id, int index) {
        Strike strike = strike(id);
        return strike == null || index < 0 || index >= strike.impactCount() ? 0 : strike.impactTick(index);
    }

    // ¿Barre a varios a la vez (tajos amplios, barridos de pierna)?
    public static boolean isWide(int id) {
        Strike strike = strike(id);
        return strike != null && (strike.wide || strike.isLegSweep() || strike.isSwordSweep());
    }

    // Alcance del golpe (bloques), como el del jugador
    public static double reach(int id) {
        Strike strike = strike(id);
        if (strike == null) {
            return Config.FIST_REACH.get();
        }
        return (strike.kind == Strike.Kind.SWORD ? Config.SWORD_REACH.get() : Config.FIST_REACH.get()) + strike.reachBonus;
    }

    // Cuánto pega este golpe respecto a un golpe normal del mob (los remates y las patadas más; cada estocada de la ráfaga, menos)
    public static float damageScale(int id) {
        Strike strike = strike(id);
        if (strike == null) {
            return 1.0f;
        }
        return switch (strike.power) {
            case NORMAL, SLASH -> 1.0f;
            case STAB -> 1.15f;
            case FINISHER, HEAVY -> 1.5f;
            case KICK -> 1.4f;
            case FLURRY -> 0.45f;
            case DROPKICK, LEAP -> 1.6f;
            case AIR_SMASH -> 1.8f;
        };
    }

    // La animación del golpe (y su estela) en los clientes que ven al mob. combo -1 = golpe suelto
    public static void play(Mob mob, int id, int combo, int step) {
        if (strike(id) == null) {
            return;
        }
        PacketDistributor.sendToPlayersTrackingEntity(mob, new DuelFxPayload(DuelFxPayload.MOB_STRIKE, mob.getId(), id, combo, step, 0.0f,
                0.0f, 0.0f));
    }

    // La guardia (a mano o, con espada, la parada) durante "ticks"
    public static void guard(Mob mob, int ticks) {
        PacketDistributor.sendToPlayersTrackingEntity(mob, new DuelFxPayload(DuelFxPayload.MOB_POSE, mob.getId(), DuelFxPayload.GUARD,
                Math.max(1, ticks), 100, 0.0f, 0.0f, 0.0f));
    }

    // Quita lo que tenga puesto (guardia o golpe)
    public static void stop(Mob mob) {
        PacketDistributor.sendToPlayersTrackingEntity(mob, new DuelFxPayload(DuelFxPayload.MOB_STOP, mob.getId(), 0, 0, 0, 0.0f, 0.0f, 0.0f));
    }

    // El impacto número "index" del golpe "id" en "target", con "damage" de daño: como el de un jugador (empujón, lanzar por los aires,
    // aturdido un momento, chispas, sonido y pausa de impacto). Devuelve -1 si no le hizo daño, o los ticks de la pausa de impacto (lo
    // que el que golpea debe retrasar lo que le queda del golpe)
    public static int hit(Mob attacker, LivingEntity target, int id, int index, float damage) {
        Strike strike = strike(id);
        if (strike == null || !(attacker.level() instanceof ServerLevel level) || !target.isAlive()) {
            return -1;
        }
        // Los combos golpean más rápido que la invulnerabilidad de medio segundo de Minecraft tras un golpe
        target.invulnerableTime = 0;
        DamageSource source = attacker.damageSources().mobAttack(attacker);
        if (!target.hurt(source, damage)) {
            return -1;
        }
        boolean boss = target.getType().is(Tags.EntityTypes.BOSSES);
        // A un JUGADOR no se le aturde: se le repele con un empujón propio, largo y con un saltito, y luego vuelve rápido a la pelea
        if (target instanceof net.minecraft.world.entity.player.Player player) {
            boolean strong = strike.power != Strike.Power.NORMAL;
            PlayerRepel.push(player, attacker, strong);
            ServerFists.hitEffects(level, target, strike);
            attacker.setLastHurtMob(target);
            int pause = HitStopTimes.of(strike, index);
            ServerHitStop.impact(attacker, List.of(target), pause, HitStopTimes.strength(strike, index), true,
                    StrikeShape.impactHeight(attacker, strike, index, target.getId()));
            level.playSound(null, attacker.getX(), attacker.getY(), attacker.getZ(),
                    strong ? SoundEvents.PLAYER_ATTACK_KNOCKBACK : SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.NEUTRAL, 1.0f,
                    strong ? 0.9f : 1.15f);
            return Math.max(0, pause);
        }
        target.knockback(strike.knockback * Config.KNOCKBACK_SCALE.get().floatValue(), attacker.getX() - target.getX(),
                attacker.getZ() - target.getZ());
        target.hurtMarked = true;
        // (en los golpes de varios impactos, solo el primero levanta)
        float lift = index > 0 ? 0.0f : strike.power == Strike.Power.KICK ? Config.KICK_LAUNCH.get().floatValue() : strike.lift;
        lift *= Config.LIFT_SCALE.get().floatValue();
        if (lift > 0.0f && !boss) {
            Vec3 motion = target.getDeltaMovement();
            target.setDeltaMovement(motion.x, Math.max(motion.y, lift), motion.z);
            target.hasImpulse = true;
        }
        ServerFists.hitEffects(level, target, strike);
        attacker.setLastHurtMob(target);
        int pause = HitStopTimes.of(strike, index);
        ServerHitStop.impact(attacker, List.of(target), pause, HitStopTimes.strength(strike, index), true,
                StrikeShape.impactHeight(attacker, strike, index, target.getId()));
        level.playSound(null, attacker.getX(), attacker.getY(), attacker.getZ(),
                strike.power == Strike.Power.NORMAL ? SoundEvents.PLAYER_ATTACK_STRONG : SoundEvents.PLAYER_ATTACK_KNOCKBACK,
                SoundSource.NEUTRAL, 1.0f, strike.power == Strike.Power.NORMAL ? 1.15f : 0.9f);
        return Math.max(0, pause);
    }

    // El golpe al aire (no alcanzó a nadie): solo el "fiu"
    public static void whiff(Mob attacker) {
        attacker.level().playSound(null, attacker.getX(), attacker.getY(), attacker.getZ(), SoundEvents.PLAYER_ATTACK_NODAMAGE,
                SoundSource.NEUTRAL, 0.8f, 1.1f);
    }
}
