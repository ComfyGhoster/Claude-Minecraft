package com.comfyghoster.comfysatmosphere.wind;

import net.minecraft.client.particle.AshParticle;
import net.minecraft.client.particle.CampfireSmokeParticle;
import net.minecraft.client.particle.CherryParticle;
import net.minecraft.client.particle.DustPlumeParticle;
import net.minecraft.client.particle.FallingDustParticle;
import net.minecraft.client.particle.PlayerCloudParticle;
import net.minecraft.client.particle.SmokeParticle;
import net.minecraft.client.particle.SnowflakeParticle;
import net.minecraft.client.particle.SuspendedParticle;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.client.particle.WhiteAshParticle;
import net.minecraft.client.particle.WhiteSmokeParticle;

// Lo que se deja llevar por el viento cada clase de partícula: 0 nada, 1 como una pluma. Se mira una vez por clase y se recuerda. Las de otros
// mods cuentan si son de una de estas familias
public final class ParticleWeight {
    private static final ClassValue<Float> LIGHT = new ClassValue<>() {
        @Override
        protected Float computeValue(Class<?> type) {
            if (is(type, AshParticle.class) || is(type, WhiteAshParticle.class) || is(type, CherryParticle.class) || is(type, SnowflakeParticle.class)) {
                return 1.0f;
            }
            if (is(type, CampfireSmokeParticle.class) || is(type, SmokeParticle.class) || is(type, WhiteSmokeParticle.class)
                    || is(type, SuspendedParticle.class)) {
                return 0.7f;
            }
            if (is(type, PlayerCloudParticle.class) || is(type, DustPlumeParticle.class) || is(type, FallingDustParticle.class)) {
                return 0.5f;
            }
            return is(type, TerrainParticle.class) ? 0.15f : 0.0f;
        }
    };

    private ParticleWeight() {
    }

    private static boolean is(Class<?> type, Class<?> family) {
        return family.isAssignableFrom(type);
    }

    public static float of(Class<?> type) {
        return LIGHT.get(type);
    }
}
