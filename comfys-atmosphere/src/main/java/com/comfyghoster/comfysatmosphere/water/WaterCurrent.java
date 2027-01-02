package com.comfyghoster.comfysatmosphere.water;

import com.comfyghoster.comfysatmosphere.ComfysAtmosphere;
import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.wind.Wind;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

// LA CORRIENTE DEL AGUA, de verdad: lleva a quien esté en ella. Los ríos corren a lo largo de su cauce; el mar se mueve con el viento (en tormenta, más); en
// lagos y pantanos apenas. Y LAS OLAS DE CHOQUE (ShoreWaves) empujan hacia donde van y levantan al pasar.
// Es la misma corriente que dibujan las olas de agua (WaterWaves le pide estas cuentas), así que se ve venir.
// Cada uno mueve lo suyo: tu ordenador, a ti y a la barca que llevas (también en un servidor); y en tu propio mundo, además, objetos, barcas vacías y
// animales. En un servidor de otros, lo que no llevas tú lo mueve el servidor, que no tiene este mod: no se toca
@EventBusSubscriber(modid = ComfysAtmosphere.MODID, value = Dist.CLIENT)
public final class WaterCurrent {
    // Velocidades a las que llega a llevarte, en bloques por tick (0,05 = 1 bloque por segundo)
    private static final double RIVER = 0.06;
    private static final double SEA = 0.045;
    private static final double LAKE = 0.008;
    // Lo que acelera por tick (en el agua se frena mucho: hace falta empujar todo el rato). Haciendo pie se aguanta mejor
    private static final double PULL = 0.012;
    private static final double STANDING = 0.35;
    // Cuánto se mira alrededor para saber por dónde va el río (en cuadros de 4 bloques)
    static final int PAD = 3;
    private static final int WIDE = PAD * 2 + 1;

    // El viento de ahora (lo apunta el cliente cada tick; el mundo propio, que va en otro hilo, solo lo lee)
    private static volatile float windX;
    private static volatile float windZ;
    // Las olas de choque de este tick: la altura de cada columna, hacia dónde van y lo deprisa que llegan
    record Waves(ResourceKey<Level> dimension, int ox, int oz, int n, float[] height, float[] nx, float[] nz, float[] waterY, float[] dist) {
    }

    static volatile Waves waves;
    // Lo calculado, por cuadros de 4x4 bloques: uno para el cliente y otro para el mundo propio
    private static final Long2ObjectOpenHashMap<?>[] CELLS = { new Long2ObjectOpenHashMap<float[]>(), new Long2ObjectOpenHashMap<float[]>() };
    private static final Level[] CELLS_OF = new Level[2];

    private WaterCurrent() {
    }

    // ---- Qué agua es ----

    static float river(Holder<Biome> biome) {
        return biome.is(BiomeTags.IS_RIVER) ? 1.0f : 0.0f;
    }

