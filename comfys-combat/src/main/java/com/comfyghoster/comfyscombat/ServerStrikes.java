package com.comfyghoster.comfyscombat;

import static com.comfyghoster.comfyscombat.ServerFists.*;
import static com.comfyghoster.comfyscombat.ServerGuard.*;
import static com.comfyghoster.comfyscombat.Juggle.*;
import static com.comfyghoster.comfyscombat.ServerWaterLatch.*;
import static com.comfyghoster.comfyscombat.AirBounce.*;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

// Los golpes en el SERVIDOR (parte de ServerFists): a quién alcanza cada golpe (puños, patadas, tajos de espada y hacha), cuánto
// daño hace, el empujón, el lanzamiento y la patada a las puertas
final class ServerStrikes {
    private ServerStrikes() {
    }

    // Ticks que dura el gran giro del torbellino del hacha desde su primer impacto (la animación gira de los ticks 4 a 16; el impacto, en el 6)
    static final int AXE_WHIRL_SPIN_TICKS = 10;
    // Patada a las puertas: a qué distancias por delante y alturas se buscan, y hasta dónde alcanza a los de alrededor
    static final double[] DOOR_DISTANCES = { 0.8, 1.5 };
    static final double[] DOOR_HEIGHTS = { 0.2, 1.2 };
    static final double DOOR_SPLASH = 1.5;
    // Empujón a los que están junto a la puerta y lo que se aleja el jugador al rebotar (bloques por tick)
    static final float DOOR_KNOCKBACK = 1.2f;
    // Empujón hacia el lado del barrido con dash (además del de alejarlos)
    static final double DASH_SIDE_PUSH = 0.55;
    // El martillazo empuja al golpeado también hacia abajo si está en el aire
    static final double AIR_SMASH_PUSH_DOWN = -0.35;

