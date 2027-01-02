package com.comfyghoster.comfyscombat;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// LA OLA MONTADA: con el TRIDENTE, soltar la carga EN MOVIMIENTO levanta una gran ola y el jugador la monta un trecho corto. Todo el que pille la ola
// recibe el golpe y cae al suelo, derribado, igual que con la patada baja deslizándose (Knockdown.sweep). Con más marea, la ola es más ancha y más fuerte.
// Aquí, los golpes (servidor). El avance lo mueve el cliente del jugador (client.TideRideClient) y el dibujo es de client.TideFx
@EventBusSubscriber(modid = ComfysCombat.MODID)
public final class TideRide {
    private static final int TICKS = 11;
    private static final int GREAT_TICKS = 16;
    // Lo que tarda en bajarse y rehacerse al acabar
    public static final int LANDING_TICKS = 8;

    private static final class Ride {
        int start;
        boolean great;
        int power;
        float yaw;
        final Set<LivingEntity> hit = new HashSet<>();
    }

    private static final Map<ServerPlayer, Ride> ACTIVE = new WeakHashMap<>();
    // Para las pruebas: {olas, enemigos alcanzados}
    public static final int[] STATS = new int[2];

    private TideRide() {
    }

    public static int ticks(boolean great) {
        return great ? GREAT_TICKS : TICKS;
    }

    // A cada lado del jugador (bloques)
    public static double halfWidth(boolean great, int power) {
        return (great ? 1.9 : 1.5) + 0.12 * power;
    }

    static boolean wants(ServerPlayer player) {
        return Config.TIDE_WAVE.get() && Weapons.isTridentWeapon(player.getMainHandItem());
    }

    static void start(ServerPlayer player, boolean great) {
        Ride ride = new Ride();
        ride.start = player.server.getTickCount();
        ride.great = great;
        ride.power = Tide.take(player);
        ride.yaw = player.getYRot();
        ACTIVE.put(player, ride);
        STATS[0]++;
        player.causeFoodExhaustion(great ? 1.0f : 0.5f);
        player.resetAttackStrengthTicker();
        VoiceCompat.spinAttack(player, great);
        Tide.sendRide(player, ticks(great), halfWidth(great, ride.power), ride.power + (great ? 2 : 0));
        ServerLevel level = player.serverLevel();
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.PLAYERS, 1.0f, great ? 0.7f : 0.85f);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_RIPTIDE_2.value(), SoundSource.PLAYERS, 0.7f, great ? 0.75f : 0.95f);
    }

    static void forget(ServerPlayer player) {
        ACTIVE.remove(player);
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (ACTIVE.isEmpty() || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Ride ride = ACTIVE.get(player);
        if (ride == null) {
            return;
        }
        int age = player.server.getTickCount() - ride.start;
        if (age > ticks(ride.great) + 1 || !player.isAlive() || Downed.isDowned(player) || !Weapons.isTridentWeapon(player.getMainHandItem())) {
            ACTIVE.remove(player);
            return;
        }
        if (age >= 1) {
            sweep(player, ride);
        }
    }

    // La cresta va de un poco detrás del jugador a 2,2 bloques por delante
    private static void sweep(ServerPlayer player, Ride ride) {
        ServerLevel level = player.serverLevel();
        double yaw = Math.toRadians(ride.yaw);
        double fx = -Math.sin(yaw);
        double fz = Math.cos(yaw);
        double half = halfWidth(ride.great, ride.power);
        AABB area = player.getBoundingBox().inflate(3.5, 1.2, 3.5);
        List<LivingEntity> reached = level.getEntitiesOfClass(LivingEntity.class, area, target -> {
            if (ride.hit.contains(target) || !ServerSpin.canHit(player, target)) {
                return false;
            }
            double dx = target.getX() - player.getX();
            double dz = target.getZ() - player.getZ();
            double body = target.getBbWidth() * 0.5;
            double ahead = dx * fx + dz * fz;
            return ahead > -0.8 - body && ahead < 2.2 + body && Math.abs(dx * fz - dz * fx) < half + body && player.hasLineOfSight(target);
        });
        float multiplier = (float) ((ride.great ? Config.GREAT_SPIN_DAMAGE_MULTIPLIER.get() : Config.SPIN_DAMAGE_MULTIPLIER.get())
                * Config.TRIDENT_DAMAGE_MULTIPLIER.get() * (1.0 + ride.power * Config.TIDE_DAMAGE_PER_LEVEL.get()));
        for (LivingEntity target : reached) {
            ride.hit.add(target);
            if (!target.hurt(player.damageSources().playerAttack(player), (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE) * multiplier)) {
                continue;
            }
            STATS[1]++;
            target.clearFire();
            // (lo arrolla hacia delante y algo a un lado, y lo tira)
            if (!(target instanceof Player) && !ServerFists.isBoss(target)) {
                double resist = 1.0 - Math.min(1.0, target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
                double across = Math.signum((target.getX() - player.getX()) * fz - (target.getZ() - player.getZ()) * fx);
                target.setDeltaMovement((fx * 0.55 + fz * across * 0.22) * resist, 0.22 * resist, (fz * 0.55 - fx * across * 0.22) * resist);
                target.hasImpulse = true;
                target.hurtMarked = true;
            }
            Knockdown.sweep(player, target);
            level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.PLAYER_SPLASH, SoundSource.PLAYERS, 0.8f, 0.9f);
            player.getMainHandItem().hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        }
    }
}
