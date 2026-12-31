package com.comfyghoster.comfysclimate.client;

import com.comfyghoster.comfysclimate.ClientConfig;
import com.comfyghoster.comfysclimate.ComfysClimate;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

// En el cliente: el VAHO al respirar en sitios fríos (el tuyo en tercera persona y el de los demás jugadores) y el TIRITAR de la cámara
// cuando tienes mucho frío. Al salir del mundo se olvida la temperatura
@EventBusSubscriber(modid = ComfysClimate.MODID, value = Dist.CLIENT)
public final class ClimateClientEvents {
    private ClimateClientEvents() {
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused() || !ClientConfig.BREATH.get()) {
            return;
        }
        long time = mc.level.getGameTime();
        for (AbstractClientPlayer player : mc.level.players()) {
            if (player.isSpectator() || player.isInWater() || player.distanceToSqr(mc.player) > 32 * 32) {
                continue;
            }
            // Una vez cada 3 segundos y medio, cada uno a su ritmo
            if ((time + player.getId() * 7L) % 70L != 0L) {
                continue;
            }
            boolean self = player == mc.player;
            if (self && mc.options.getCameraType().isFirstPerson()) {
                continue;
            }
            float ambient = self && ClientClimate.received ? ClientClimate.ambient : approximateAmbient(mc.level, player.blockPosition());
            if (ambient < -14.0f) {
                breathe(mc.level, player);
            }
        }
    }

    // Un soplo de vaho delante de la boca, hacia donde mira
    public static void breathe(Level level, AbstractClientPlayer player) {
        Vec3 look = player.getViewVector(1.0f);
        Vec3 mouth = player.getEyePosition().add(look.scale(0.3)).add(0.0, -0.12, 0.0);
        for (int i = 0; i < 3; i++) {
            double spread = 0.03;
            level.addParticle(ParticleTypes.WHITE_SMOKE, mouth.x + (level.random.nextDouble() - 0.5) * spread,
                    mouth.y + (level.random.nextDouble() - 0.5) * spread, mouth.z + (level.random.nextDouble() - 0.5) * spread,
                    look.x * 0.025, 0.008 + look.y * 0.02, look.z * 0.025);
        }
    }

    // Más o menos el ambiente en un sitio, solo con lo que sabe el cliente (para el vaho de los demás): el bioma, la altura, la noche y la
    // nieve
    private static float approximateAmbient(Level level, BlockPos pos) {
        Biome biome = level.getBiome(pos).value();
        float ambient = (biome.getBaseTemperature() - 0.8f) * 30.0f;
        if (level.dimension() == Level.OVERWORLD) {
            if (pos.getY() > 100) {
                ambient -= Math.min(25.0f, (pos.getY() - 100) * 0.2f);
            }
            float night = Mth.clamp((0.2f - Mth.cos(level.getSunAngle(1.0f))) / 0.6f, 0.0f, 1.0f);
            ambient -= 10.0f * night;
            if (level.isRaining() && biome.getPrecipitationAt(pos) == Biome.Precipitation.SNOW) {
                ambient -= 9.0f;
            }
        }
        return ambient;
    }

    // Tiritar: la cámara tiembla un poco (de lado y algo de giro) con mucho frío
    @SubscribeEvent
    static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        float cold = ClimateHud.cold();
        if (cold <= 0.6f || !ClientConfig.SHIVER.get() || Minecraft.getInstance().isPaused()) {
            return;
        }
        float t = Util.getMillis() / 1000.0f;
        float amp = Mth.clamp((cold - 0.6f) / 0.4f, 0.0f, 1.0f) * 0.8f;
        event.setRoll(event.getRoll() + (Mth.sin(t * 47.0f) * 0.6f + Mth.sin(t * 31.0f) * 0.4f) * amp);
        event.setYaw(event.getYaw() + Mth.sin(t * 43.0f) * 0.25f * amp);
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientClimate.reset();
    }
}