    // Un impacto de un golpe de espada. Daño = lo que da un golpe completo con esa espada (con sus encantamientos, como en un
    // golpe normal) por el multiplicador del tipo de golpe; cada impacto de una ráfaga se dirige a su ángulo
    static void swordStrike(ServerPlayer player, Strike strike, int index, int hint) {
        // El torbellino del hacha es el GRAN GIRO de verdad (dos vueltas golpeando alrededor): lo hace ServerSpin, al primer impacto
        if (strike == Strike.AXE_WHIRL) {
            if (index == 0) {
                ServerSpin.comboGreatSpin(player, AXE_WHIRL_SPIN_TICKS);
            }
            return;
        }
        // El remate BUMERÁN del mazo: sale girando hacia el enemigo en el aire y vuelve; el golpe llega cuando le alcanza (MaceToss)
        if (strike == Strike.MACE_TOSS && Config.MACE_BOOMERANG.get()) {
            if (index == 0) {
                MaceToss.start(player);
            }
            return;
        }
        // El LIBRO, lanzado: el golpe lo da él al llegar, y ahí se queda hasta que se recoja
        if (strike == Strike.BOOK_TOSS) {
            if (index == 0) {
                MaceThrow.throwBook(player);
            }
            return;
        }
        ServerLevel level = player.serverLevel();
        ItemStack weapon = player.getMainHandItem();
        boolean flurry = strike.power == Strike.Power.FLURRY;
        boolean leap = strike.power == Strike.Power.LEAP;
        // A quién alcanza (las mismas reglas que usa tu pantalla para la pausa de impacto)
        List<LivingEntity> targets = FistTargets.forStrike(player, strike, index, hint);

        double multiplier = switch (strike.power) {
            case HEAVY -> Config.SWORD_FINISHER_MULTIPLIER.get();
            case FLURRY -> Config.FENCING_STAB_MULTIPLIER.get() * (index == strike.impactCount() - 1 ? 2.0 : 1.0);
            case LEAP -> Config.JUMP_STAB_MULTIPLIER.get();
            default -> Config.SWORD_HIT_MULTIPLIER.get();
        };
        // Los golpes de hacha pegan más fuerte
        if (strike.isAxe()) {
            multiplier *= Config.AXE_DAMAGE_MULTIPLIER.get();
        }
        // Golpes con el ESCUDO: poco daño (una fracción de un golpe de espada) y mucho empuje
        if (strike.isShield()) {
            multiplier = Config.SHIELD_STRIKE_DAMAGE.get();
        }
        // Pico, pala y azada: van con el daño de la herramienta, algo por debajo de un golpe de espada con el mismo daño (y la herramienta ya
        // pega menos que una espada o un hacha del mismo material)
        if (strike.isTool()) {
            multiplier *= Config.TOOL_DAMAGE_MULTIPLIER.get();
        }
        // Mazo: su propio multiplicador (el mazo ya pega fuerte de por sí)
        if (strike.isMace()) {
            multiplier *= Config.MACE_DAMAGE_MULTIPLIER.get();
        }
        // Tridente: su multiplicador y lo que sume la marea
        if (strike.isTide()) {
            multiplier *= Config.TRIDENT_DAMAGE_MULTIPLIER.get() * Tide.power(player) * (strike.isShaftHit() ? Config.TRIDENT_SHAFT_DAMAGE.get() : 1.0);
        }
        // Contraataque a tiempo (tras bloquear): más daño
        boolean riposte = strike == Strike.RIPOSTE && ripostesInTime(player, strike);
        if (riposte) {
            multiplier *= Config.RIPOSTE_MULTIPLIER.get();
            FightState.of(player).lastBlock = null;
        }
        float knockback = strike.isShield() ? strike.knockback * Config.SHIELD_KNOCKBACK.get().floatValue() : strike.knockback;
        float baseDamage = (float) (player.getAttributeValue(Attributes.ATTACK_DAMAGE) * multiplier);
        // El escudo en la mano principal no tiene daño de ataque: su daño es fijo (lo que sume el jugador por encima del puño, como la
        // Fuerza, cuenta igual). La puerta pega el doble
        // (el libro del Atlas, igual: es un libro gordo, no un arma)
        if (strike.isShieldHand() || Weapons.isBook(weapon)) {
            double extra = Math.max(0.0, player.getAttributeValue(Attributes.ATTACK_DAMAGE) - 1.0);
            baseDamage = (float) ((Config.SHIELD_HAND_DAMAGE.get() + extra) * (strike == Strike.SHIELD_DOOR ? 2.0 : 1.0));
            knockback = strike.knockback * Config.SHIELD_KNOCKBACK.get().floatValue();
        }
        // (el gancho de la azada y el arrancar del pico atraen: no empujan)
        boolean pulls = strike == Strike.HOE_HOOK || (strike == Strike.PICK_IMPALE && index == 1);
        if (pulls) {
            knockback = 0.0f;
        }
        DamageSource source = player.damageSources().playerAttack(player);
        int hits = 0;
        List<LivingEntity> landed = new ArrayList<>();
        int now = player.server.getTickCount();
        // (la esgrima mira qué golpe es para saber cuánto desgasta la guardia o si la rodea: Fencing)
        CURRENT = strike;
        for (LivingEntity target : targets) {
            // Filo, Castigo, Perdición de los artrópodos... cuentan como en un golpe normal. Los golpes hacia abajo, más a los pequeños
            float damage = EnchantmentHelper.modifyDamage(level, weapon, target, source, baseDamage) * smallBonus(strike, target);
            // Las ventanas de castigo no se suman: si está abierto por un parry (o con la guardia rota), manda el bonus de esa apertura
            // (Openings) y el del contraataque de bloqueo no se aplica
            if (riposte && Openings.hasPendingBonus(target)) {
                damage /= Config.RIPOSTE_MULTIPLIER.get().floatValue();
                if (!net.neoforged.fml.loading.FMLEnvironment.production) {
                    ComfysCombat.LOGGER.debug("[parry] contraataque a {}: manda la apertura del parry, sin el x{} del bloqueo",
                            target.getName().getString(), Config.RIPOSTE_MULTIPLIER.get());
                }
            }
            boolean wasJuggled = isJuggled(target, now);
            // Remate a un tirado o lanzador contra uno en el aire: más daño (Knockdown)
            boolean wasDown = Knockdown.isDown(target);
            boolean wasAirborne = !target.onGround();
            damage *= Knockdown.damageBonus(strike, target);
            if (hit(player, target, source, damage, juggleKnockback(knockback, wasJuggled))) {
                hits++;
                landed.add(target);
                Knockdown.afterHit(player, strike, target, wasDown, wasAirborne);
                // El rompeguardias y los golpes de escudo le quitan la guardia (o el escudo) un rato
                if (strike.breaksGuard()) {
                    breakGuard(target);
                }
                boolean launched = strike.lift > 0.0f && !isBoss(target);
                if (launched) {
                    Vec3 motion = target.getDeltaMovement();
                    target.setDeltaMovement(motion.x, Math.max(motion.y, strike.lift * Config.LIFT_SCALE.get().floatValue()), motion.z);
                    target.hasImpulse = true;
                }
                // El barrido con dash abre camino: además de alejarlos, los aparta hacia el lado al que va el barrido (a la
                // derecha; a la izquierda si es zurdo)
                if (strike == Strike.DASH_SLASH && !isBoss(target)) {
                    double yaw = Math.toRadians(player.getYRot());
                    double side = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1.0 : -1.0;
                    // (en Minecraft, mirando con "yaw", la derecha es (-cos, -sen))
                    Vec3 motion = target.getDeltaMovement();
                    target.setDeltaMovement(motion.x - Math.cos(yaw) * DASH_SIDE_PUSH * side, motion.y,
                            motion.z - Math.sin(yaw) * DASH_SIDE_PUSH * side);
                    target.hasImpulse = true;
                }
                // Pico, azada y escudo: sus efectos propios (atraer al enganchado, la puerta que se astilla en la cabeza)
                if (pulls && !isBoss(target)) {
                    ToolEffects.pull(player, target, strike == Strike.HOE_HOOK ? 0.55 : 0.35, strike == Strike.PICK_IMPALE ? 0.25 : 0.05);
                }
                if (strike == Strike.SHIELD_DOOR) {
                    ToolEffects.doorOnHead(player, target);
                }
                // Los mazazos fuertes DERRIBAN (a los jefes y mobs enormes solo los tambalean)
                if (strike.isMaceKnockdown() && !wasDown) {
                    Knockdown.smash(player, target);
                }
                // Combos en el aire también con espada (el tajo ascendente lanza)
                juggleAfterHit(target, launched, wasJuggled, now);
                AirCombo.afterHit(player, target, wasAirborne, now);
                // Aspecto ígneo y demás efectos de los encantamientos al golpear
                EnchantmentHelper.doPostAttackEffects(level, target, source);
                Vec3 center = target.getBoundingBox().getCenter();
                level.sendParticles(ParticleTypes.CRIT, center.x, center.y, center.z, flurry ? 2 : 6, 0.2, 0.2, 0.2, 0.25);
            }
        }
        CURRENT = null;
        // 1 de durabilidad por golpe que acierta (en la ráfaga, uno cada tres estocadas)
        if (hits > 0 && (strike.impactCount() == 1 || index % 3 == 0)) {
            // (los golpes de escudo gastan el escudo)
            if (strike.isShield()) {
                player.getOffhandItem().hurtAndBreak(1, player, EquipmentSlot.OFFHAND);
            } else if (strike == Strike.SHIELD_DOOR) {
                // (la puerta: el escudo se astilla, pierde mucha durabilidad y no puede bloquear un rato; no se rompe del todo)
                ToolEffects.doorWear(player, weapon);
            } else {
                weapon.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
            }
        }
        player.causeFoodExhaustion(flurry ? 0.03f : 0.08f);
        // (Sin el barrido de partículas de Minecraft: cada golpe dibuja su estela HD en los clientes, SwingTrails, que además
        // enseña hasta dónde llega)
        // Pausa de impacto: los golpeados se quedan clavados un instante y los siguientes impactos de este golpe esperan lo mismo
        if (!landed.isEmpty()) {
            int pause = HitStopTimes.of(strike, index);
            ServerHitStop.impact(player, landed, pause, HitStopTimes.strength(strike, index), true,
                    StrikeShape.impactHeight(player, strike, index, hint));
            delay(player, pause);
        }
        if (strike.isTide()) {
            Tide.afterStrike(player, strike, index, hits);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), hits > 0 ? SoundEvents.TRIDENT_HIT : SoundEvents.PLAYER_SWIM, SoundSource.PLAYERS,
                    0.45f, 1.25f);
        }
        SoundEvent sound = hits > 0 ? SoundEvents.PLAYER_ATTACK_STRONG : SoundEvents.PLAYER_ATTACK_SWEEP;
        // (la palada lanza tierra aunque no dé a nadie)
        if (strike == Strike.SHOVEL_SCOOP || strike == Strike.SHOVEL_GROUND_SCOOP) {
            ToolEffects.scoopDirt(player);
        }
        if ((strike.isShield() || strike == Strike.SHIELD_EDGE || strike == Strike.SHIELD_BACKHAND) && hits > 0) {
            // (el golpe seco del escudo, más grave, y un crujido de madera)
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.1f, 0.7f);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.PLAYERS, 0.35f, 1.3f);
        }
        if (riposte && hits > 0) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 1.0f, 1.25f);
        }
        // Mazo: el golpe seco y pesado al acertar; el golpe al suelo retumba y levanta polvo aunque no dé a nadie
        if (strike.isMace()) {
            if (hits > 0) {
                level.playSound(null, player.getX(), player.getY(), player.getZ(), strike.isMaceKnockdown() ? SoundEvents.MACE_SMASH_GROUND_HEAVY
                        : SoundEvents.MACE_SMASH_AIR, SoundSource.PLAYERS, strike.isMaceKnockdown() ? 0.9f : 0.6f, 1.0f);
            }
            if (strike == Strike.MACE_SLAM || strike == Strike.MACE_GROUND_SMASH) {
                MaceSlam.groundHit(player, strike == Strike.MACE_SLAM ? 2.2 : 1.4);
            }
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, flurry ? 0.6f : 1.0f,
                flurry ? 1.4f + index * 0.04f : leap ? 0.8f : strike.power == Strike.Power.HEAVY ? 0.9f : 1.15f);
    }

    static void strike(ServerPlayer player, Strike strike, int hint, int impactIndex, int comboId) {
        ServerLevel level = player.serverLevel();
        boolean airSmash = strike.power == Strike.Power.AIR_SMASH;
        boolean dropkick = strike.power == Strike.Power.DROPKICK;
        // Lo que tiene delante del cuerpo y al alcance (no hace falta apuntarle con la mira): uno, o todos en los golpes
        // amplios. El martillazo, hacia donde mira (también abajo). Las mismas reglas que usa tu pantalla
        List<LivingEntity> targets = FistTargets.forStrike(player, strike, impactIndex, hint);

        float damage = damageOf(player, strike);
        // (En los golpes de varios impactos, solo el primero levanta: la voltereta lanza hacia arriba y luego barre)
        float lift = impactIndex > 0 ? 0.0f
                : strike.power == Strike.Power.KICK ? Config.KICK_LAUNCH.get().floatValue() : strike.lift;
        lift *= Config.LIFT_SCALE.get().floatValue();
        DamageSource source = player.damageSources().playerAttack(player);
        List<LivingEntity> hits = new ArrayList<>();
        int now = player.server.getTickCount();
        CURRENT = strike;
        for (LivingEntity target : targets) {
            // La patada deslizante contra uno agachado (o un mob con el escudo levantado): la cubre, no entra (Knockdown.cover)
            if (strike == Strike.SLIDE_KICK && Knockdown.covers(target)) {
                Knockdown.cover(player, target);
                continue;
            }
            boolean wasJuggled = isJuggled(target, now);
            boolean wasDown = Knockdown.isDown(target);
            boolean wasAirborne = !target.onGround();
            if (hit(player, target, source, damage * smallBonus(strike, target) * Knockdown.damageBonus(strike, target),
                    juggleKnockback(strike.knockback, wasJuggled))) {
                hits.add(target);
                Knockdown.afterHit(player, strike, target, wasDown, wasAirborne);
                // La patada deslizante barre las piernas: derriba (Knockdown.sweep)
                if (strike == Strike.SLIDE_KICK) {
                    Knockdown.sweep(player, target);
                }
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
                AirCombo.afterHit(player, target, wasAirborne, now);
                hitEffects(level, target, strike);
            }
        }
        CURRENT = null;
        // La patada voladora abre de golpe la puerta que tenga delante (y alcanza a los que estén junto a ella)
        BlockPos door = dropkick && Config.DOOR_KICK.get() ? kickDoor(player, level, source, damage, hits) : null;
        // Rebote de quien golpea (y sin daño de caída hasta volver al suelo)
        // (Solo el martillazo hace rebotar; la patada voladora solo si se activa en el config)
        boolean diagonal = strike == Strike.DIVE_KICK && (FightState.of(player).diagonalStomp != null);
        // La patada de voltereta que remata un combo: si acierta (en cualquiera de sus dos impactos), al acabar rebota
        boolean finisherBounce = false;
        if (strike == Strike.BACKFLIP_KICK && Strike.isBackflipFinisher(comboId)) {
            int tickNow = player.server.getTickCount();
            if (!hits.isEmpty()) {
                FightState.of(player).backflipHit = tickNow;
            }
            Integer lastHit = FightState.of(player).backflipHit;
            if (impactIndex == strike.impactCount() - 1 && lastHit != null && tickNow - lastHit <= 20) {
                FightState.of(player).backflipHit = null;
                finisherBounce = true;
            }
        }
        if (airSmash || diagonal || finisherBounce || (dropkick && strike != Strike.DIVE_KICK && Config.DROPKICK_BOUNCES.get())) {
            Vec3 from = !hits.isEmpty() ? hits.get(0).position() : door != null ? Vec3.atCenterOf(door)
                    : finisherBounce ? player.position().add(player.getViewVector(1.0f).scale(1.0)) : null;
            if (from != null) {
                bounce(player, strike, from, finisherBounce);
            }
        }
        FightState.of(player).diagonalStomp = null;
        boolean hitSomething = !hits.isEmpty() || door != null;
        player.causeFoodExhaustion(0.1f);
        // Pausa de impacto (los de junto a la puerta van también en "hits")
        if (!hits.isEmpty()) {
            int pause = HitStopTimes.of(strike, impactIndex);
            double height = airSmash ? player.getBbHeight() * 0.3 : StrikeShape.impactHeight(player, strike, impactIndex, hint);
            ServerHitStop.impact(player, hits, pause, HitStopTimes.strength(strike, impactIndex), true, height);
            delay(player, pause);
        }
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

    // Los golpes hacia abajo (tajo al suelo, martillo, barrido bajo, estocada en picado) hacen más daño a los enemigos pequeños
    // o bajos: arañas, slimes pequeños, lepismas, crías...
    static float smallBonus(Strike strike, LivingEntity target) {
        if (!strike.isDownward() || !(target.getBbHeight() <= 1.0f || target.isBaby())) {
            return 1.0f;
        }
        return Config.SMALL_TARGET_BONUS.get().floatValue();
    }

    // Un golpe a un enemigo: daño, y empujón (alejándolo de quien golpea). false si no le hizo nada
    static boolean hit(ServerPlayer player, LivingEntity target, DamageSource source, float damage, float knockback) {
        // Los combos golpean más rápido que la invulnerabilidad de medio segundo que da Minecraft tras un golpe: se quita
        target.invulnerableTime = 0;
        boolean hurt;
        IN_HIT = true;
        try {
            hurt = target.hurt(source, damage);
        } finally {
            IN_HIT = false;
        }
        // (parado con los puños, aunque le entre un poco: como un golpe bloqueado)
        if (!hurt || ServerGuard.chipped(target)) {
            return false;
        }
        // Nadando, tras un dash: el golpe engancha al enemigo (no se empuja ni reacciona mientras lo aguantas)
        boolean hold = false;
        if (Config.WATER_LATCH.get() && target instanceof Mob && !isBoss(target) && player.isInWater()) {
            int now = player.server.getTickCount();
            FightState.Latch latch = FightState.of(player).latch;
            if (latch != null && latch.targetId() == target.getId()) {
                FightState.of(player).latch = new FightState.Latch(latch.targetId(), now, latch.startedAt());
                hold = true;
            } else {
                Integer armed = FightState.of(player).latchArmed;
                if (armed != null && now - armed <= LATCH_ARM_TICKS) {
                    FightState.of(player).latchArmed = null;
                    if (latch != null) {
                        releaseLatch(player);
                    }
                    FightState.of(player).latch = new FightState.Latch(target.getId(), now, now);
                    PacketDistributor.sendToPlayer(player, new LatchPayload(target.getId(), 1));
                    hold = true;
                }
            }
        }
        if (!hold) {
            target.knockback(knockback * Config.KNOCKBACK_SCALE.get().floatValue(), player.getX() - target.getX(), player.getZ() - target.getZ());
            // Para que el empujón se envíe ya a los clientes (también si el golpeado es un jugador)
            target.hurtMarked = true;
        }
        player.setLastHurtMob(target);
        return true;
    }

    // Daño según el golpe, más lo que sume el ataque del jugador por encima del puño normal (Fuerza, por ejemplo). El
    // martillazo suma además según lo que llevaba cayendo
    static float damageOf(ServerPlayer player, Strike strike) {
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
        // Las patadas y pisotones de los remates al suelo, con un arma en la mano: el pie no pega como la espada (solo un poco del extra)
        if (strike.isGroundKick() && !player.getMainHandItem().isEmpty()) {
            bonus = Math.min(bonus, 2.0);
        }
        return (float) (base + bonus);
    }

    // Qué parte de legDamage vale cada golpe del estilo ágil. Patada frontal: rápida, la más floja; barrido bajo: tira al suelo,
    // poco daño; circular: ancha; remate giratorio y patada voladora: el máximo; voltereta: dos impactos de 3,5 (7 en total)
    static double legFactor(Strike strike) {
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

    // La patada voladora contra una puerta (de las que se abren a mano): se abre de golpe con estruendo y astillas, y los
    // que estén junto a ella (a cualquier lado) reciben el golpe y salen empujados. Devuelve dónde está la puerta, o null
    static BlockPos kickDoor(ServerPlayer player, ServerLevel level, DamageSource source, float damage,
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
                // (ni en la zona protegida del punto de aparición ni fuera del borde del mundo)
                if (!(lowerState.getBlock() instanceof DoorBlock) || !level.mayInteract(player, lower)) {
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
                    if (hit(player, target, source, damage, DOOR_KNOCKBACK)) {
                        alreadyHit.add(target);
                        hitEffects(level, target, Strike.DROPKICK);
                    }
                }
                return lower;
            }
        }
        return null;
    }

    // Mientras se hace un golpe nuestro, el empujón que da Minecraft de por sí también se reduce (knockbackScale)
    static boolean IN_HIT;

    // El golpe del jugador que se está repartiendo ahora mismo (null fuera de un golpe): lo mira la esgrima (Fencing)
    static Strike CURRENT;
}
