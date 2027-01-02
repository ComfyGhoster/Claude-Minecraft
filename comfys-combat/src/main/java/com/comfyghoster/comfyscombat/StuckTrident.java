package com.comfyghoster.comfyscombat;

import java.util.function.Predicate;

import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

// EL TRIDENTE CLAVADO (lo que ThrownTridentMixin le añade al tridente lanzado de Minecraft): en un techo o en una pared aguanta un rato
// (tridentStuckSeconds), al final empieza a temblar y se suelta, y cae hasta clavarse en el suelo. Un mazo lanzado que le dé lo tira antes.
// En el suelo se queda como siempre. Todo lo decide el servidor: lo ven igual todos los jugadores
public interface StuckTrident {
    // Lo que tiembla antes de soltarse (ticks)
    int WARN_TICKS = 50;
    // Lo que mide el asta desde la punta (bloques)
    double SHAFT = 1.7;

    // ¿Lleva contorno? (lo pone MaceFx al arrancar el cliente: el tridente propio)
    final class Glow {
        public static Predicate<ThrownTrident> client = trident -> false;

        private Glow() {
        }
    }

    // ¿Está clavado? / en qué cara del bloque (null = no se sabe)
    boolean comfyscombat$stuck();

    Direction comfyscombat$face();

    // ¿Lo lanzó este jugador? (vale también en el cliente y tras reaparecer)
    boolean comfyscombat$isOf(Player player);

    // Se suelta y sale con esa velocidad
    void comfyscombat$release(Vec3 velocity);

    // (cliente) lo que manda el servidor, y lo que tiembla ahora: grados y cuánto se ha descolgado
    void comfyscombat$onPayload(TridentPayload payload);

    float comfyscombat$wobble(float partialTick);

    float comfyscombat$droop(float partialTick);

    // ¿Clavado donde no se llega? (techo o pared)
    static boolean hanging(ThrownTrident trident) {
        StuckTrident stuck = (StuckTrident) trident;
        return stuck.comfyscombat$stuck() && stuck.comfyscombat$face() != Direction.UP;
    }

    // El otro extremo del asta
    static Vec3 tail(ThrownTrident trident) {
        double yaw = Math.toRadians(trident.getYRot());
        double pitch = Math.toRadians(trident.getXRot());
        Vec3 tip = new Vec3(Math.sin(yaw) * Math.cos(pitch), Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
        return trident.position().subtract(tip.scale(SHAFT));
    }

    // Un mazo lanzado que pasa de "from" a "to": tira los tridentes colgados que toque. true = le ha dado a alguno
    static boolean knock(ServerLevel level, Vec3 from, Vec3 to, Vec3 velocity) {
        boolean any = false;
        for (ThrownTrident trident : level.getEntitiesOfClass(ThrownTrident.class, new AABB(from, to).inflate(3.0), StuckTrident::hanging)) {
            AABB shaft = new AABB(trident.position(), tail(trident)).inflate(0.75);
            if (!shaft.contains(from) && shaft.clip(from, to).isEmpty()) {
                continue;
            }
            any = true;
            ((StuckTrident) trident).comfyscombat$release(velocity.scale(0.18));
            level.playSound(null, trident.blockPosition(), SoundEvents.TRIDENT_HIT_GROUND, SoundSource.PLAYERS, 1.2f, 0.7f);
            level.playSound(null, trident.blockPosition(), SoundEvents.MACE_SMASH_AIR, SoundSource.PLAYERS, 0.9f, 1.3f);
            Vec3 mid = trident.position().lerp(tail(trident), 0.4);
            level.sendParticles(ParticleTypes.CRIT, mid.x, mid.y, mid.z, 14, 0.25, 0.25, 0.25, 0.35);
            crumbs(level, trident, 14);
        }
        return any;
    }

    // Migas del bloque en el que está clavado
    static void crumbs(ServerLevel level, ThrownTrident trident, int count) {
        Direction face = ((StuckTrident) trident).comfyscombat$face();
        if (face == null) {
            return;
        }
        Vec3 at = trident.position();
        BlockState block = level.getBlockState(net.minecraft.core.BlockPos.containing(at.subtract(Vec3.atLowerCornerOf(face.getNormal()).scale(0.3))));
        if (!block.isAir()) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, block), at.x, at.y, at.z, count, 0.1, 0.1, 0.1, 0.05);
        }
    }

    static void send(ThrownTrident trident, boolean loose, Vec3 velocity) {
        PacketDistributor.sendToPlayersTrackingEntity(trident, new TridentPayload(trident.getId(), loose, trident.position(), velocity));
    }
}