    // Cuánto le llega el viento: mar abierto, río, lago, pantano
    static float open(Holder<Biome> biome) {
        return biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_BEACH) ? 1.0f : biome.is(BiomeTags.IS_RIVER) ? 0.62f
                : biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP) ? 0.35f : 0.5f;
    }

    // La corriente del río y lo abierta que es el agua en el cuadro k de una rejilla de "wide" de lado (con PAD de margen): { x, z, abierta }. Se mira hacia
    // qué lado cambia "hay río / no hay río" (sus orillas), y la corriente va a lo largo de ellas
    static void flow(float[] river, float[] open, int k0, int wide, float[] out) {
        double xx = 0.0;
        double xz = 0.0;
        double zz = 0.0;
        float air = 0.0f;
        float wet = 0.0f;
        for (int dj = -2; dj <= 2; dj++) {
            for (int di = -2; di <= 2; di++) {
                int k = k0 + dj * wide + di;
                double gx = river[k + 1] - river[k - 1];
                double gz = river[k + wide] - river[k - wide];
                xx += gx * gx;
                xz += gx * gz;
                zz += gz * gz;
                if (Math.abs(di) <= 1 && Math.abs(dj) <= 1) {
                    air += open[k] / 9.0f;
                    wet += river[k] / 9.0f;
                }
            }
        }
        out[0] = out[1] = 0.0f;
        out[2] = air;
        double across = 0.5 * Math.atan2(2.0 * xz, xx - zz);
        double sure = xx + zz < 1.0e-6 ? 0.0 : Math.sqrt((xx - zz) * (xx - zz) + 4.0 * xz * xz) / (xx + zz);
        if (sure > 0.0) {
            double tx = -Math.sin(across);
            double tz = Math.cos(across);
            // (de los dos sentidos posibles, el que va hacia el sureste; donde el río va justo de través, el agua casi no corre: así nunca chocan dos
            // corrientes contrarias)
            double along = Mth.clamp((tx * 0.8 + tz * 0.6) * 2.5, -1.0, 1.0) * sure * wet;
            out[0] = (float) (tx * along);
            out[1] = (float) (tz * along);
        }
    }

    // Lo que el viento arrastra el agua: { x, z } de 0 a 1, según lo abierta que sea
    static double dragged(float open) {
        return Mth.clamp((open - 0.62) / 0.38, 0.0, 1.0);
    }

    static float windX() {
        return windX;
    }

    static float windZ() {
        return windZ;
    }

    @SuppressWarnings("unchecked")
    private static float[] cell(Level level, int qx, int qz) {
        int side = level.isClientSide ? 0 : 1;
        Long2ObjectOpenHashMap<float[]> cells = (Long2ObjectOpenHashMap<float[]>) CELLS[side];
        if (CELLS_OF[side] != level || cells.size() > 4096) {
            CELLS_OF[side] = level;
            cells.clear();
        }
        long key = (long) qx << 32 | qz & 0xFFFFFFFFL;
        float[] known = cells.get(key);
        if (known != null) {
            return known;
        }
        float[] river = new float[WIDE * WIDE];
        float[] open = new float[WIDE * WIDE];
        int qy = level.getSeaLevel() >> 2;
        for (int j = 0; j < WIDE; j++) {
            for (int i = 0; i < WIDE; i++) {
                Holder<Biome> biome = level.getNoiseBiome(qx + i - PAD, qy, qz + j - PAD);
                river[j * WIDE + i] = river(biome);
                open[j * WIDE + i] = open(biome);
            }
        }
        float[] out = new float[3];
        flow(river, open, PAD * WIDE + PAD, WIDE, out);
        // (solo se guarda si ya estaba cargado todo lo mirado: de un trozo de mundo sin cargar se lee otro bioma, y se quedaria sin corriente para siempre)
        int reach = PAD * 4;
        if (level.hasChunksAt((qx << 2) - reach, (qz << 2) - reach, (qx << 2) + reach + 3, (qz << 2) + reach + 3)) {
            cells.put(key, out);
        }
        return out;
    }

    // La corriente en ese sitio (bloques por tick)
    public static Vec3 at(Level level, double x, double z) {
        float[] c = cell(level, Mth.floor(x) >> 2, Mth.floor(z) >> 2);
        double sea = dragged(c[2]);
        double wind = SEA * sea + LAKE * (1.0 - sea) * (c[2] > 0.4f ? 1.0 : 0.3);
        return new Vec3(c[0] * RIVER + windX * wind, 0.0, c[1] * RIVER + windZ * wind).add(Swell.drift(level, x, z)).scale(Config.WATER_CURRENT.get());
    }

    // ---- Lo que mueve ----

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            waves = null;
            return;
        }
        Vec3 dir = Wind.direction(mc.level, 1.0f);
        float strength = Math.min(1.5f, Wind.baseStrength(mc.level, 1.0f));
        windX = (float) dir.x * strength;
        windZ = (float) dir.z * strength;
    }

    @SubscribeEvent
    static void onEntityTick(EntityTickEvent.Post event) {
        Entity entity = event.getEntity();
        // (cada uno, donde se decide su movimiento)
        if (entity.isPassenger() || entity.noPhysics || !(entity instanceof Player player ? player.isLocalPlayer() : entity.isControlledByLocalInstance())
                || !entity.isPushedByFluid() && !(entity instanceof net.minecraft.world.entity.vehicle.Boat) || entity.isSpectator()) {
            return;
        }
        Vec3 stroke = stroke(entity);
        if (pushedByWave(entity, stroke) || !entity.isInWater() || Config.WATER_CURRENT.get() <= 0.0 || !openWater(entity)) {
            return;
        }
        Vec3 current = at(entity.level(), entity.getX(), entity.getZ());
        if (stroke != null) {
            swimIn(entity, current, stroke);
        } else {
            carry(entity, current, entity.onGround() ? STANDING : 1.0);
        }
    }

    // ---- PARA LOS DEMÁS MODS ---- (WorldWater de Comfy's Core lo llama por su nombre: no cambiar). A qué velocidad lo lleva el agua, en bloques por tick
    public static void pushing(Entity entity, org.joml.Vector3f out) {
        out.set(0.0f);
        if (entity.isPassenger() || entity.isSpectator() || !entity.isPushedByFluid()) {
            return;
        }
        Vec3 wave = entity instanceof net.minecraft.client.player.LocalPlayer ? felt.lengthSqr() > 0.0 ? felt : null : waveAt(entity);
        if (wave != null) {
            out.set((float) wave.x, 0.0f, (float) wave.z);
            return;
        }
        if (!entity.isInWater()) {
            return;
        }
        if (Config.WATER_CURRENT.get() > 0.0 && openWater(entity)) {
            Vec3 current = at(entity.level(), entity.getX(), entity.getZ());
            out.set((float) current.x, 0.0f, (float) current.z);
            return;
        }
        // (el agua que corre, la de los cubos y las cascadas: la mueve Minecraft, 0,014 por tick con un 20 % de freno)
        BlockPos pos = BlockPos.containing(entity.getX(), entity.getY() + 0.1, entity.getZ());
        var fluid = entity.level().getFluidState(pos);
        if (fluid.is(FluidTags.WATER) && !fluid.isSource()) {
            Vec3 flow = fluid.getFlow(entity.level(), pos).scale(0.07);
            out.set((float) flow.x, (float) flow.y, (float) flow.z);
        }
    }

    // La velocidad de la ola de choque que tiene encima, o null si ninguna
    @org.jetbrains.annotations.Nullable
    private static Vec3 waveAt(Entity entity) {
        Waves w = waves;
        if (w == null || !Config.SHORE_WAVE_PUSH.get() || w.dimension() != entity.level().dimension()) {
            return null;
        }
        int x = Mth.floor(entity.getX()) - w.ox();
        int z = Mth.floor(entity.getZ()) - w.oz();
        if (x < 0 || z < 0 || x >= w.n() || z >= w.n()) {
            return null;
        }
        int c = z * w.n() + x;
        // La ola de alrededor, no la de este bloque: cada uno tiene su altura y su dirección, y al nadar deprisa el empujón cambiaba de golpe a cada bloque,
        // como chocar con algo que no se ve
        float h = 0.0f;
        float nx = 0.0f;
        float nz = 0.0f;
        for (int j = -1; j <= 1; j++) {
            for (int i = -1; i <= 1; i++) {
                int at = Mth.clamp(z + j, 0, w.n() - 1) * w.n() + Mth.clamp(x + i, 0, w.n() - 1);
                float here = w.height()[at];
                h += here / 9.0f;
                nx += w.nx()[at] * here;
                nz += w.nz()[at] * here;
            }
        }
        float length = Mth.sqrt(nx * nx + nz * nz);
        if (h < LOWEST || length < 1.0e-4f || entity.getY() > w.waterY()[c] + Math.max(h, w.height()[c]) || entity.getY() < w.waterY()[c] - 2.5) {
            return null;
        }
        // (una ola pequeña empuja menos, y las que apenas se ven, nada)
        double t = Mth.clamp((h - LOWEST) / (HIGH - LOWEST), 0.0f, 1.0f);
        double speed = ShoreWaves.speed(Math.max(0.0f, w.dist()[c] - 0.5f)) / 20.0 * t * t * (3.0 - 2.0 * t);
        return new Vec3(nx / length * speed, 0.0, nz / length * speed);
    }

    // Desde qué altura empuja una ola (bloques) y con cuál lo hace del todo
    private static final float LOWEST = 0.3f;
    private static final float HIGH = 0.95f;
    // Lo que nota tu personaje de las olas, que llega y se va poco a poco (bloques por tick)
    private static Vec3 felt = Vec3.ZERO;

    // ---- NADANDO ----
    // Quien nada manda sobre su nado: el agua solo le suma su propia velocidad. A favor va más deprisa, y en contra más despacio, pero siempre avanza. Nunca
    // lo saca del agua: Minecraft creería que ha salido y le cortaría el nado

    // Lo más que le resta nadando en contra (bloques por tick; nadando normal se hacen 0,098)
    private static final double AGAINST = 0.05;

    // Hacia dónde nada (según sus teclas), o null si no nada
    @org.jetbrains.annotations.Nullable
    private static Vec3 stroke(Entity entity) {
        if (!(entity instanceof net.minecraft.client.player.LocalPlayer player) || !player.isInWater() || player.onGround() && !player.isSwimming()) {
            return null;
        }
        Vec3 keys = new Vec3(player.input.leftImpulse, 0.0, player.input.forwardImpulse);
        return keys.lengthSqr() < 1.0e-3 ? null : keys.normalize().yRot(-player.getYRot() * Mth.DEG_TO_RAD);
    }

    // El empuje justo para sumar la velocidad del agua: el agua frena cada tick una parte fija (más despacio, un 20 %; nadando rápido, un 10 %), y se repone
    private static void swimIn(Entity entity, Vec3 water, Vec3 stroke) {
        double speed = water.length();
        if (speed < 1.0e-4) {
            return;
        }
        double facing = water.dot(stroke) / speed;
        if (facing < 0.0) {
            // (de través, entera; de frente, hasta AGAINST, y con oleaje algo más)
            double most = AGAINST + 0.02 * Swell.roughness();
            water = water.scale(Math.min(speed, Mth.lerp(-facing, Math.max(speed, most), most)) / speed);
        }
        push(entity, water.scale(entity.isSprinting() ? 0.1 : 0.2));
    }

    // Agua quieta a cielo abierto y a la altura del mar o cerca (la que ya corre la mueve Minecraft; en una piscina o una cueva no hay corriente)
    private static boolean openWater(Entity entity) {
        BlockPos pos = BlockPos.containing(entity.getX(), entity.getY() + 0.1, entity.getZ());
        var fluid = entity.level().getFluidState(pos);
        return fluid.is(FluidTags.WATER) && fluid.isSource() && entity.getY() > entity.level().getSeaLevel() - 24 && entity.getY() < entity.level().getSeaLevel() + 1;
    }

    // Acelera hacia esa velocidad, solo lo que le falte en esa dirección: nadando a favor no se pasa, y en contra se nota
    private static void carry(Entity entity, Vec3 current, double hold) {
        double speed = current.length();
        if (speed < 1.0e-4) {
            return;
        }
        Vec3 to = current.scale(1.0 / speed);
        Vec3 v = entity.getDeltaMovement();
        double missing = speed * hold - v.dot(to);
        if (missing > 0.0) {
            push(entity, to.scale(Math.min(missing, PULL * hold)));
        }
    }

    private static void push(Entity entity, Vec3 by) {
        entity.setDeltaMovement(entity.getDeltaMovement().add(by));
        if (!entity.level().isClientSide && entity.tickCount % 5 == 0) {
            // (que los demás vean por dónde va)
            entity.hasImpulse = true;
        }
    }

    // ¿Le ha cogido una ola de choque? Lo lleva hacia la orilla a la velocidad de la ola y lo sube con ella
    private static boolean pushedByWave(Entity entity, @org.jetbrains.annotations.Nullable Vec3 stroke) {
        Vec3 wave = waveAt(entity);
        if (entity instanceof net.minecraft.client.player.LocalPlayer) {
            Vec3 target = wave == null ? Vec3.ZERO : wave;
            felt = felt.add(target.subtract(felt).scale(0.14));
            if (wave == null && felt.length() < 0.004) {
                felt = Vec3.ZERO;
            }
            if (wave == null && felt.lengthSqr() > 0.0 && stroke != null) {
                // (la ola ya ha pasado: lo que queda de ella se va apagando)
                swimIn(entity, felt, stroke);
                return true;
            }
            wave = wave == null ? null : felt;
        }
        if (wave == null) {
            return false;
        }
        // (waves la cambia el cliente entre ticks: la misma que miro waveAt, o casi)
        Waves w = waves;
        if (w == null) {
            return false;
        }
        int c = (Mth.floor(entity.getZ()) - w.oz()) * w.n() + Mth.floor(entity.getX()) - w.ox();
        double top = w.waterY()[c] + w.height()[c];
        double strong = Math.min(1.0, w.height()[c] / 0.8);
        double speed = wave.length();
        Vec3 to = speed < 1.0e-5 ? Vec3.ZERO : wave.scale(1.0 / speed);
        if (stroke != null) {
            swimIn(entity, wave, stroke);
            // (sube con la ola solo hasta donde hay agua de verdad)
            top = Math.min(top, w.waterY()[c] + 0.15);
        }
        Vec3 v = entity.getDeltaMovement();
        double missing = stroke != null ? 0.0 : speed - v.dot(to);
        if (missing > 0.0) {
            push(entity, to.scale(Math.min(missing, 0.06 * strong)));
        }
        // Lo levanta: flota hacia lo alto de la ola
        double under = top - 0.45 - entity.getY();
        if (under > 0.0 && entity.getDeltaMovement().y < 0.12) {
            push(entity, new Vec3(0.0, Math.min(0.07, under * 0.12), 0.0));
        }
        entity.resetFallDistance();
        return true;
    }
}
