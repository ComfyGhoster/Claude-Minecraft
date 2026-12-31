package com.comfyghoster.comfyscombat;

import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

// LOS COMBOS AÉREOS, en el servidor. El remate manda según la mirada:
// - ARRIBA: el enemigo sale alto y se queda un momento suspendido, para seguirlo (client.AirComboClient salta hasta él)
// - los golpes del combo aéreo lo mantienen suspendido delante del jugador; el remate mirando al frente lo despide de lado
// - ABAJO: cae en picado, se estrella en forma de estrella, rebota y levanta polvo (Knockdown.star)
// Los jefes y los mobs enormes no se dejan llevar
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class AirCombo {
    // Suspendido: quién lo sostiene (null = solo flota donde llegó) y hasta cuándo
    private record Hang(ServerPlayer holder, int until) {
    }

    // Cayendo en picado: quién lo tiró, desde cuándo, y (ya en el suelo) cuándo cae de su rebote (-1 = aún cae)
    private record Slam(ServerPlayer by, int since, int bounceAt) {
    }

    private static final Map<LivingEntity, Hang> HANG = new WeakHashMap<>();
    private static final Map<LivingEntity, Slam> SLAM = new WeakHashMap<>();
    // Cuántas veces seguidas se le ha mandado hacia arriba sin tocar el suelo
    private static final Map<LivingEntity, Integer> CHAIN = new WeakHashMap<>();
    private static final int LAUNCH_HANG_TICKS = 50;
    private static final int HIT_HANG_TICKS = 26;
    private static final double SLAM_SPEED = -1.35;
    // Lo que tarda en volver a tocar el suelo tras el rebote (lo dibuja client.KnockdownClient)
    public static final int BOUNCE_TICKS = 9;
    // (en pantalla los mobs van un par de ticks por detrás del servidor: el rebote espera a que se le vea llegar al suelo)
    public static final int SCREEN_DELAY = 2;
    // El combo del golpe que se está dando (lo pone ServerFists)
    static int combo = -1;
    static int step;
    // Para las pruebas: {mandados arriba, golpes que suspenden, estrellados, aterrizajes}
    public static final int[] STATS = new int[4];

    private AirCombo() {
    }

    // Después de un golpe que acertó (con su empujón y su lanzamiento ya aplicados: esto los cambia)
    static void afterHit(ServerPlayer player, LivingEntity target, boolean wasAirborne, int now) {
        Combo current = Combo.byId(combo);
        if (current == null || !Config.AIR_COMBOS.get() || ServerFists.isBoss(target) || Knockdown.tooBig(target)) {
            return;
        }
        if (current.sendsUp(step)) {
            int chain = wasAirborne ? CHAIN.getOrDefault(target, 0) + 1 : 1;
            if (chain > Config.AIR_COMBO_MAX_LAUNCHES.get()) {
                return;
            }
            CHAIN.put(target, chain);
            STATS[0]++;
            // (en el aire, algo menos: ya está alto)
            double up = Config.AIR_LAUNCH_SPEED.get() * (wasAirborne ? 0.8 : 1.0);
            push(target, new Vec3(0.0, up, 0.0));
            hang(target, null, now + LAUNCH_HANG_TICKS);
            air(player);
        } else if (current.isSkyfight() && wasAirborne) {
            air(player);
            if (current.isLast(step)) {
                HANG.remove(target);
                Vec3 look = flatLook(player);
                push(target, new Vec3(look.x * 0.95, 0.28, look.z * 0.95));
            } else {
                STATS[1]++;
                push(target, Vec3.ZERO);
                hang(target, player, now + HIT_HANG_TICKS);
            }
        } else if (current.isSpike() && wasAirborne) {
            STATS[2]++;
            air(player);
            HANG.remove(target);
            Juggle.JUGGLED.remove(target);
            Vec3 look = flatLook(player);
            if (target instanceof ServerPlayer victim) {
                Tumble.launchUp(victim, player.position(), 0.15, SLAM_SPEED);
            } else {
                push(target, new Vec3(look.x * 0.12, SLAM_SPEED, look.z * 0.12));
                stun(target, 60);
                PacketDistributor.sendToPlayersTrackingEntity(target, new KnockdownPayload(target.getId(), 60, yaw(look), KnockdownPayload.STAR_FALL));
            }
            SLAM.put(target, new Slam(player, now, -1));
            player.serverLevel().playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0f, 0.6f);
        }
    }

    // ¿Está suspendido o cayendo en picado? No se puede defender
    public static boolean helpless(LivingEntity entity) {
        return HANG.containsKey(entity) || SLAM.containsKey(entity);
    }

    // Cualquier mob lanzado por los aires está en desventaja: el escudo no le para nada...
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onShieldBlock(LivingShieldBlockEvent event) {
        if (event.getEntity() instanceof Mob mob && helpless(mob)) {
            event.setBlocked(false);
        }
    }

    // ...y tampoco puede pegar cuerpo a cuerpo (un golpe que ya tenía a medias al salir lanzado)
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getSource().getDirectEntity() instanceof Mob mob && helpless(mob)) {
            event.setCanceled(true);
        }
    }

    // Quien pelea en el aire no se hace daño al bajar
    private static void air(ServerPlayer player) {
        if (!player.onGround()) {
            ServerFists.markSafeLanding(player);
        }
    }

    private static void push(LivingEntity target, Vec3 motion) {
        target.setDeltaMovement(motion);
        target.hasImpulse = true;
        target.hurtMarked = true;
        target.resetFallDistance();
    }

    private static void hang(LivingEntity target, ServerPlayer holder, int until) {
        HANG.put(target, new Hang(holder, until));
        stun(target, until - Knockdown.now(target));
    }

    private static void stun(LivingEntity target, int ticks) {
        if (target instanceof Mob mob) {
            // (suelta el escudo o el arco que estuviera usando)
            mob.stopUsingItem();
            target.addEffect(new MobEffectInstance(ModEffects.STUNNED, ticks, 0, false, false, false));
        }
    }

    private static Vec3 flatLook(ServerPlayer player) {
        double yaw = Math.toRadians(player.getYRot());
        return new Vec3(-Math.sin(yaw), 0.0, Math.cos(yaw));
    }

    private static float yaw(Vec3 away) {
        return (float) (Mth.atan2(-away.x, away.z) * Mth.RAD_TO_DEG);
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post event) {
        int now = event.getServer().getTickCount();
        for (Iterator<Map.Entry<LivingEntity, Hang>> it = HANG.entrySet().iterator(); it.hasNext();) {
            Map.Entry<LivingEntity, Hang> entry = it.next();
            LivingEntity target = entry.getKey();
            Hang hang = entry.getValue();
            if (!target.isAlive() || now > hang.until || target.isInWater()) {
                it.remove();
                if (target instanceof Mob && target.isAlive()) {
                    target.removeEffect(ModEffects.STUNNED);
                }
                continue;
            }
            target.resetFallDistance();
            Vec3 motion = target.getDeltaMovement();
            ServerPlayer holder = hang.holder;
            if (holder != null && holder.isAlive() && !holder.onGround() && holder.level() == target.level() && !(target instanceof ServerPlayer)) {
                // Delante del jugador y a su altura, llevado con suavidad
                double away = 1.0 + (holder.getBbWidth() + target.getBbWidth()) * 0.5;
                Vec3 to = holder.position().add(flatLook(holder).scale(away)).subtract(target.position()).scale(0.3);
                target.setDeltaMovement(to.lengthSqr() > 0.16 ? to.normalize().scale(0.4) : to);
            } else if (motion.y < 0.03) {
                // Arriba del todo: flota, bajando muy despacio
                target.setDeltaMovement(motion.x * 0.8, -0.015, motion.z * 0.8);
            }
            target.hasImpulse = true;
        }
        for (Iterator<Map.Entry<LivingEntity, Slam>> it = SLAM.entrySet().iterator(); it.hasNext();) {
            Map.Entry<LivingEntity, Slam> entry = it.next();
            LivingEntity target = entry.getKey();
            Slam slam = entry.getValue();
            if (!target.isAlive() || now - slam.since > 100) {
                it.remove();
            } else if (slam.bounceAt >= 0) {
                if (now >= slam.bounceAt) {
                    dust(target, 0.5);
                    it.remove();
                }
            } else if (target.onGround() && now - slam.since > 1) {
                entry.setValue(new Slam(slam.by, slam.since, now + BOUNCE_TICKS + SCREEN_DELAY));
                land(slam.by, target);
            } else if (target.isInWater()) {
                it.remove();
                Knockdown.starEnd(target);
            } else {
                target.resetFallDistance();
            }
        }
        CHAIN.keySet().removeIf(target -> !target.isAlive() || target.onGround() && !HANG.containsKey(target));
    }

    // Se estrella: polvo, golpe seco, daño y tendido en forma de estrella
    private static void land(ServerPlayer by, LivingEntity target) {
        STATS[3]++;
        dust(target, 1.0);
        float damage = Config.AIR_SLAM_DAMAGE.get().floatValue();
        if (damage > 0.0f) {
            target.invulnerableTime = 0;
            target.hurt(by.damageSources().playerAttack(by), damage);
            // (sin el empujón de Minecraft: se queda clavado donde cayó)
            target.setDeltaMovement(Vec3.ZERO);
        }
        if (target.isAlive() && !(target instanceof ServerPlayer)) {
            Knockdown.star(target, yaw(target.position().subtract(by.position())));
        }
    }

    // Una corona de polvo del bloque que sale hacia fuera a ras de suelo
    private static void dust(LivingEntity target, double strength) {
        ServerLevel level = (ServerLevel) target.level();
        BlockState state = level.getBlockState(target.blockPosition().below());
        int count = (int) (28 * strength);
        for (int i = 0; i < count; i++) {
            double angle = Math.PI * 2.0 * i / count;
            double dx = Math.cos(angle);
            double dz = Math.sin(angle);
            // (con cantidad 0, los tres números son la velocidad)
            level.sendParticles(i % 4 == 0 ? ParticleTypes.CAMPFIRE_COSY_SMOKE : ParticleTypes.POOF, target.getX() + dx * 0.5, target.getY() + 0.12, target.getZ() + dz * 0.5,
                    0, dx, 0.12, dz, (i % 4 == 0 ? 0.07 : 0.28) * strength);
        }
        if (!state.isAir()) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), target.getX(), target.getY() + 0.15, target.getZ(),
                    (int) (60 * strength), 0.7, 0.1, 0.7, 0.25);
        }
        level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.PLAYER_BIG_FALL, SoundSource.PLAYERS, (float) strength, 0.6f);
        if (strength >= 1.0) {
            level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.MACE_SMASH_GROUND, SoundSource.PLAYERS, 0.8f, 0.9f);
        }
    }
}
