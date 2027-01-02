package com.comfyghoster.comfysatmosphere.water;

import java.nio.ByteBuffer;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL20;
import org.lwjgl.system.MemoryUtil;

import com.comfyghoster.comfysatmosphere.GameClock;
import com.comfyghoster.comfysatmosphere.GlHelp;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;

// LAS OLAS DE AGUA (las de toda la superficie; las de la costa son las "olas de choque", ver ShoreWaves): cómo avanzan y qué agua es cada una.
//
// 1) EL RECORRIDO. Lo que han avanzado las olas se va SUMANDO fotograma a fotograma, a la velocidad del viento de ese momento (con calma, despacio;
//    con vendaval, deprisa). Multiplicar el tiempo total por el viento no vale: al cambiar el viento, todo lo ya recorrido saltaría de golpe.
// 2) LA DIRECCIÓN va a escalones (16 rumbos) y cambia con un fundido. Antes seguía al viento exacto, que gira despacio, y las olas giraban alrededor del
//    punto 0,0 del mundo: a 500 bloques de él, ese giro tan lento las arrastraba a casi 8 bloques por segundo (por eso iban siempre deprisa).
// 3) EL MAPA DEL AGUA: una imagen pequeña de los alrededores (un píxel cada 4 bloques) que dice cuánto le llega el viento a cada sitio (mar abierto,
//    río, lago, pantano) y hacia dónde va la corriente de los ríos. La lee el shader (water.glsl)
public final class WaterWaves {
    private static final int UNIT = 12;
    private static final int TINT_UNIT = 14;
    private static final int SIZE = 64;
    private static final int PAD = WaterCurrent.PAD;
    private static final int SECTORS = 16;
    private static final double TURN_SECONDS = 6.0;

    private static long lastMillis = -1L;
    private static double run;
    private static double driftX;
    private static double driftZ;
    private static int from = -1;
    private static int to = -1;
    private static double turned;

    private static int texture;
    // El color del agua de cada bioma, para las caras de los bloques de ola (SwellSides)
    private static int tint;
    private static ByteBuffer pixels;
    private static ClientLevel builtFor;
    private static int originX;
    private static int originZ;
    private static long builtAt;
    // El sitio que hay para el oleaje en cada cuadro de 4 bloques (Swell)
    private static float[] room;

    private WaterWaves() {
    }

    // Una vez por fotograma (si se llama más veces, el reloj no ha avanzado y no hace nada). El reloj se para con la pausa
    private static void advance(Minecraft mc, Vec3 dir, float wind) {
        long now = GameClock.millis();
        double dt = lastMillis < 0L ? 0.0 : Mth.clamp((now - lastMillis) / 1000.0, 0.0, 0.25);
        lastMillis = now;
        double angle = Math.atan2(dir.z, dir.x) / (Math.PI * 2.0) * SECTORS;
        if (to < 0) {
            from = to = Math.floorMod(Math.round((float) angle), SECTORS);
            turned = 1.0;
        }
        if (dt <= 0.0) {
            return;
        }
        double speed = speed(wind);
        run = (run + dt * speed) % 65536.0;
        // (las ráfagas que pasan rizando el agua van más deprisa que las olas)
        driftX = (driftX + dir.x * dt * speed * 4.0) % 65536.0;
        driftZ = (driftZ + dir.z * dt * speed * 4.0) % 65536.0;
        turned = Math.min(1.0, turned + dt / TURN_SECONDS);
        if (turned >= 1.0) {
            from = to;
            // (tiene que pasarse un poco del límite entre dos rumbos: si no, con el viento justo en medio estaría cambiando todo el rato)
            double away = angle - to;
            away -= Math.round(away / SECTORS) * (double) SECTORS;
            if (Math.abs(away) > 0.65) {
                to = Math.floorMod(Math.round((float) angle), SECTORS);
                turned = 0.0;
            }
        }
    }

    // Lo que avanzan las olas, según el viento: con calma (0.2) apenas se mueven; con vendaval (1.25), unas cinco veces más
    static double speed(float wind) {
        return 0.05 + 0.46 * Math.pow(Math.max(0.0f, wind), 1.3);
    }

    static double travelled() {
        return run;
    }

    static void upload(int program, Minecraft mc, Vec3 dir, float wind, float strength, Vec3 camera) {
        advance(mc, dir, wind);
        double a = from * Math.PI * 2.0 / SECTORS;
        double b = to * Math.PI * 2.0 / SECTORS;
        GL20.glUniform4f(GlHelp.location(program, "ca_Waves"), strength, wind, (float) Math.cos(a), (float) Math.sin(a));
        GL20.glUniform4f(GlHelp.location(program, "ca_WavesTurn"), (float) Math.cos(b), (float) Math.sin(b), from == to ? 0.0f : (float) turned, 0.0f);
        GL20.glUniform4f(GlHelp.location(program, "ca_WavesRun"), (float) run, (float) driftX, (float) driftZ, 0.0f);
        ensureMap(mc.level, camera);
        GlHelp.bind2D(UNIT, texture);
        GlHelp.bind2D(TINT_UNIT, tint);
        Swell.upload(program, mc, wind, a, b, from == to ? 0.0 : turned, originX, originZ, SIZE, room, camera);
    }

