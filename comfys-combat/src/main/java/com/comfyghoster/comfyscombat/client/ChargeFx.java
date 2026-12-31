package com.comfyghoster.comfyscombat.client;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import com.comfyghoster.comfyscombat.Config;

import net.minecraft.client.Minecraft;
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
// - mientras carga: el sonido de recarga (ChargeSound) y un AURA de hilos de aire que giran alrededor del cuerpo y suben (las
//   mismas estelas HD de los golpes): tenue y blanca al principio, cada vez más visible
// - al quedar listo el giro: un "ding" y un destello en la espada; el aura se vuelve azul y más intensa, y (si hay gran giro)
//   vuelve a sonar la recarga, hasta él
// - al quedar listo el gran giro: otro "ding" más agudo con un brillo más fuerte; el aura se vuelve dorada
// Cada ordenador lo calcula por su cuenta desde que ve empezar la carga, así no hace falta mandar más mensajes
public final class ChargeFx {
    // Cada cuántos ticks salen chispas con el giro listo
    private static final int SPARK_INTERVAL = 3;
    // Colores del aura: cargando (blanco azulado), giro listo (azul) y gran giro listo (dorado)
    private static final int[] AURA_CHARGING = { 165, 205, 255 };
    private static final int[] AURA_READY = { 70, 160, 255 };
    private static final int[] AURA_GREAT = { 255, 165, 35 };
    // Radio del aura alrededor del cuerpo (bloques) y alturas entre las que salen los hilos
    private static final double AURA_RADIUS = 0.75;
    private static final double AURA_LOW = 0.1;
    private static final double AURA_HIGH = 1.8;
    // En primera persona el aura propia va más tenue y solo por abajo (si no, taparía la vista)
    private static final double FIRST_PERSON_HIGH = 0.8;
    private static final float FIRST_PERSON_ALPHA = 0.45f;

    // Jugadores cargando (por su número de entidad) y en qué tick de este reloj empezaron
    private static final Map<Integer, Long> CHARGING = new HashMap<>();
    private static long ticks;

    private ChargeFx() {
    }

    public static void start(Entity player) {
        CHARGING.put(player.getId(), ticks);
        ChargeSound.start(player, Config.spinChargeTicks() / 20.0);
    }

    public static void stop(Entity player) {
        CHARGING.remove(player.getId());
        ChargeSound.stop(player);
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
                ChargeSound.stop(entry.getKey());
                continue;
            }
            long age = ticks - entry.getValue();
            Vec3 sword = swordPosition(player);
            if (age == spinReady) {
                chime(level, player, 1.6f, false);
                burst(level, sword, ParticleTypes.ELECTRIC_SPARK, 10, 0.25);
                aura(player, AURA_READY, 0.9f, 6, true);
                // Sigue cargando hacia el gran giro: otra recarga, que dura lo que falta para él
                if (greatReady != Integer.MAX_VALUE) {
                    ChargeSound.start(player, (greatReady - spinReady) / 20.0);
                }
            } else if (age == greatReady) {
                chime(level, player, 2.0f, true);
                burst(level, sword, ParticleTypes.END_ROD, 12, 0.3);
                burst(level, sword, ParticleTypes.ELECTRIC_SPARK, 14, 0.35);
                aura(player, AURA_GREAT, 1.0f, 8, true);
            } else if (age > spinReady && age % SPARK_INTERVAL == 0) {
                burst(level, sword, ParticleTypes.ELECTRIC_SPARK, 2, 0.15);
                if (age > greatReady) {
                    burst(level, sword, ParticleTypes.END_ROD, 1, 0.1);
                }
            }
            updateAura(player, age, spinReady, greatReady);
        }
    }

    // El aura de cada tick: más hilos, más visibles y de otro color según lo cargado
    private static void updateAura(Entity player, long age, int spinReady, int greatReady) {
        if (!Config.CHARGE_AURA.get()) {
            return;
        }
        if (age >= greatReady) {
            aura(player, AURA_GREAT, 1.0f, 7, true);
        } else if (age >= spinReady) {
            aura(player, AURA_READY, 0.95f, 5, true);
        } else {
            float progress = Mth.clamp((float) age / Math.max(1, spinReady), 0.0f, 1.0f);
            aura(player, AURA_CHARGING, 0.4f + 0.5f * progress, 2 + (int) (3 * progress), progress > 0.3f);
        }
    }

    // El aura blanca es la del cuerpo a cuerpo; con espada es de colores (azul el giro, dorado el gran giro)
    private static final int[] AURA_FIST = { 235, 240, 250 };

    private static boolean sword(Entity player) {
        return player instanceof LivingEntity living
                && com.comfyghoster.comfyscombat.Fists.kindOf(living.getMainHandItem()) == com.comfyghoster.comfyscombat.Strike.Kind.SWORD;
    }

    // El color de las estelas del giro con espada (el mismo que el aura de lo cargado)
    static int[] swordSpinColor(boolean great) {
        return great ? AURA_GREAT : AURA_READY;
    }

    // "count" hilos del aura alrededor del jugador (el primero, una estela algo más gruesa si "streak")
    private static void aura(Entity player, int[] color, float alpha, int count, boolean streak) {
        if (!Config.CHARGE_AURA.get()) {
            return;
        }
        if (!sword(player)) {
            color = AURA_FIST;
        }
        Minecraft mc = Minecraft.getInstance();
        boolean firstPerson = player == mc.player && mc.options.getCameraType().isFirstPerson();
        double high = firstPerson ? FIRST_PERSON_HIGH : AURA_HIGH;
        float shown = firstPerson ? alpha * FIRST_PERSON_ALPHA : alpha;
        for (int i = 0; i < count; i++) {
            double height = AURA_LOW + player.level().random.nextDouble() * (high - AURA_LOW);
            // Un tornado: más ancho arriba que abajo
            double radius = AURA_RADIUS * (0.55 + 0.9 * (height - AURA_LOW) / (AURA_HIGH - AURA_LOW)) + player.level().random.nextDouble() * 0.3;
            // (la mitad, estelas gruesas; la otra mitad, hilos finos)
            SwingTrails.chargeWisp(player, color, shown, radius, height, streak && i % 2 == 0);
        }
    }

    // Al soltar el giro: un estallido de estelas en el color de lo cargado (azul el giro, naranja el gran giro)
    public static void releaseBurst(Entity player, boolean great) {
        boolean sword = sword(player);
        int[] color = !sword ? AURA_FIST : great ? AURA_GREAT : AURA_READY;
        // (con espada, aún más estelas de viento del color del aura)
        int count = sword ? (great ? 80 : 52) : great ? 44 : 26;
        for (int i = 0; i < count; i++) {
            double height = AURA_LOW + player.level().random.nextDouble() * (AURA_HIGH - AURA_LOW);
            SwingTrails.chargeWisp(player, color, 1.0f, 1.0 + 1.6 * player.level().random.nextDouble(), height, i % 2 == 0);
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
