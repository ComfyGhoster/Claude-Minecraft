package com.comfyghoster.comfysatmosphere.wind;

import org.joml.Vector3f;

import com.comfyghoster.comfysatmosphere.Config;

import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

// EL VIENTO QUE EMPUJA COSAS: a qué velocidad va el aire en un punto (Wind dice la dirección, las ráfagas y los eventos) y lo RESGUARDADO que está.
// Lo usan las partículas (ParticleWindMixin), el humo (FireSmoke), las capas, las banderas y, a través de Comfy's Core (WorldWind), el pelo y las
// telas de Comfy's Tales y el cuerpo en Comfy's Animations.
// Como Wind sale del tiempo del mundo, en la pausa se queda parado
public final class WindField {
    // Cuántos bloques a contraviento tiene que haber un muro para resguardar
    private static final double SHELTER_REACH = 4.0;
    // Lo resguardado que está cada bloque que se ha mirado en este tick (0 nada de viento, 1 todo)
    private static final Long2FloatOpenHashMap OPEN = new Long2FloatOpenHashMap();
    private static final Vector3f AIR = new Vector3f();

    static {
        OPEN.defaultReturnValue(-1.0f);
    }

    private WindField() {
    }

    // PARA OTROS MODS (Comfy's Core lo llama por su nombre: NO renombrar): la velocidad del aire, en bloques por segundo
    public static void at(double x, double y, double z, Vector3f out) {
        out.set(0.0f);
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || !Config.WIND_PUSHES.get()) {
            return;
        }
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
        Vec3 dir = Wind.direction(level, partial);
        float open = open(level, x, y, z, dir);
        if (open <= 0.0f) {
            return;
        }
        float strength = Wind.strength(level, new Vec3(x, y, z), partial);
        float speed = strength * (4.0f + 4.0f * strength) * open * Config.WIND_PUSH_STRENGTH.get().floatValue();
        out.set((float) dir.x * speed, 0.0f, (float) dir.z * speed);
        // Dentro de un remolino el aire gira y sube
        for (Wind.Whirlwind w : Wind.whirlwinds(level, x, z, 8.0, partial)) {
            double dx = x - w.x();
            double dz = z - w.z();
            double d = Math.sqrt(dx * dx + dz * dz);
            float k = (float) Mth.clamp(1.4 - d / w.radius(), 0.0, 1.0) * w.strength() * open;
            if (k > 0.0f && d > 0.05) {
                out.add((float) (-dz / d) * 9.0f * k, 3.0f * k, (float) (dx / d) * 9.0f * k);
            }
        }
    }

    private static float open(ClientLevel level, double x, double y, double z, Vec3 dir) {
        BlockPos pos = BlockPos.containing(x, y, z);
        long key = pos.asLong();
        float known = OPEN.get(key);
        if (known >= 0.0f) {
            return known;
        }
        float open = 0.0f;
        if (!level.dimensionType().hasCeiling() && level.dimensionType().hasSkyLight() && level.getFluidState(pos).isEmpty()) {
            // (bajo techo no llega la luz del cielo: en una cueva o dentro de casa no sopla; bajo un árbol, sí)
            open = Mth.clamp((level.getBrightness(LightLayer.SKY, pos) - 5.0f) / 6.0f, 0.0f, 1.0f);
            if (open > 0.0f) {
                Vec3 from = new Vec3(x, y, z);
                HitResult hit = level.clip(new ClipContext(from, from.add(dir.scale(-SHELTER_REACH)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                        CollisionContext.empty()));
                if (hit.getType() != HitResult.Type.MISS) {
                    open *= 0.15f + 0.6f * (float) (hit.getLocation().distanceTo(from) / SHELTER_REACH);
                }
            }
        }
        OPEN.put(key, open);
        return open;
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) {
            return;
        }
        OPEN.clear();
        if (mc.level == null) {
            return;
        }
        // LAS CAPAS de Minecraft: cuelgan de un punto que persigue al jugador (xCloak...). El viento lo desplaza y la capa se va con él
        for (AbstractClientPlayer player : mc.level.players()) {
            if (player.isFallFlying() || player.isPassenger()) {
                continue;
            }
            at(player.getX(), player.getY() + 1.2, player.getZ(), AIR);
            player.xCloak += AIR.x * 0.014;
            player.zCloak += AIR.z * 0.014;
        }
    }

    // Cuánto se levanta ahora una bandera (radianes de más), con su ondeo
    public static float bannerLift(BlockPos pos, float seconds) {
        at(pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, AIR);
        float speed = Math.min(12.0f, AIR.length());
        float phase = (pos.getX() * 7 + pos.getZ() * 13) * 0.7f;
        return speed * (0.026f + 0.011f * Mth.sin(seconds * (2.5f + speed * 0.25f) + phase) + 0.005f * Mth.sin(seconds * 7.3f + phase));
    }
}