    // (el sampler, siempre en su unidad aunque no haya olas: ver ShadowUniforms)
    static void sampler(int program) {
        GL20.glUniform1i(GlHelp.location(program, "ca_WaterMap"), UNIT);
        GL20.glUniform1i(GlHelp.location(program, "ca_ShoreMap"), ShoreWaves.HEIGHTS_UNIT);
        GL20.glUniform1i(GlHelp.location(program, "ca_SwellTint"), TINT_UNIT);
    }

    // ---- El mapa del agua ----

    private static void ensureMap(ClientLevel level, Vec3 camera) {
        int half = SIZE * 2;
        // (se mueve de 16 en 16 bloques, y se rehace cada 3 segundos por los chunks que van llegando)
        int x = Mth.floor(camera.x / 16.0) * 16 - half;
        int z = Mth.floor(camera.z / 16.0) * 16 - half;
        long now = GameClock.millis();
        if (texture != 0 && level == builtFor && x == originX && z == originZ && now - builtAt < 3000L) {
            return;
        }
        builtFor = level;
        originX = x;
        originZ = z;
        builtAt = now;
        int wide = SIZE + PAD * 2;
        float[] open = new float[wide * wide];
        float[] river = new float[wide * wide];
        float[] flow = new float[3];
        int qy = Mth.floor(level.getSeaLevel()) >> 2;
        for (int j = 0; j < wide; j++) {
            for (int i = 0; i < wide; i++) {
                Holder<Biome> biome = level.getNoiseBiome((x >> 2) + i - PAD, qy, (z >> 2) + j - PAD);
                river[j * wide + i] = WaterCurrent.river(biome);
                open[j * wide + i] = WaterCurrent.open(biome);
            }
        }
        if (pixels == null) {
            pixels = MemoryUtil.memAlloc(SIZE * SIZE * 4);
        }
        pixels.clear();
        float[] depth = depths(level, x, z);
        float[] free = new float[SIZE * SIZE];
        ByteBuffer colors = MemoryUtil.memAlloc(SIZE * SIZE * 4);
        for (int j = PAD; j < SIZE + PAD; j++) {
            for (int i = PAD; i < SIZE + PAD; i++) {
                // La corriente que de verdad lleva a las cosas (WaterCurrent): la del río, o en el mar la que levanta el viento
                WaterCurrent.flow(river, open, j * wide + i, wide, flow);
                double sea = 0.6 * WaterCurrent.dragged(flow[2]);
                double cx = Mth.clamp(flow[0] + WaterCurrent.windX() * sea, -1.0, 1.0);
                double cz = Mth.clamp(flow[1] + WaterCurrent.windZ() * sea, -1.0, 1.0);
                float air = flow[2];
                pixels.put(unit(cx * 0.5 + 0.5)).put(unit(cz * 0.5 + 0.5)).put(unit(air));
                // El menos hondo de los nueve cuadros de alrededor: las olas se apagan antes de llegar a la orilla
                float least = 1.0f;
                for (int k = 0; k < 9; k++) {
                    least = Math.min(least, depth[(j - PAD + k / 3) * (SIZE + 2) + i - PAD + k % 3]);
                }
                // (en ríos y lagos, menos que en el mar)
                float wide1 = Mth.clamp((air - 0.3f) / 0.7f, 0.0f, 1.0f);
                float here = least * wide1 * wide1 * (3.0f - 2.0f * wide1);
                free[(j - PAD) * SIZE + i - PAD] = here;
                pixels.put(unit(here));
                int rgb = level.getNoiseBiome((x >> 2) + i - PAD, qy, (z >> 2) + j - PAD).value().getWaterColor();
                colors.put((byte) (rgb >> 16)).put((byte) (rgb >> 8)).put((byte) rgb).put((byte) -1);
            }
        }
        pixels.flip();
        room = free;
        colors.flip();
        boolean first = texture == 0;
        if (first) {
            texture = GL11.glGenTextures();
            tint = GL11.glGenTextures();
        }
        fill(UNIT, texture, pixels, first);
        fill(TINT_UNIT, tint, colors, first);
        MemoryUtil.memFree(colors);
    }

    private static void fill(int unit, int texture, ByteBuffer pixels, boolean first) {
        GlHelp.with2D(unit, texture, () -> {
            GlHelp.cleanUpload(() -> GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, SIZE, SIZE, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels));
            if (first) {
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            }
        });
    }

    // Lo hondo que es el mar en cada cuadro de 4 bloques (con uno de margen): 0 = tierra o casi, 1 = ocho bloques o más
    private static final int[] PROBES = { 1, 3, 5, 8 };
    private static final float[] ROOM = { 0.0f, 0.12f, 0.4f, 0.7f, 1.0f };

    private static float[] depths(ClientLevel level, int x, int z) {
        int wide = SIZE + 2;
        float[] out = new float[wide * wide];
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int j = 0; j < wide; j++) {
            for (int i = 0; i < wide; i++) {
                int deep = 0;
                while (deep < PROBES.length && level.getFluidState(pos.set(x + (i - 1) * 4 + 2, level.getSeaLevel() - PROBES[deep], z + (j - 1) * 4 + 2)).is(FluidTags.WATER)) {
                    deep++;
                }
                out[j * wide + i] = ROOM[deep];
            }
        }
        return out;
    }

    private static byte unit(double v) {
        return (byte) Math.round(Mth.clamp(v, 0.0, 1.0) * 255.0);
    }
}
