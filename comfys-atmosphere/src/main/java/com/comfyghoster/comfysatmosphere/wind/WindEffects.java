package com.comfyghoster.comfysatmosphere.wind;

import com.comfyghoster.comfysatmosphere.Config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

// LO QUE SE VE Y SE OYE DEL VIENTO (solo cerca de la cámara, con pocas partículas):
//  - VENDAVAL: trocitos de hoja y polvo que cruzan volando en la dirección del viento
//  - BRISA CÁLIDA: pétalos que flotan despacio
//  - REMOLINOS: una columna de hojas y polvo que gira y sube
//  - el SONIDO del viento (opción windSounds): un soplido que sube con la fuerza, solo al aire libre
public final class WindEffects {
    private static WindSound sound;

    private WindEffects() {
    }

    public static void clear() {
        if (sound != null) {
            sound.finish();
            sound = null;
        }
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.player == null || mc.isPaused()) {
            return;
        }
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        RandomSource random = level.random;
        Vec3 dir = Wind.direction(level, 1.0f);
        float strength = Wind.strength(level, cam, 1.0f);
        boolean outdoors = level.canSeeSky(BlockPos.containing(cam.x, cam.y + 1.0, cam.z));
        Wind.Event event = Wind.event(level);
        float amount = Wind.eventAmount(level, 1.0f);
        if (Config.WIND_EVENTS.get() && !level.dimensionType().hasCeiling()) {
            BlockState leaf = Blocks.OAK_LEAVES.defaultBlockState();
            if (event == Wind.Event.GALE && amount > 0.05f) {
                // Hojas y polvo cruzando: unos pocos por tick, a 4-20 bloques, a contraviento para que pasen por delante
                int n = Math.round(4 * amount);
                for (int i = 0; i < n; i++) {
                    Vec3 p = around(cam, random, 4.0, 20.0, dir.scale(-10.0));
                    if (!openAir(level, p)) {
                        continue;
                    }
                    Vec3 v = dir.scale(0.5 + random.nextDouble() * 0.5).add(0.0, 0.02 + random.nextDouble() * 0.06, 0.0);
                    if (random.nextBoolean()) {
                        level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, leaf), p.x, p.y, p.z, v.x, v.y, v.z);
                    } else {
                        level.addParticle(ParticleTypes.WHITE_ASH, p.x, p.y, p.z, v.x, v.y, v.z);
                    }
                }
            } else if (event == Wind.Event.WARM_BREEZE && amount > 0.05f && random.nextFloat() < 0.6f * amount) {
                Vec3 p = around(cam, random, 3.0, 14.0, dir.scale(-6.0));
                if (openAir(level, p)) {
                    level.addParticle(ParticleTypes.CHERRY_LEAVES, p.x, p.y, p.z, dir.x * 0.08, 0.0, dir.z * 0.08);
                }
            }
            // Los remolinos cercanos: una espiral de hojas que sube
            for (Wind.Whirlwind w : Wind.whirlwinds(level, cam.x, cam.z, 48.0, 1.0f)) {
                if (w.strength() < 0.05f) {
                    continue;
                }
                int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(w.x()), Mth.floor(w.z()));
                for (int i = 0; i < 3; i++) {
                    double a = random.nextDouble() * Math.PI * 2.0;
                    double r = w.radius() * (0.3 + random.nextDouble() * 0.7);
                    double y = ground + random.nextDouble() * 4.0;
                    double px = w.x() + Math.cos(a) * r;
                    double pz = w.z() + Math.sin(a) * r;
                    // Velocidad tangente (gira) y hacia arriba
                    double vx = -Math.sin(a) * 0.35 * w.strength();
                    double vz = Math.cos(a) * 0.35 * w.strength();
                    if (i == 0) {
                        level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, leaf), px, y, pz, vx, 0.25 * w.strength(), vz);
                    } else {
                        level.addParticle(ParticleTypes.POOF, px, y, pz, vx * 0.3, 0.06 * w.strength(), vz * 0.3);
                    }
                }
            }
        }
        // El sonido
        float volume = 0.0f;
        if (Config.WIND_SOUNDS.get() && outdoors && !level.dimensionType().hasCeiling()) {
            volume = Mth.clamp((strength - 0.35f) * 0.5f, 0.0f, 0.55f);
        }
        if (volume > 0.02f && (sound == null || sound.isStopped())) {
            sound = new WindSound();
            mc.getSoundManager().play(sound);
        }
        if (sound != null) {
            sound.target = volume;
            sound.pitchTarget = 0.6f + strength * 0.25f;
        }
    }

    // Un punto al azar alrededor de la cámara (entre min y max bloques), desplazado por shift
    private static Vec3 around(Vec3 cam, RandomSource random, double min, double max, Vec3 shift) {
        double a = random.nextDouble() * Math.PI * 2.0;
        double r = min + random.nextDouble() * (max - min);
        return new Vec3(cam.x + Math.cos(a) * r + shift.x, cam.y - 2.0 + random.nextDouble() * 6.0, cam.z + Math.sin(a) * r + shift.z);
    }

    private static boolean openAir(ClientLevel level, Vec3 p) {
        BlockPos pos = BlockPos.containing(p);
        return level.getBlockState(pos).isAir() && level.canSeeSky(pos);
    }

    // El soplido: un bucle que sube y baja suave hacia el volumen que toca, y se apaga solo si no hace falta
    private static final class WindSound extends AbstractTickableSoundInstance {
        float target;
        float pitchTarget = 0.7f;

        WindSound() {
            super(SoundEvents.ELYTRA_FLYING, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01f;
            this.pitch = 0.7f;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
        }

        void finish() {
            stop();
        }

        @Override
        public void tick() {
            volume += (target - volume) * 0.05f;
            pitch += (pitchTarget - pitch) * 0.05f;
            if (target <= 0.0f && volume < 0.01f) {
                stop();
            }
        }
    }
}
