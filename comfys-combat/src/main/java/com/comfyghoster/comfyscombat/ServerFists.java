package com.comfyghoster.comfyscombat;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// El combate a mano en el servidor, que es quien decide los golpes:
// - cada golpe que avisa el cliente se comprueba (que siga el orden del combo y no llegue antes de tiempo) y se programa
//   para el tick del impacto de su animación; entonces golpea, aturde, empuja y, la patada, lanza por los aires
// - la guardia de boxeo quita parte del daño de lo que llega por delante; levantada justo a tiempo, lo bloquea entero y
//   aturde al atacante (bloqueo perfecto)
// - los aturdidos no se mueven y sus golpes no hacen daño
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class ServerFists {
    // Margen (ticks) que se perdona en los tiempos: los mensajes no siempre llegan con el mismo retraso
    private static final int SLACK_TICKS = 3;
    // Tiempo mínimo entre dos guardias para que la segunda pueda ser perfecta (si no, bastaría con pulsar sin parar)
    private static final int PERFECT_GUARD_REARM_TICKS = 20;

    // Último golpe aceptado de cada jugador (para comprobar el orden y los tiempos del siguiente)
    private record LastStrike(int combo, int step, int tick) {
    }

    // Golpe esperando a su tick de impacto
    // "index" = cuál de los impactos del golpe es (la ráfaga de esgrima tiene seis)
    // "target" = la id del objetivo que señaló el cliente (-1 si ninguno)
    private record Pending(ServerPlayer player, Strike strike, int combo, int step, int dueTick, int index, int target) {
    }

    // Cuándo levantó la guardia y cuándo la levantó la vez anterior
    private record Guard(int startTick, int previousStartTick) {
    }

    private static final Map<ServerPlayer, LastStrike> LAST_STRIKE = new WeakHashMap<>();
    private static final Map<ServerPlayer, Guard> GUARDING = new WeakHashMap<>();
    private static final Map<ServerPlayer, Integer> LAST_GUARD_START = new WeakHashMap<>();
    // Último martillazo o patada voladora de cada jugador
    private static final Map<ServerPlayer, Integer> LAST_SPECIAL = new WeakHashMap<>();
    // Jugadores que acertaron un martillazo o una patada voladora y no han vuelto a tocar el suelo (sin daño de caída), y
    // desde cuándo
    private static final Map<ServerPlayer, Integer> SAFE_LANDING = new WeakHashMap<>();
    // Última estocada de salto de cada jugador (para que no se pueda repetir más rápido de lo que dura)
    private static final Map<ServerPlayer, Integer> LAST_JUMP_STAB = new WeakHashMap<>();
    private static final int JUMP_STAB_MIN_GAP_TICKS = 8;
    // Ángulo a cada lado de la estocada del salto: muy estrecha, recta hacia delante
    private static final double JUMP_STAB_CONE_DEGREES = 24.0;
    private static final List<Pending> PENDING = new ArrayList<>();
    // Patada a las puertas: a qué distancias por delante y alturas se buscan, y hasta dónde alcanza a los de alrededor
    private static final double[] DOOR_DISTANCES = { 0.8, 1.5 };
    private static final double[] DOOR_HEIGHTS = { 0.2, 1.2 };
    private static final double DOOR_SPLASH = 1.5;
    // Empujón a los que están junto a la puerta y lo que se aleja el jugador al rebotar (bloques por tick)
    private static final float DOOR_KNOCKBACK = 1.2f;
    private static final double AIR_SMASH_BOUNCE_BACK = 0.2;
    private static final double DROPKICK_BOUNCE_BACK = 0.3;
    // El martillazo empuja al golpeado también hacia abajo si está en el aire
    private static final double AIR_SMASH_PUSH_DOWN = -0.35;
    // Ticks tras el rebote en los que la protección de caída no se quita aunque aún figure en el suelo (el rebote lo aplica
    // su ordenador y tarda un poco en verse aquí)
    private static final int SAFE_LANDING_GRACE_TICKS = 5;
    // Ángulo a cada lado de los golpes de espada: a un enemigo, a todos los de delante y cada estocada de la ráfaga
    private static final double SINGLE_SWORD_CONE_DEGREES = 62.0;
    private static final double WIDE_SWORD_CONE_DEGREES = 90.0;
    private static final double FLURRY_CONE_DEGREES = 20.0;

    private ServerFists() {
    }

    // ¿Puede usar el combate a mano? (activado y con la mano vacía o algo que no es un arma)
    public static boolean canUse(Player player) {
        return Fists.fightsWith(player.getMainHandItem()) && player.isAlive() && !player.isSpectator();
    }

    // ¿Puede dar golpes de este tipo con lo que lleva en la mano? (puños: canUse; espada: lleva una espada)
    private static boolean canUse(Player player, Strike.Kind kind) {
        if (!player.isAlive() || player.isSpectator()) {
            return false;
        }
        return Fists.kindOf(player.getMainHandItem()) == kind;
    }

    public static void handle(ServerPlayer player, FistAction action, int combo, int step, int target) {
        int now = player.server.getTickCount();
        switch (action) {
            case STRIKE -> {
                Strike strike = Strike.of(combo, step);
                if (strike == null || !canUse(player, strike.kind) || player.hasEffect(ModEffects.STUNNED) || !inTime(player, combo, step, now)) {
                    return;
                }
                // A mano, solo valen los combos del estilo que lleva el jugador (el cliente elige, el servidor comprueba)
                if (strike.kind == Strike.Kind.FIST && Strike.styleOf(combo) != Styles.of(player)) {
                    return;
                }
                LAST_STRIKE.put(player, new LastStrike(combo, step, now));
                stopGuard(player);
                for (int i = 0; i < strike.impactCount(); i++) {
                    PENDING.add(new Pending(player, strike, combo, step, now + strike.impactTick(i), i, target));
                }
                broadcast(player, FistAction.STRIKE, combo, step);
            }
            case GUARD_START -> {
                if (!canUse(player)) {
                    return;
                }
                // Cubrirse corta el combo: el golpe que iba en camino ya no llega
                PENDING.removeIf(pending -> pending.player() == player);
                Integer previous = LAST_GUARD_START.get(player);
                GUARDING.put(player, new Guard(now, previous == null ? Integer.MIN_VALUE / 2 : previous));
                LAST_GUARD_START.put(player, now);
                broadcast(player, FistAction.GUARD_START, 0, 0);
            }
            case GUARD_STOP -> {
                stopGuard(player);
                broadcast(player, FistAction.GUARD_STOP, 0, 0);
            }
            case JUMP_STAB_START -> {
                // Pose de lanzar la espada hacia delante en el salto: solo se avisa a los demás para que la vean
                if (Config.JUMP_STAB.get() && canUse(player, Strike.Kind.SWORD) && !player.hasEffect(ModEffects.STUNNED)) {
                    stopGuard(player);
                    broadcast(player, action, 0, 0);
                    // El grito del gran giro al lanzar la espada (Comfy's Voice, si está)
                    VoiceCompat.spinAttack(player, true);
                }
            }
            case JUMP_STAB_LAND -> {
                // La estocada al caer: se programa para el tick del impacto, igual que los demás golpes
                Integer last = LAST_JUMP_STAB.get(player);
                if (!Config.JUMP_STAB.get() || !canUse(player, Strike.Kind.SWORD) || player.hasEffect(ModEffects.STUNNED)
                        || (last != null && now - last < JUMP_STAB_MIN_GAP_TICKS)) {
                    return;
                }
                LAST_JUMP_STAB.put(player, now);
                LAST_STRIKE.remove(player);
                stopGuard(player);
                PENDING.add(new Pending(player, Strike.JUMP_STAB, -1, -1, now + Strike.JUMP_STAB.impact, 0, -1));
                broadcast(player, action, 0, 0);
            }
            case AIR_SMASH, DROPKICK -> {
                boolean air = action == FistAction.AIR_SMASH;
                Strike strike = air ? Strike.AIR_SMASH : Strike.DROPKICK;
                if (!canUse(player) || player.hasEffect(ModEffects.STUNNED) || !(air ? Config.AIR_SMASH.get() : Config.DROPKICK.get())) {
                    return;
                }
                // Encadenar martillazos vale, pero no más rápido de lo que deja la animación
                Integer last = LAST_SPECIAL.get(player);
                if (last != null && now - last < strike.chainTick() - SLACK_TICKS) {
                    return;
                }
                LAST_SPECIAL.put(player, now);
                // Corta el combo que llevara (el siguiente clic en el suelo empieza uno nuevo)
                LAST_STRIKE.remove(player);
                stopGuard(player);
                PENDING.add(new Pending(player, strike, -1, -1, now + strike.impact, 0, -1));
                // (En el combo va el estilo, para que los demás vean el martillazo o el golpe con las dos piernas)
                broadcast(player, action, Styles.of(player).ordinal(), 0);
            }
        }
    }

    private static void stopGuard(ServerPlayer player) {
        GUARDING.remove(player);
    }

    // ¿Llega este golpe a su tiempo? El primero de un combo, cuando el anterior ya pudo encadenar (o pasó la pausa tras un
    // final); los siguientes, en orden y dentro de la ventana para seguir el combo
    private static boolean inTime(ServerPlayer player, int combo, int step, int now) {
        LastStrike last = LAST_STRIKE.get(player);
        if (last == null) {
            return step == 0;
        }
        Strike previous = Strike.of(last.combo(), last.step());
        if (previous == null) {
            return step == 0;
        }
        int gap = now - last.tick();
        if (step == 0) {
            int needed = Strike.isLast(last.combo(), last.step()) ? previous.length + Strike.RECOVERY_TICKS : previous.chainTick();
            return gap >= needed - SLACK_TICKS;
        }
        int window = Config.toTicks(Config.COMBO_WINDOW_SECONDS.get());
        return last.combo() == combo && last.step() == step - 1 && gap >= previous.chainTick() - SLACK_TICKS
                && gap <= previous.length + window + SLACK_TICKS * 2;
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        if (PENDING.isEmpty()) {
            return;
        }
        int now = event.getServer().getTickCount();
        // Se copian los que tocan antes de golpear (golpear podría, en teoría, añadir otros a la lista)
        List<Pending> due = new ArrayList<>();
        for (Iterator<Pending> it = PENDING.iterator(); it.hasNext();) {
            Pending pending = it.next();
            if (now >= pending.dueTick()) {
                it.remove();
                due.add(pending);
            }
        }
        for (Pending pending : due) {
            ServerPlayer player = pending.player();
            // Si entretanto cogió algo en la mano, murió o le aturdieron, el golpe no llega
            if (!player.isRemoved() && canUse(player, pending.strike().kind) && !player.hasEffect(ModEffects.STUNNED)) {
                if (pending.strike().kind == Strike.Kind.SWORD) {
                    swordStrike(player, pending.strike(), pending.index(), pending.target());
                } else {
                    strike(player, pending.strike(), pending.target(), pending.index());
                }
            }
        }
    }

    // Un impacto de un golpe de espada. Daño = lo que da un golpe completo con esa espada (con sus encantamientos, como en un
    // golpe normal) por el multiplicador del tipo de golpe; cada impacto de una ráfaga se dirige a su ángulo
    private static void swordStrike(ServerPlayer player, Strike strike, int index, int hint) {
        ServerLevel level = player.serverLevel();
        ItemStack weapon = player.getMainHandItem();
        boolean flurry = strike.power == Strike.Power.FLURRY;
        int angle = strike.impactAngle(index);
        boolean leap = strike.power == Strike.Power.LEAP;
        double cone = leap ? JUMP_STAB_CONE_DEGREES
                : flurry ? FLURRY_CONE_DEGREES : strike.wide ? WIDE_SWORD_CONE_DEGREES : SINGLE_SWORD_CONE_DEGREES;
        double reach = Config.SWORD_REACH.get() + strike.reachBonus;
        List<LivingEntity> targets = strike.isSwordSweep()
                ? FistTargets.findSweep(player, hint, Config.SWORD_SWEEP_CONE.get(), Config.SWORD_SWEEP_FORWARD_REACH.get(),
                        Config.SWORD_SWEEP_SIDE_REACH.get(), angle)
                : FistTargets.findWithHint(player, hint, cone, reach, angle, strike.wide);

        double multiplier = switch (strike.power) {
            case HEAVY -> Config.SWORD_FINISHER_MULTIPLIER.get();
            case FLURRY -> Config.FENCING_STAB_MULTIPLIER.get() * (index == strike.impactCount() - 1 ? 2.0 : 1.0);
            case LEAP -> Config.JUMP_STAB_MULTIPLIER.get();
            default -> Config.SWORD_HIT_MULTIPLIER.get();
        };
        int stunTicks = strike.power == Strike.Power.HEAVY ? Config.toTicks(Config.SWORD_FINISHER_STUN_SECONDS.get()) : 0;
        float baseDamage = (float) (player.getAttributeValue(Attributes.ATTACK_DAMAGE) * multiplier);
        DamageSource source = player.damageSources().playerAttack(player);
        int hits = 0;
        int now = player.server.getTickCount();
        for (LivingEntity target : targets) {
            // Filo, Castigo, Perdición de los artrópodos... cuentan como en un golpe normal
            float damage = EnchantmentHelper.modifyDamage(level, weapon, target, source, baseDamage);
            boolean wasJuggled = isJuggled(target, now);
            if (hit(player, target, source, damage, juggleKnockback(strike.knockback, wasJuggled), stunTicks)) {
                hits++;
                boolean launched = strike.lift > 0.0f && !isBoss(target);
                if (launched) {
                    Vec3 motion = target.getDeltaMovement();
                    target.setDeltaMovement(motion.x, Math.max(motion.y, strike.lift), motion.z);
                    target.hasImpulse = true;
                }
                // Combos en el aire también con espada (el tajo ascendente lanza)
                juggleAfterHit(target, launched, wasJuggled, now);
                // Aspecto ígneo y demás efectos de los encantamientos al golpear
                EnchantmentHelper.doPostAttackEffects(level, target, source);
                Vec3 center = target.getBoundingBox().getCenter();
                level.sendParticles(ParticleTypes.CRIT, center.x, center.y, center.z, flurry ? 2 : 6, 0.2, 0.2, 0.2, 0.25);
            }
        }
        // 1 de durabilidad por golpe que acierta (en la ráfaga, uno cada tres estocadas)
        if (hits > 0 && (strike.impactCount() == 1 || index % 3 == 0)) {
            weapon.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        }
        player.causeFoodExhaustion(flurry ? 0.03f : 0.08f);

        // El tajo deja un barrido de partículas delante (la ráfaga y las estocadas no: sin estela)
        if (strike.power == Strike.Power.SLASH || strike.power == Strike.Power.HEAVY) {
            Vec3 look = player.getViewVector(1.0f);
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, player.getX() + look.x * 1.5, player.getY() + 1.0 + look.y * 0.5,
                    player.getZ() + look.z * 1.5, 1, 0.0, 0.0, 0.0, 0.0);
        }
        // La estocada del salto deja una línea de chispas hasta donde llega, más larga que una estocada normal
        if (leap) {
            Vec3 look = player.getViewVector(1.0f);
            Vec3 flat = new Vec3(look.x, 0.0, look.z);
            if (flat.lengthSqr() > 1.0E-4) {
                flat = flat.normalize();
                for (double d = 1.0; d <= reach; d += 0.8) {
                    level.sendParticles(ParticleTypes.CRIT, player.getX() + flat.x * d, player.getY() + 0.9,
                            player.getZ() + flat.z * d, 2, 0.05, 0.1, 0.05, 0.02);
                }
            }
        }
        SoundEvent sound = hits > 0 ? SoundEvents.PLAYER_ATTACK_STRONG : SoundEvents.PLAYER_ATTACK_SWEEP;
        level.playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, flurry ? 0.6f : 1.0f,
                flurry ? 1.4f + index * 0.04f : leap ? 0.8f : strike.power == Strike.Power.HEAVY ? 0.9f : 1.15f);
    }

    private static void strike(ServerPlayer player, Strike strike, int hint, int impactIndex) {
        ServerLevel level = player.serverLevel();
        boolean airSmash = strike.power == Strike.Power.AIR_SMASH;
        boolean dropkick = strike.power == Strike.Power.DROPKICK;
        // Lo que tiene delante del cuerpo y al alcance (no hace falta apuntarle con la mira): uno, o todos en los golpes
        // amplios. El martillazo, hacia donde mira (también abajo)
        List<LivingEntity> targets;
        if (airSmash) {
            LivingEntity target = FistTargets.findAir(player);
            targets = target == null ? List.of() : List.of(target);
        } else {
            targets = FistTargets.findWithHint(player, dropkick ? -1 : hint, strike.wide ? 85.0 : 62.0,
                    Config.FIST_REACH.get(), 0.0, strike.wide);
        }

        float damage = damageOf(player, strike);
        int stunTicks = Config.toTicks(strike.power == Strike.Power.NORMAL || airSmash
                ? Config.STUN_SECONDS.get() : Config.FINISHER_STUN_SECONDS.get());
        // (En los golpes de varios impactos, solo el primero levanta: la voltereta lanza hacia arriba y luego barre)
        float lift = impactIndex > 0 ? 0.0f
                : strike.power == Strike.Power.KICK ? Config.KICK_LAUNCH.get().floatValue() : strike.lift;
        DamageSource source = player.damageSources().playerAttack(player);
        List<LivingEntity> hits = new ArrayList<>();
        int now = player.server.getTickCount();
        for (LivingEntity target : targets) {
            boolean wasJuggled = isJuggled(target, now);
            if (hit(player, target, source, damage, juggleKnockback(strike.knockback, wasJuggled), stunTicks)) {
                hits.add(target);
                boolean boss = isBoss(target);
                boolean launched = lift > 0.0f && !boss;
                if (launched) {
                    Vec3 motion = target.getDeltaMovement();
                    target.setDeltaMovement(motion.x, Math.max(motion.y, lift), motion.z);
                    target.hasImpulse = true;
                }
                // Combos en el aire: lo lanzado queda "lanzado" y cada golpe en el aire lo vuelve a subir. El martillazo lo
                // remata (lo manda abajo y se acaba el combo)
                if (airSmash) {
                    JUGGLED.remove(target);
                } else {
                    juggleAfterHit(target, launched, wasJuggled, now);
                }
                // El martillazo aplasta: si el golpeado está en el aire, además va hacia abajo
                if (airSmash && !target.onGround() && !boss) {
                    Vec3 motion = target.getDeltaMovement();
                    target.setDeltaMovement(motion.x, Math.min(motion.y, AIR_SMASH_PUSH_DOWN), motion.z);
                }
                hitEffects(level, target, strike);
            }
        }
        // La patada voladora abre de golpe la puerta que tenga delante (y alcanza a los que estén junto a ella)
        BlockPos door = dropkick && Config.DOOR_KICK.get() ? kickDoor(player, level, source, damage, stunTicks, hits) : null;
        // Rebote de quien golpea (y sin daño de caída hasta volver al suelo)
        // (Solo el martillazo hace rebotar; la patada voladora solo si se activa en el config)
        if (airSmash || (dropkick && Config.DROPKICK_BOUNCES.get())) {
            Vec3 from = !hits.isEmpty() ? hits.get(0).position() : door != null ? Vec3.atCenterOf(door) : null;
            if (from != null) {
                bounce(player, strike, from);
            }
        }
        boolean hitSomething = !hits.isEmpty() || door != null;
        player.causeFoodExhaustion(0.1f);
        // Al aire: solo el "fiu" del golpe
        SoundEvent sound = hitSomething
                ? (strike.power == Strike.Power.NORMAL ? SoundEvents.PLAYER_ATTACK_STRONG : SoundEvents.PLAYER_ATTACK_KNOCKBACK)
                : SoundEvents.PLAYER_ATTACK_NODAMAGE;
        level.playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, 1.0f,
                strike.power == Strike.Power.NORMAL ? 1.15f : 0.9f);
        // La patada: el grito del gran giro (Comfy's Voice, si está)
        if (strike.power == Strike.Power.KICK && impactIndex == 0) {
            VoiceCompat.spinAttack(player, true);
        }
    }

    // Un golpe a un enemigo: daño, empujón (alejándolo de quien golpea) y aturdimiento. false si no le hizo nada
    private static boolean hit(ServerPlayer player, LivingEntity target, DamageSource source, float damage, float knockback, int stunTicks) {
        // Los combos golpean más rápido que la invulnerabilidad de medio segundo que da Minecraft tras un golpe: se quita
        target.invulnerableTime = 0;
        if (!target.hurt(source, damage)) {
            return false;
        }
        target.knockback(knockback, player.getX() - target.getX(), player.getZ() - target.getZ());
        // Para que el empujón se envíe ya a los clientes (también si el golpeado es un jugador)
        target.hurtMarked = true;
        stun(target, stunTicks);
        player.setLastHurtMob(target);
        return true;
    }

    // Daño según el golpe, más lo que sume el ataque del jugador por encima del puño normal (Fuerza, por ejemplo). El
    // martillazo suma además según lo que llevaba cayendo
    private static float damageOf(ServerPlayer player, Strike strike) {
        Strike.Power power = strike.power;
        double base = switch (power) {
            case NORMAL -> Config.FIST_DAMAGE.get();
            case FINISHER -> Config.FINISHER_DAMAGE.get();
            case KICK -> Config.KICK_DAMAGE.get();
            case AIR_SMASH -> Config.AIR_SMASH_DAMAGE.get()
                    + Math.min(Config.AIR_SMASH_MAX_BONUS.get(), player.fallDistance * Config.AIR_SMASH_HEIGHT_BONUS.get());
            case DROPKICK -> Config.DROPKICK_DAMAGE.get();
            // Los golpes de espada no pasan por aquí (swordStrike calcula su daño con el de la espada)
            case SLASH, HEAVY, STAB, FLURRY, LEAP -> 0.0;
        };
        // Piernas fuertes del estilo ágil (el elfo): cada golpe tiene un mínimo que es una fracción de legDamage (el remate, la
        // patada voladora y la giratoria llegan al 100 %; los golpes rápidos o de control, menos)
        if (Styles.of(player) == Strike.Style.AGILE && base > 0.0) {
            base = Math.max(base, Config.LEG_DAMAGE.get() * legFactor(strike));
        }
        double bonus = Math.max(0.0, player.getAttributeValue(Attributes.ATTACK_DAMAGE) - 1.0);
        return (float) (base + bonus);
    }

    // Qué parte de legDamage vale cada golpe del estilo ágil. Patada frontal: rápida, la más floja; barrido bajo: tira al suelo,
    // poco daño; circular: ancha; remate giratorio y patada voladora: el máximo; voltereta: dos impactos de 3,5 (7 en total)
    private static double legFactor(Strike strike) {
        return switch (strike) {
            case FRONT_KICK -> 0.78;
            case LOW_SWEEP -> 0.67;
            case ROUNDHOUSE -> 0.89;
            case BACKFLIP_KICK -> 0.78;
            case AIR_STOMP -> 0.89;
            case AIR_SPIN_KICK -> 0.89;
            default -> 1.0;
        };
    }

    // Rebote tras acertar: hacia arriba y un poco hacia atrás (alejándose de lo golpeado). Lo aplica su ordenador, que es
    // quien lleva su movimiento. Hasta tocar el suelo, no recibe daño de caída
    private static void bounce(ServerPlayer player, Strike strike, Vec3 from) {
        Vec3 away = new Vec3(player.getX() - from.x, 0.0, player.getZ() - from.z);
        if (away.lengthSqr() < 1.0E-4) {
            Vec3 look = player.getViewVector(1.0f);
            away = new Vec3(-look.x, 0.0, -look.z);
        }
        away = away.lengthSqr() < 1.0E-4 ? Vec3.ZERO : away.normalize();
        boolean air = strike.power == Strike.Power.AIR_SMASH;
        double back = air ? AIR_SMASH_BOUNCE_BACK : DROPKICK_BOUNCE_BACK;
        float up = (air ? Config.AIR_SMASH_BOUNCE.get() : Config.DROPKICK_BOUNCE.get()).floatValue();
        player.resetFallDistance();
        SAFE_LANDING.put(player, player.server.getTickCount());
        PacketDistributor.sendToPlayer(player, new FistBouncePayload((float) (away.x * back), up, (float) (away.z * back)));
    }

    // La patada voladora contra una puerta (de las que se abren a mano): se abre de golpe con estruendo y astillas, y los
    // que estén junto a ella (a cualquier lado) reciben el golpe y salen empujados. Devuelve dónde está la puerta, o null
    private static BlockPos kickDoor(ServerPlayer player, ServerLevel level, DamageSource source, float damage, int stunTicks,
            List<LivingEntity> alreadyHit) {
        Vec3 look = player.getViewVector(1.0f);
        Vec3 forward = new Vec3(look.x, 0.0, look.z);
        if (forward.lengthSqr() < 1.0E-4) {
            return null;
        }
        forward = forward.normalize();
        for (double distance : DOOR_DISTANCES) {
            for (double height : DOOR_HEIGHTS) {
                BlockPos pos = BlockPos.containing(player.getX() + forward.x * distance, player.getY() + height,
                        player.getZ() + forward.z * distance);
                BlockState state = level.getBlockState(pos);
                if (!(state.getBlock() instanceof DoorBlock door) || !door.type().canOpenByHand()) {
                    continue;
                }
                // La mitad de abajo es la que manda en la puerta
                BlockPos lower = state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos;
                BlockState lowerState = level.getBlockState(lower);
                if (!(lowerState.getBlock() instanceof DoorBlock)) {
                    continue;
                }
                if (!door.isOpen(lowerState)) {
                    door.setOpen(player, level, lowerState, lower, true);
                }
                Vec3 center = Vec3.atCenterOf(lower).add(0.0, 0.5, 0.0);
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, lowerState), center.x, center.y, center.z, 20,
                        0.3, 0.6, 0.3, 0.1);
                level.playSound(null, center.x, center.y, center.z, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.PLAYERS, 1.0f, 0.9f);
                AABB around = new AABB(lower).expandTowards(0.0, 1.0, 0.0).inflate(DOOR_SPLASH, 0.5, DOOR_SPLASH);
                for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, around,
                        target -> FistTargets.canHit(player, target) && !alreadyHit.contains(target))) {
                    if (hit(player, target, source, damage, DOOR_KNOCKBACK, stunTicks)) {
                        alreadyHit.add(target);
                        hitEffects(level, target, Strike.DROPKICK);
                    }
                }
                return lower;
            }
        }
        return null;
    }

    private static void hitEffects(ServerLevel level, LivingEntity target, Strike strike) {
        Vec3 center = target.getBoundingBox().getCenter();
        level.sendParticles(ParticleTypes.CRIT, center.x, center.y, center.z, strike.power == Strike.Power.NORMAL ? 6 : 14,
                0.25, 0.25, 0.25, 0.3);
        if (strike.power == Strike.Power.KICK) {
            // Polvo bajo el que sale volando
            level.sendParticles(ParticleTypes.CLOUD, target.getX(), target.getY() + 0.1, target.getZ(), 10, 0.3, 0.05, 0.3, 0.05);
            level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 0.7f);
        }
    }

    // ---- Combos en el aire: los enemigos lanzados por un golpe (uppercut, patada alta, voltereta, tajo ascendente) cuentan como
    // "lanzados" unos segundos. Mientras estén en el aire, cada golpe que reciban los vuelve a subir un poco y los empuja mucho
    // menos, para poder seguirlos saltando y encadenar. Guarda por enemigo: {golpes dados en el aire, hasta cuándo, cuándo se lanzó}
    private static final Map<LivingEntity, int[]> JUGGLED = new WeakHashMap<>();
    // Ticks tras el lanzamiento en los que aún figura en el suelo (el golpe tarda en despegarlo)
    private static final int JUGGLE_LAUNCH_GRACE_TICKS = 3;

    // ¿Está lanzado y aún en el aire? (si ya tocó suelo o pasó el tiempo, deja de estarlo)
    private static boolean isJuggled(LivingEntity target, int now) {
        int[] state = JUGGLED.get(target);
        if (state == null) {
            return false;
        }
        boolean grounded = target.onGround() && now - state[2] > JUGGLE_LAUNCH_GRACE_TICKS;
        if (!Config.JUGGLE.get() || now > state[1] || grounded || !target.isAlive()) {
            JUGGLED.remove(target);
            return false;
        }
        return true;
    }

    // Tras un golpe que acertó: si lo lanzó, queda "lanzado"; si ya lo estaba, vuelve a subir (cada vez algo menos) hasta el
    // máximo de golpes, y luego cae. Los jefes no se lanzan
    private static void juggleAfterHit(LivingEntity target, boolean launched, boolean wasJuggled, int now) {
        if (!Config.JUGGLE.get() || isBoss(target)) {
            return;
        }
        if (launched) {
            JUGGLED.put(target, new int[] { 0, now + Config.toTicks(Config.JUGGLE_SECONDS.get()), now });
            return;
        }
        int[] state = JUGGLED.get(target);
        if (!wasJuggled || state == null) {
            return;
        }
        state[0]++;
        if (state[0] > Config.JUGGLE_MAX_HITS.get()) {
            JUGGLED.remove(target);
            return;
        }
        double lift = Config.JUGGLE_LIFT.get() * Math.max(0.4, 1.0 - 0.12 * (state[0] - 1));
        Vec3 motion = target.getDeltaMovement();
        target.setDeltaMovement(motion.x, Math.max(motion.y, lift), motion.z);
        target.hasImpulse = true;
    }

    // Empujón de un golpe: mucho menos si el golpeado está lanzado (para que no se aleje de quien lo sigue)
    private static float juggleKnockback(float knockback, boolean wasJuggled) {
        return wasJuggled ? knockback * Config.JUGGLE_KNOCKBACK.get().floatValue() : knockback;
    }

    // Aturdir: los jefes no
    static void stun(LivingEntity target, int ticks) {
        if (ticks > 0 && !isBoss(target)) {
            target.addEffect(new MobEffectInstance(ModEffects.STUNNED, ticks, 0, false, true, true));
        }
    }

    private static boolean isBoss(LivingEntity entity) {
        return entity.getType().is(Tags.EntityTypes.BOSSES);
    }

    // Daño que va a recibir alguien: los golpes de un aturdido no cuentan, y la guardia protege de lo que llega por delante
    @SubscribeEvent
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        DamageSource source = event.getSource();
        // Golpe cuerpo a cuerpo (el atacante es quien golpea directamente) de alguien aturdido: no hace nada
        if (source.getEntity() instanceof LivingEntity attacker && source.getDirectEntity() == attacker
                && attacker.hasEffect(ModEffects.STUNNED)) {
            event.setCanceled(true);
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Guard guard = GUARDING.get(player);
        if (guard == null || !canUse(player) || source.is(DamageTypeTags.BYPASSES_SHIELD)) {
            return;
        }
        // Solo lo que viene de delante (de donde mira, 90° a cada lado). Caídas, fuego, hambre... no tienen dirección
        Vec3 from = source.getSourcePosition();
        if (from == null) {
            return;
        }
        Vec3 toSource = new Vec3(from.x - player.getX(), 0.0, from.z - player.getZ());
        Vec3 look = player.getViewVector(1.0f);
        if (toSource.lengthSqr() > 1.0E-6 && toSource.normalize().dot(new Vec3(look.x, 0.0, look.z).normalize()) < 0.0) {
            return;
        }
        ServerLevel level = player.serverLevel();
        int now = player.server.getTickCount();
        boolean perfect = Config.PERFECT_GUARD.get()
                && now - guard.startTick() <= Config.toTicks(Config.PERFECT_GUARD_SECONDS.get())
                && guard.startTick() - guard.previousStartTick() >= PERFECT_GUARD_REARM_TICKS;
        Vec3 chest = player.position().add(0.0, player.getBbHeight() * 0.7, 0.0).add(toSource.normalize().scale(0.5));
        if (perfect) {
            // Bloqueo perfecto: nada de daño y el atacante queda aturdido y algo empujado
            event.setCanceled(true);
            if (source.getEntity() instanceof LivingEntity attacker && attacker != player) {
                stun(attacker, Config.toTicks(Config.FINISHER_STUN_SECONDS.get()));
                attacker.knockback(0.5f, player.getX() - attacker.getX(), player.getZ() - attacker.getZ());
                attacker.hurtMarked = true;
            }
            level.sendParticles(ParticleTypes.CRIT, chest.x, chest.y, chest.z, 16, 0.2, 0.2, 0.2, 0.4);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.0f, 1.4f);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0f, 1.2f);
        } else {
            event.setAmount(event.getAmount() * (1.0f - Config.GUARD_DAMAGE_REDUCTION.get().floatValue()));
            level.sendParticles(ParticleTypes.CRIT, chest.x, chest.y, chest.z, 4, 0.15, 0.15, 0.15, 0.1);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_WEAK, SoundSource.PLAYERS, 1.0f, 0.8f);
        }
    }

    // Tras acertar un martillazo o una patada voladora: la próxima caída no hace daño (ni la "caída fuerte" de Comfy's
    // Movements, que también va con este evento y queda cancelada)
    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onFall(LivingFallEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && SAFE_LANDING.remove(player) != null) {
            event.setCanceled(true);
        }
    }

    // Los monstruos aturdidos se quedan quietos de verdad: dejan de caminar, de tensar el arco y (los creepers) de hincharse.
    // Y si alguien con la caída protegida ya está en el suelo (o en el agua) sin haber caído, la protección se acaba
    @SubscribeEvent
    static void onEntityTick(EntityTickEvent.Pre event) {
        Entity entity = event.getEntity();
        if (entity.level().isClientSide) {
            return;
        }
        if (entity instanceof ServerPlayer player) {
            Integer since = SAFE_LANDING.get(player);
            if (since != null && player.server.getTickCount() - since > SAFE_LANDING_GRACE_TICKS
                    && ((player.onGround() && player.fallDistance == 0.0f) || player.isInWater())) {
                SAFE_LANDING.remove(player);
            }
            return;
        }
        if (!(entity instanceof Mob mob) || !mob.hasEffect(ModEffects.STUNNED)) {
            return;
        }
        mob.getNavigation().stop();
        if (mob.isUsingItem()) {
            mob.stopUsingItem();
        }
        if (mob instanceof Creeper creeper) {
            creeper.setSwellDir(-1);
        }
    }

    // Los demás jugadores que le tienen a la vista ven su animación (él ya la ve en su pantalla)
    private static void broadcast(ServerPlayer player, FistAction action, int combo, int step) {
        PacketDistributor.sendToPlayersTrackingEntity(player, new FistAnimPayload(player.getId(), action.ordinal(), combo, step));
    }
}
