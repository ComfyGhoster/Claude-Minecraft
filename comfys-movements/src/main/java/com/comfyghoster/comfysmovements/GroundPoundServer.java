package com.comfyghoster.comfysmovements;

import java.util.Map;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;

// EL TRASERO AL SUELO en el servidor, que es quien decide el daño (la caída la mueve el cliente: client/GroundPound):
// - al empezar se apunta a qué altura estaba; al llegar al suelo, cuanto más ha caído, más daño y más lejos salen los de alrededor
// - golpea a monstruos y a jugadores a los que se pueda atacar; a un animal o un aldeano solo si le cae justo encima. Nunca a tus mascotas
// - la caída propia duele menos: nada en caídas pequeñas y la mitad en las grandes, sin el aturdimiento de la caída fuerte
final class GroundPoundServer {
    // Un trasero al suelo sin terminar (cayó al agua, se agarró a algo...) se olvida a los 5 segundos
    private static final int EXPIRE_TICKS = 100;
    // Justo debajo: el golpe entero. Más lejos pierde hasta la mitad
    private static final double DIRECT_HIT = 1.1;
    private static final double HEIGHT = 1.5;
    private static final double PUSH = 0.6;
    private static final double LIFT = 0.1;
    // Bloques de más que se pueden caer sin daño, y la parte del daño que queda a partir de ahí
    private static final float SAFE_BLOCKS = 4.0f;
    private static final float FALL_DAMAGE_KEPT = 0.5f;

    private record Pound(double fromY, int tick) {
    }

    private static final Map<ServerPlayer, Pound> POUNDS = PlayerMaps.create();

    private GroundPoundServer() {
    }

    static void start(ServerPlayer player, int now) {
        POUNDS.put(player, new Pound(player.getY(), now));
        player.causeFoodExhaustion(0.1f);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_NODAMAGE, SoundSource.PLAYERS, 0.6f,
                1.35f);
    }

    private static Pound current(ServerPlayer player) {
        Pound pound = POUNDS.get(player);
        return pound == null || player.server.getTickCount() - pound.tick() > EXPIRE_TICKS ? null : pound;
    }

    // Al tocar el suelo en pleno trasero al suelo: menos daño de caída. false = no estaba haciendo uno
    static boolean softenFall(ServerPlayer player, LivingFallEvent event) {
        if (current(player) == null) {
            return false;
        }
        event.setDistance(Math.max(0.0f, event.getDistance() - SAFE_BLOCKS));
        event.setDamageMultiplier(event.getDamageMultiplier() * FALL_DAMAGE_KEPT);
        return true;
    }

    // El golpe contra el suelo (lo avisa su cliente). false = no había empezado ninguno: no se hace caso
    static boolean land(ServerPlayer player) {
        Pound pound = current(player);
        POUNDS.remove(player);
        if (pound == null) {
            return false;
        }
        double fallen = Math.max(0.0, pound.fromY() - player.getY());
        double strength = Math.min(1.0, fallen / 10.0);
        hurtAround(player, fallen, strength);
        ServerLevel level = player.serverLevel();
        BlockState ground = player.getBlockStateOn();
        if (!ground.isAir()) {
            // Un corro de tierra que salta hacia fuera
            int count = 16 + (int) (16 * strength);
            for (int i = 0; i < count; i++) {
                double angle = i * (Math.PI * 2.0 / count);
                double dx = Math.cos(angle);
                double dz = Math.sin(angle);
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), player.getX() + dx * 0.7, player.getY() + 0.1,
                        player.getZ() + dz * 0.7, 2, 0.1, 0.05, 0.1, 0.15 + 0.1 * strength);
            }
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_BIG_FALL, SoundSource.PLAYERS, 0.9f, 0.75f);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.MACE_SMASH_GROUND, SoundSource.PLAYERS,
                0.6f + 0.4f * (float) strength, 1.1f - 0.2f * (float) strength);
        return true;
    }

    private static void hurtAround(ServerPlayer player, double fallen, double strength) {
        double radius = Config.GROUND_POUND_RADIUS.get();
        double damage = Math.min(Config.GROUND_POUND_MAX_DAMAGE.get(),
                Config.GROUND_POUND_DAMAGE.get() + Config.GROUND_POUND_DAMAGE_PER_BLOCK.get() * fallen);
        for (LivingEntity target : player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(radius, HEIGHT, radius))) {
            Vec3 away = new Vec3(target.getX() - player.getX(), 0.0, target.getZ() - player.getZ());
            double distance = Math.max(0.0, away.length() - target.getBbWidth() * 0.5);
            if (distance > radius || !canHit(player, target, distance) || !player.hasLineOfSight(target)) {
                continue;
            }
            double near = 1.0 - Math.max(0.0, distance - DIRECT_HIT) / Math.max(0.1, radius - DIRECT_HIT) * 0.5;
            if (damage > 0.0 && !target.hurt(player.damageSources().playerAttack(player), (float) (damage * near))) {
                continue;
            }
            Vec3 direction = away.lengthSqr() > 1.0E-4 ? away.normalize() : Vec3.directionFromRotation(0.0f, player.getYRot());
            double push = (PUSH + 0.5 * strength) * near;
            target.knockback(push, -direction.x, -direction.z);
            target.push(0.0, LIFT * near * (1.0 - target.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE)), 0.0);
            target.hurtMarked = true;
        }
    }

    private static boolean canHit(ServerPlayer player, LivingEntity target, double distance) {
        if (target == player || !target.isAlive() || target.isSpectator() || target instanceof ArmorStand || target.isPassengerOfSameVehicle(player)
                || player.isAlliedTo(target) || target instanceof OwnableEntity pet && player.getUUID().equals(pet.getOwnerUUID())) {
            return false;
        }
        if (target instanceof Player other) {
            return player.canHarmPlayer(other);
        }
        return target instanceof Enemy || distance <= DIRECT_HIT * 0.5;
    }
}
