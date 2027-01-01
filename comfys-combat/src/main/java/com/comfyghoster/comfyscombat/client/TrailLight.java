package com.comfyghoster.comfyscombat.client;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import com.comfyghoster.comfyscombat.Config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

// LA LUZ QUE LES DA A LAS ESTELAS: se oscurecen de noche, en las cuevas y a la sombra (de un árbol, un techo o una nube), y las aclara una
// antorcha. Un solo valor por personaje: se mira un par de veces por segundo y se suaviza en cada fotograma, así no cuesta casi nada
final class TrailLight {
    private static final int REFRESH_TICKS = 3;
    private static final double SUN_RAY = 48.0;
    // Lo mínimo que se ve (a oscuras del todo), y lo que queda a la sombra de un sol de mediodía
    private static final float DARKEST = 0.16f;
    private static final float SHADE = 0.55f;

    private static final class Light {
        long checkedAt = Long.MIN_VALUE / 2;
        long nanos = System.nanoTime();
        float target;
        float value = -1.0f;
    }

    private static final Map<Integer, Light> LIGHTS = new HashMap<>();

    private TrailLight() {
    }

    // De 0 (negro) a 1 (a pleno sol)
    static float of(ClientLevel level, Entity owner) {
        if (!Config.TRAIL_LIGHTING.get()) {
            return 1.0f;
        }
        Light light = LIGHTS.computeIfAbsent(owner.getId(), id -> new Light());
        long tick = level.getGameTime();
        if (Math.abs(tick - light.checkedAt) >= REFRESH_TICKS) {
            light.checkedAt = tick;
            light.target = measure(level, owner);
        }
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - light.nanos) / 1.0e9f);
        light.nanos = now;
        light.value = light.value < 0.0f ? light.target : light.value + (light.target - light.value) * Math.min(1.0f, dt * 9.0f);
        return light.value;
    }

    // Se olvida a quien ya no tiene estelas (lo llama SwingTrails al quedarse sin ninguna)
    static void forgetOld(ClientLevel level) {
        for (Iterator<Light> it = LIGHTS.values().iterator(); it.hasNext();) {
            if (Math.abs(level.getGameTime() - it.next().checkedAt) > 40) {
                it.remove();
            }
        }
    }

    static void clear() {
        LIGHTS.clear();
    }

    static float measure(ClientLevel level, Entity owner) {
        if (Minecraft.getInstance().player instanceof LivingEntity viewer && viewer.hasEffect(MobEffects.NIGHT_VISION)) {
            return 1.0f;
        }
        Vec3 chest = owner.position().add(0.0, owner.getBbHeight() * 0.7, 0.0);
        // (pasa por LevelRenderer: así cuentan también las luces dinámicas de Comfy's Atmosphere, como la antorcha en la mano)
        int packed = LevelRenderer.getLightColor(level, BlockPos.containing(chest));
        float block = LightTexture.getBrightness(level.dimensionType(), LightTexture.block(packed));
        int skyLevel = LightTexture.sky(packed);
        float sky = 0.0f;
        if (skyLevel > 0 && level.dimensionType().hasSkyLight()) {
            // (0,2 de noche, 1 de día; baja con la lluvia)
            float day = level.getSkyDarken(1.0f);
            float sun = Mth.clamp((day - 0.25f) / 0.6f, 0.0f, 1.0f);
            float shadow = sun > 0.0f ? shadow(level, owner, chest) * sun : 0.0f;
            sky = LightTexture.getBrightness(level.dimensionType(), skyLevel) * day * Mth.lerp(shadow, 1.0f, SHADE);
        }
        // (la curva de luz de Minecraft cae muy deprisa: así una sombra de día no deja la estela negra)
        return Mth.clamp((float) Math.pow(Math.max(block, sky), 0.65), DARKEST, 1.0f);
    }

    // Cuánto tapa el sol (0 a 1): un bloque o unas hojas en el camino, o la sombra de una nube
    private static float shadow(ClientLevel level, Entity owner, Vec3 from) {
        float angle = level.getSunAngle(1.0f);
        Vec3 toSun = new Vec3(-Mth.sin(angle), Mth.cos(angle), 0.0);
        if (toSun.y < 0.05) {
            return 1.0f;
        }
        HitResult hit = level.clip(new ClipContext(from, from.add(toSun.scale(SUN_RAY)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, owner));
        // (las hojas no tienen forma "visual" en Minecraft: se miran con la de choque)
        boolean covered = hit.getType() != HitResult.Type.MISS || level.clip(new ClipContext(from, from.add(toSun.scale(SUN_RAY)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner)).getType() != HitResult.Type.MISS;
        return covered ? 1.0f : clouds(from);
    }

    // ---- La sombra de las nubes de Comfy's Atmosphere (CloudShadows, por reflexión: sin el mod, o si cambia por dentro, no hay). Es el mismo mapa y la
    // misma cuenta que hace su shader en el suelo
    private static final String[] NAMES = { "prevCover", "prevX", "prevZ", "prevRes", "wind", "cloudY", "sunX", "sunY", "sunZ", "strength" };
    private static Field[] fields;
    private static float span;
    private static boolean resolved;

    private static float clouds(Vec3 at) {
        if (!resolved) {
            resolved = true;
            if (ModList.get().isLoaded("comfysatmosphere")) {
                try {
                    Class<?> shadows = Class.forName("com.comfyghoster.comfysatmosphere.clouds.CloudShadows");
                    Field[] found = new Field[NAMES.length];
                    for (int i = 0; i < NAMES.length; i++) {
                        found[i] = shadows.getDeclaredField(NAMES[i]);
                        found[i].setAccessible(true);
                    }
                    Field size = shadows.getDeclaredField("SPAN");
                    size.setAccessible(true);
                    span = size.getFloat(null);
                    fields = found;
                } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                    com.comfyghoster.comfyscombat.ComfysCombat.LOGGER.info("This Comfy's Atmosphere version does not share its cloud shadows with the trails");
                }
            }
        }
        if (fields == null) {
            return 0.0f;
        }
        try {
            float strength = fields[9].getFloat(null);
            float sunY = fields[7].getFloat(null);
            if (!(fields[0].get(null) instanceof float[] cover) || strength <= 0.0f || sunY < 0.05f) {
                return 0.0f;
            }
            int res = fields[3].getInt(null);
            double up = (fields[5].getFloat(null) - at.y) / sunY;
            double cell = span / res;
            int i = Mth.floor((at.x + fields[4].getDouble(null) + fields[6].getFloat(null) * up - fields[1].getDouble(null)) / cell);
            int j = Mth.floor((at.z + fields[8].getFloat(null) * up - fields[2].getDouble(null)) / cell);
            return i < 0 || j < 0 || i >= res || j >= res || cover.length < res * res ? 0.0f : Math.min(1.0f, cover[j * res + i] * strength * 1.4f);
        } catch (ReflectiveOperationException | RuntimeException e) {
            fields = null;
            return 0.0f;
        }
    }
}
