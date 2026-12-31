package com.comfyghoster.comfyscombat;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// EL DERRIBO DE LA PATADA DESLIZANTE y lo que gira a su alrededor (en el servidor; las preguntas de "¿está tirado?" valen en los dos lados):
// - la barrida DERRIBA: a un jugador, un derribo corto de espaldas (Tumble.sweep); a un mob de tamaño normal, lo tumba un momento
//   (mobKnockdownSeconds): ni anda ni ataca, se ve tirado (client.KnockdownClient) y se levanta. Los jefes y los mobs muy grandes (gólem,
//   devastador, warden...) solo se tambalean. Después, un rato sin poder volver a ser barrido (knockdownImmuneSeconds)
// - AGACHADO se CUBRE: un jugador agachado cuando le llega la patada no cae ni recibe daño; la patada se frena y el que la dio queda
//   expuesto un instante (Openings.SWEEP_COVERED): hay lectura y contraataque. Los mobs con el escudo levantado también la cubren
// - los REMATES AL SUELO (Strike.isGroundFinisher) hacen más daño al que está tirado; al que está de pie le dan en las piernas y lo frenan
// - los LANZADORES (Strike.isLauncher) hacen más daño al que ya está en el aire (antiaéreo) y levantan al tirado (se acaba su derribo)
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class Knockdown {
    // Mobs tirados (hasta qué tick) y hasta cuándo no se les puede volver a barrir
    private static final Map<LivingEntity, Integer> DOWN = new WeakHashMap<>();
    private static final Map<LivingEntity, Integer> IMMUNE = new WeakHashMap<>();
    // Para las pruebas: {mobs tumbados, tambaleos de grandes, barridas cubiertas, remates a tirados, golpes bajos a de pie, antiaéreos}
    public static final int[] STATS = new int[6];
    // En el cliente, si un MOB que se ve está tirado lo dice client.KnockdownClient (por número de entidad)
    private static volatile java.util.function.IntPredicate clientDown = id -> false;

    private Knockdown() {
    }

    // (lo llama ComfysCombatClient al arrancar el cliente)
    public static void setClientDown(java.util.function.IntPredicate down) {
        clientDown = down;
    }

    static int now(LivingEntity entity) {
        return entity.getServer() != null ? entity.getServer().getTickCount() : 0;
    }

    // ¿Está tirado (o cayendo al suelo derribado)? Jugadores: el derribo (Tumble.isVulnerable). Mobs: barridos por la patada
    public static boolean isDown(LivingEntity entity) {
        if (entity == null || !entity.isAlive()) {
            return false;
        }
        if (entity instanceof Player player) {
            return Tumble.isVulnerable(player);
        }
        if (entity.level().isClientSide) {
            return clientDown.test(entity.getId());
        }
        Integer until = DOWN.get(entity);
        return until != null && now(entity) <= until;
    }

    // ---- La barrida
    // ¿Cubre "target" la patada deslizante? Un jugador agachado en el suelo, o un mob con el escudo levantado
    public static boolean covers(LivingEntity target) {
        if (!Config.SLIDE_KICK_CROUCH_DODGE.get()) {
            return false;
        }
        if (target instanceof Player player) {
            return (player.isShiftKeyDown() || player.isCrouching()) && player.onGround() && !Tumble.isTumbling(player)
                    && !Downed.isDowned(player);
        }
        return target instanceof Mob && target.isBlocking();
    }

    // ¡Cubierto! La patada no entra: rebota y se frena, y el atacante queda expuesto
    public static void cover(ServerPlayer attacker, LivingEntity defender) {
        STATS[2]++;
        ServerLevel level = attacker.serverLevel();
        Vec3 at = defender.position().add(attacker.position()).scale(0.5).add(0.0, 0.35, 0.0);
        level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 14, 0.25, 0.15, 0.25, 0.35);
        level.sendParticles(ParticleTypes.CLOUD, at.x, at.y - 0.25, at.z, 8, 0.3, 0.02, 0.3, 0.03);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.0f, 1.25f);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.PLAYER_ATTACK_NODAMAGE, SoundSource.PLAYERS, 1.0f, 0.8f);
        // La patada se frena en seco y rebota un poco hacia atrás
        Vec3 back = attacker.position().subtract(defender.position());
        back = new Vec3(back.x, 0.0, back.z);
        back = back.lengthSqr() < 1.0E-4 ? Vec3.ZERO : back.normalize().scale(0.25);
        attacker.setDeltaMovement(back.x, Math.max(attacker.getDeltaMovement().y, 0.0), back.z);
        attacker.hurtMarked = true;
        int ticks = Config.toTicks(Config.SLIDE_KICK_COVER_OPEN_SECONDS.get());
        if (ticks > 0 && Config.SLIDE_KICK_COVER_OPEN_SECONDS.get() > 0.0) {
            Openings.open(attacker, defender, ticks, Config.SLIDE_KICK_COVER_BONUS.get().floatValue(), Openings.SWEEP_COVERED);
        }
        if (defender instanceof ServerPlayer defending) {
            defending.displayClientMessage(Component.translatable("comfyscombat.sweep.covered"), true);
        }
        attacker.displayClientMessage(Component.translatable("comfyscombat.sweep.blocked"), true);
    }

    // La patada deslizante acertó a "target": lo derriba (si se puede)
    public static void sweep(ServerPlayer attacker, LivingEntity target) {
        if (!Config.SLIDE_KICK_KNOCKDOWN.get() || !target.isAlive()) {
            return;
        }
        if (target instanceof ServerPlayer victim) {
            if (Tumble.sweep(victim, attacker.position())) {
                dust(victim);
            }
            return;
        }
        knockDown(target, attacker);
    }

    // Un mazazo que DERRIBA (el vertical, el golpe al suelo, el remate, el azote cargado al caer): igual que la barrida, pero con su opción
    public static void smash(ServerPlayer attacker, LivingEntity target) {
        if (!Config.MACE_KNOCKDOWN.get() || !target.isAlive()) {
            return;
        }
        if (target instanceof ServerPlayer victim) {
            if (Tumble.sweep(victim, attacker.position())) {
                dust(victim);
            }
            return;
        }
        knockDown(target, attacker);
    }

    // ¿Es tan grande o tan importante que una barrida no lo tumba?
    static boolean tooBig(LivingEntity entity) {
        EntityType<?> type = entity.getType();
        return type.is(Tags.EntityTypes.BOSSES) || type == EntityType.WITHER || type == EntityType.ENDER_DRAGON || type == EntityType.WARDEN
                || type == EntityType.IRON_GOLEM || type == EntityType.RAVAGER || type == EntityType.ELDER_GUARDIAN
                || type == EntityType.GHAST || entity.getBbWidth() > 1.4f || entity.getBbHeight() > 3.0f;
    }

    static void knockDown(LivingEntity mob, ServerPlayer by) {
        ServerLevel level = (ServerLevel) mob.level();
        int now = now(mob);
        if (tooBig(mob)) {
            // Solo se tambalea: un instante aturdido y un crujido
            STATS[1]++;
            if (mob instanceof Mob m) {
                m.addEffect(new MobEffectInstance(ModEffects.STUNNED, 8, 0, false, false, false));
            }
            level.sendParticles(ParticleTypes.CRIT, mob.getX(), mob.getY() + 0.4, mob.getZ(), 8, 0.4, 0.1, 0.4, 0.2);
            level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 0.9f, 0.6f);
            return;
        }
        if (IMMUNE.getOrDefault(mob, 0) > now || isDown(mob)) {
            return;
        }
        int ticks = Config.toTicks(Config.MOB_KNOCKDOWN_SECONDS.get());
        DOWN.put(mob, now + ticks);
        IMMUNE.put(mob, now + ticks + Config.toTicks(Config.KNOCKDOWN_IMMUNE_SECONDS.get()));
        STATS[0]++;
        if (mob instanceof Mob m) {
            // Tirado: ni anda ni ataca (el aturdido de Combat ya para la IA, los arcos y los creepers)
            m.addEffect(new MobEffectInstance(ModEffects.STUNNED, ticks, 0, false, false, false));
            m.getNavigation().stop();
            if (m.isUsingItem()) {
                m.stopUsingItem();
            }
        }
        // Cae de espaldas, hacia donde lo empujó la patada
        Vec3 away = mob.position().subtract(by.position());
        float yaw = (float) (Mth.atan2(-away.x, away.z) * Mth.RAD_TO_DEG);
        dust(mob);
        PacketDistributor.sendToPlayersTrackingEntity(mob, new KnockdownPayload(mob.getId(), ticks, yaw, KnockdownPayload.BACK));
    }

    // El golpe contra el suelo: polvo del bloque y un golpe seco
    static void dust(LivingEntity entity) {
        ServerLevel level = (ServerLevel) entity.level();
        BlockPos below = entity.blockPosition().below();
        BlockState state = level.getBlockState(below);
        if (!state.isAir()) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), entity.getX(), entity.getY() + 0.1, entity.getZ(), 22,
                    0.45, 0.05, 0.45, 0.12);
        }
        level.sendParticles(ParticleTypes.CLOUD, entity.getX(), entity.getY() + 0.1, entity.getZ(), 6, 0.4, 0.02, 0.4, 0.03);
        level.playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.PLAYER_BIG_FALL, SoundSource.PLAYERS, 1.0f, 0.8f);
        level.playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 0.8f, 0.6f);
    }

    // Se acaba el derribo de un mob antes de tiempo (un lanzador lo levanta del suelo)
    public static void end(LivingEntity mob) {
        if (DOWN.remove(mob) == null) {
            return;
        }
        if (mob instanceof Mob m) {
            m.removeEffect(ModEffects.STUNNED);
        }
        PacketDistributor.sendToPlayersTrackingEntity(mob, new KnockdownPayload(mob.getId(), 0, 0.0f, KnockdownPayload.BACK));
    }

    // Estrellado contra el suelo desde el aire (AirCombo): tirado en forma de estrella, aunque se le acabe de derribar
    static void star(LivingEntity mob, float yaw) {
        int ticks = Config.toTicks(Config.MOB_KNOCKDOWN_SECONDS.get()) + AirCombo.BOUNCE_TICKS;
        DOWN.put(mob, now(mob) + ticks);
        IMMUNE.put(mob, now(mob) + ticks + Config.toTicks(Config.KNOCKDOWN_IMMUNE_SECONDS.get()));
        mob.removeEffect(ModEffects.STUNNED);
        mob.addEffect(new MobEffectInstance(ModEffects.STUNNED, ticks, 0, false, false, false));
        PacketDistributor.sendToPlayersTrackingEntity(mob, new KnockdownPayload(mob.getId(), ticks, yaw, KnockdownPayload.STAR));
    }

    // Cayó al agua: ni se estrella ni sigue con la postura
    static void starEnd(LivingEntity mob) {
        mob.removeEffect(ModEffects.STUNNED);
        PacketDistributor.sendToPlayersTrackingEntity(mob, new KnockdownPayload(mob.getId(), 0, 0.0f, KnockdownPayload.BACK));
    }

    // Tirado, el mob tampoco gira ni se hincha (el aturdido ya lo para; esto, por si otro mod le da prisa)
    @SubscribeEvent
    static void onEntityTick(EntityTickEvent.Pre event) {
        if (DOWN.isEmpty() || !(event.getEntity() instanceof Mob mob) || mob.level().isClientSide) {
            return;
        }
        Integer until = DOWN.get(mob);
        if (until == null) {
            return;
        }
        if (now(mob) > until || !mob.isAlive()) {
            DOWN.remove(mob);
            return;
        }
        mob.getNavigation().stop();
        if (mob instanceof Creeper creeper) {
            creeper.setSwellDir(-1);
        }
        Vec3 m = mob.getDeltaMovement();
        mob.setDeltaMovement(m.x * 0.6, m.y, m.z * 0.6);
    }

    // ---- Remates al suelo y lanzadores
    // Multiplicador de daño: remate a un tirado, o lanzador contra uno que está en el aire
    public static float damageBonus(Strike strike, LivingEntity target) {
        if (strike.isGroundFinisher() && isDown(target)) {
            return Config.GROUND_FINISHER_MULTIPLIER.get().floatValue();
        }
        if (strike.isLauncher() && !target.onGround() && !isDown(target) && !target.isInWater()) {
            return Config.LAUNCHER_ANTI_AIR_MULTIPLIER.get().floatValue();
        }
        return 1.0f;
    }

    // Después de acertar: el remate a un tirado levanta polvo; al que está de pie le da en las piernas (lento). El lanzador levanta al tirado
    public static void afterHit(ServerPlayer player, Strike strike, LivingEntity target, boolean wasDown, boolean wasAirborne) {
        if (strike.isGroundFinisher()) {
            if (wasDown) {
                STATS[3]++;
                ServerLevel level = player.serverLevel();
                BlockState state = level.getBlockState(target.blockPosition().below());
                if (!state.isAir()) {
                    level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), target.getX(), target.getY() + 0.15, target.getZ(),
                            14, 0.35, 0.05, 0.35, 0.1);
                }
                level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.9f,
                        0.7f);
            } else if (Config.GROUND_LOW_SLOW_SECONDS.get() > 0.0) {
                STATS[4]++;
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, Config.toTicks(Config.GROUND_LOW_SLOW_SECONDS.get()), 1,
                        false, true, true), player);
            }
        }
        if (strike.isLauncher()) {
            if (wasAirborne && !wasDown) {
                STATS[5]++;
            }
            if (wasDown && !(target instanceof Player)) {
                end(target);
            }
        }
    }

    // (para las pruebas)
    public static void devKnockDown(LivingEntity mob, ServerPlayer by) {
        IMMUNE.remove(mob);
        DOWN.remove(mob);
        knockDown(mob, by);
    }

    public static void devReset() {
        DOWN.clear();
        IMMUNE.clear();
        java.util.Arrays.fill(STATS, 0);
    }
}
