package com.comfyghoster.comfyscombat.client;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import com.comfyghoster.comfyscombat.Config;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

// Lo que se ve y se oye mientras alguien carga el giro (tú o cualquier jugador que tengas cerca), como en Zelda:
// - al quedar listo el giro: un "ding" y un destello en la espada; a partir de ahí, chispas cada poco
// - al quedar listo el gran giro: otro "ding" más agudo con un brillo más fuerte, y chispas más vistosas
// Cada ordenador lo calcula por su cuenta desde que ve empezar la carga, así no hace falta mandar más mensajes
public final class ChargeFx {
    // Cada cuántos ticks salen chispas con el giro listo
    private static final int SPARK_INTERVAL = 3;

    // Jugadores cargando (por su número de entidad) y en qué tick de este reloj empezaron
    private static final Map<Integer, Long> CHARGING = new HashMap<>();
    private static long ticks;

    private ChargeFx() {
    }

    public static void start(Entity player) {
        CHARGING.put(player.getId(), ticks);
    }

    public static void stop(Entity player) {
        CHARGING.remove(player.getId());
    }

    public static void clear() {
        CHARGING.clear();
    }

    // Cada tick (lo llama SpinController)
    static void tick(ClientLevel level) {
        ticks++;
        int spinReady = Config.spinChargeTicks();
        int greatReady = Config.GREAT_SPIN.get() ? Config.greatSpinChargeTicks() : Integer.MAX_VALUE;
        Iterator<Map.Entry<Integer, Long>> iterator = CHARGING.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Integer, Long> entry = iterator.next();
            Entity player = level.getEntity(entry.getKey());
            if (player == null || !player.isAlive()) {
                iterator.remove();
                continue;
            }
            long age = ticks - entry.getValue();
            Vec3 sword = swordPosition(player);
            if (age == spinReady) {
                chime(level, player, 1.6f, false);
                burst(level, sword, ParticleTypes.ELECTRIC_SPARK, 10, 0.25);
            } else if (age == greatReady) {
                chime(level, player, 2.0f, true);
                burst(level, sword, ParticleTypes.END_ROD, 12, 0.3);
                burst(level, sword, ParticleTypes.ELECTRIC_SPARK, 14, 0.35);
            } else if (age > spinReady && age % SPARK_INTERVAL == 0) {
                burst(level, sword, ParticleTypes.ELECTRIC_SPARK, 2, 0.15);
                if (age > greatReady) {
                    burst(level, sword, ParticleTypes.END_ROD, 1, 0.1);
                }
            }
        }
    }

    private static void chime(ClientLevel level, Entity player, float pitch, boolean great) {
        level.playLocalSound(player.getX(), player.getY(), player.getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS,
                0.8f, pitch, false);
        if (great) {
            SoundEvent resonate = SoundEvents.AMETHYST_BLOCK_RESONATE;
            level.playLocalSound(player.getX(), player.getY(), player.getZ(), resonate, SoundSource.PLAYERS, 1.0f, 1.4f, false);
        }
    }

    private static void burst(ClientLevel level, Vec3 at, ParticleOptions particle, int count, double spread) {
        for (int i = 0; i < count; i++) {
            level.addParticle(particle, at.x + (level.random.nextDouble() - 0.5) * spread, at.y + (level.random.nextDouble() - 0.5) * spread,
                    at.z + (level.random.nextDouble() - 0.5) * spread, 0.0, 0.01, 0.0);
        }
    }

    // Más o menos donde queda la espada en la pose de carga: a la derecha del cuerpo, algo por detrás y a media altura
    private static Vec3 swordPosition(Entity player) {
        float yaw = (player instanceof LivingEntity living ? living.yBodyRot : player.getYRot()) * Mth.DEG_TO_RAD;
        Vec3 forward = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
        Vec3 right = new Vec3(-Mth.cos(yaw), 0.0, -Mth.sin(yaw));
        return player.position().add(right.scale(0.55)).add(forward.scale(-0.35)).add(0.0, 0.9, 0.0);
    }
}
