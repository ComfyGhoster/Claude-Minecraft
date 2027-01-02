package com.comfyghoster.comfysatmosphere.water;

import java.util.Random;

import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import com.comfyghoster.comfysatmosphere.Config;
import com.comfyghoster.comfysatmosphere.IrisCompat;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Camera;
import org.lwjgl.opengl.GL11;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

// LAS OLAS DE LA COSTA (opción shoreWaves), 2026-12-25: una SIMULACIÓN de agua hecha de píxeles (cubitos de 1 y 2 dieciseisavos de
// bloque) con física, en las costas del mar cerca del jugador. Sustituye a la lámina pintada sobre la arena de antes.
// - EL OLEAJE: trenes de olas que vienen del mar abierto hacia la orilla, con un periodo de 9 s con calma a 6 s con tormenta y una
//   velocidad que baja de ~2,5 a ~1 bloque/s al llegar a lo poco profundo (como las de verdad). La fase de cada ola se ACUMULA tick a
//   tick (fase += 1/20 s / periodo): así un cambio del viento cambia el ritmo poco a poco y nunca hace saltar la ola. Llegan desfasadas a
//   lo largo de la costa (un poco en diagonal y con irregularidades) y en grupos (cada pocas, una más grande).
// - LA CRESTA: al acercarse a la orilla la ola se levanta: nacen píxeles en la superficie que suben (la loma) y vuelven al agua; en la
//   zona de rompiente salen más y más altos, los de arriba más deprisa hacia delante que los de abajo: la cresta se curva y ROMPE.
// - LA FÍSICA de cada píxel (gravedad, aire, choques con los bloques reales, cohesión como masa de agua, espuma, resaca): SurfParticles.
// - EL MAPA de la costa (qué es mar, la orilla, las alturas): ShoreMap.
// Es SOLO VISUAL (no toca los bloques). Paso fijo de 1/40 s ligado a los ticks (se para en pausa) y dibujo interpolado: va igual a
// cualquier FPS. Todo se dibuja en un único lote por fotograma (solo las caras que se ven de cada cubito).
public final class ShoreWaves {
    private static ShoreMap map = new ShoreMap();
    // (el que se está construyendo, repartido en varios ticks)
    private static ShoreMap next = new ShoreMap();
    private static final SurfParticles P = new SurfParticles();
    private static final Random RANDOM = new Random();

    // Cuántas olas han pasado (crece 1 por periodo) y la del tick anterior
    private static double phase;
    private static double prevPhase;
    // La energía del mar (0 calma a 1 temporal), suavizada: cambia en segundos, no en cada ráfaga
    private static float energy = -1.0f;
    private static int scanTicks;
    private static BlockPos scannedAt;
    // (dirección fija del mar de fondo: las olas llegan algo en diagonal y "barren" la playa)
    private static final double SWELL_X = 0.6;
    private static final double SWELL_Z = 0.8;

    // Solo para el informe y las pruebas
    public static int quads;
    private static long physicsNanos;
    private static long physicsMax;
    private static int physicsTicks;
    private static int spawnedTotal;

    private ShoreWaves() {
    }

    public static void clear() {
        WaterCurrent.waves = null;
        map.clear();
        next.clear();
        P.clear();
        scannedAt = null;
        energy = -1.0f;
    }

    private static boolean enabled(ClientLevel level) {
        return Config.SHORE_WAVES.get() && !IrisCompat.shaderPackInUse() && Config.SHORE_WAVE_PIXELS.get() > 0 && level.dimensionType().hasSkyLight()
                && !level.dimensionType().hasCeiling();
    }

    // ---- Cada tick ----

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || !enabled(level)) {
            if (P.count > 0 || map.valid) {
                clear();
            }
            return;
        }
        // En pausa no pasa el tiempo para el agua
        if (mc.isPaused()) {
            return;
        }
        long t0 = System.nanoTime();
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        BlockPos camPos = BlockPos.containing(cam);
        int radius = Config.SHORE_WAVES_DISTANCE.get() + 3;
        // La costa se vuelve a mirar cada 2 segundos (con el mismo origen si no te has alejado: la arena mojada se conserva) o al moverte
        boolean far = scannedAt == null || Math.abs(scannedAt.getX() - camPos.getX()) > 8 || Math.abs(scannedAt.getZ() - camPos.getZ()) > 8
                || map.n != 2 * radius + 1;
        if (!next.building() && (far || ++scanTicks >= 40)) {
            scanTicks = 0;
            int cx = far ? camPos.getX() : scannedAt.getX();
            int cz = far ? camPos.getZ() : scannedAt.getZ();
            next.begin(cx, cz, camPos.getY(), radius);
            if (far) {
                scannedAt = new BlockPos(cx, camPos.getY(), cz);
            }
        }
        // (unas 8 filas por tick: el mapa nuevo tarda unos 7 ticks; el primero, de golpe en 2)
        if (next.building() && next.step(level, map.valid ? 8 : next.n / 2 + 1)) {
            next.takeWet(map);
            if (map.valid) {
                P.shift(map.ox - next.ox, map.oz - next.oz);
            } else {
                P.clear();
            }
            ShoreMap old = map;
            map = next;
            next = old;
            next.valid = false;
        }

        // La energía del mar: el viento de fondo (sin ráfagas), la lluvia y la tormenta. Se acerca a su valor en unos 5 segundos
        float wind = com.comfyghoster.comfysatmosphere.wind.Wind.baseStrength(level, 1.0f);
        float target = Mth.clamp((wind - 0.15f) / 1.0f, 0.0f, 1.0f) * 0.65f + level.getThunderLevel(1.0f) * 0.45f
                + level.getRainLevel(1.0f) * 0.1f;
        target = Mth.clamp(target, 0.0f, 1.0f);
        energy = energy < 0.0f ? target : energy + (target - energy) * 0.01f;
        double period = 9.0 - 3.0 * energy;
        prevPhase = phase;
        phase += 0.05 / period;
        if (phase > 1.0e6) {
            phase -= 1.0e6;
            prevPhase -= 1.0e6;
        }

        if (map.valid) {
            emit(level, cam, period);
            Vec3 dir = com.comfyghoster.comfysatmosphere.wind.Wind.direction(level, 1.0f);
            float windPush = 0.4f + 2.6f * energy;
            P.tick(map, 2, 0.025f, (float) dir.x * windPush, (float) dir.z * windPush);
            map.dryTick();
            // Para que empujen (WaterCurrent): la foto de las olas de este tick
            if (Config.SHORE_WAVE_BLOCKS.get() && Config.SHORE_WAVE_PUSH.get() && raiseSwell(1.0f)) {
                WaterCurrent.waves = new WaterCurrent.Waves(level.dimension(), map.ox, map.oz, map.n, swell.clone(), map.nx.clone(), map.nz.clone(), map.waterY.clone(),
                        map.dist.clone());
            } else {
                WaterCurrent.waves = null;
            }
        }
        long spent = System.nanoTime() - t0;
        physicsNanos += spent;
        physicsMax = Math.max(physicsMax, spent);
        physicsTicks++;
    }

    // ---- Las olas: dónde está cada cresta y los píxeles que nacen de ella ----

    // Ruido suave (0 a 1) para que las olas no lleguen en línea perfecta a lo largo de la costa
    private static float hash(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFF) / 65535.0f;
    }

    private static float noise(double x, double z) {
        int xi = Mth.floor(x);
        int zi = Mth.floor(z);
        float fx = (float) (x - xi);
        float fz = (float) (z - zi);
        fx = fx * fx * (3.0f - 2.0f * fx);
        fz = fz * fz * (3.0f - 2.0f * fz);
        float a = Mth.lerp(fx, hash(xi, zi), hash(xi + 1, zi));
        float b = Mth.lerp(fx, hash(xi, zi + 1), hash(xi + 1, zi + 1));
        return Mth.lerp(fz, a, b);
    }

    // La velocidad de la ola a esa distancia de la orilla (más lenta en lo poco profundo) y el tiempo que tarda en llegar a la orilla
    static float speed(float d) {
        return 0.9f + 0.25f * d;
    }

    private static float travel(float d) {
        return (float) (4.0 * Math.log(1.0 + 0.2778 * d));
    }

    // Lo grande que es cada ola: en grupos (cada 5 o 6 una serie más grande) y con algo de azar
    private static float group(long n) {
        float set = 0.75f + 0.35f * (float) Math.sin(n * (2.0 * Math.PI / 5.5));
        return set * (0.8f + 0.4f * hash((int) n, 77));
    }

    private static void emit(ClientLevel level, Vec3 cam, double period) {
        int max = Math.min(Config.SHORE_WAVE_PIXELS.get(), SurfParticles.CAP);
        if (P.count >= max) {
            return;
        }
        // Menos píxeles nuevos cuanto más cerca del máximo (el presupuesto nunca se pasa)
        float budget = Mth.clamp(1.8f * (1.0f - P.count / (float) max), 0.0f, 1.0f);
        float strength = Config.SHORE_WAVE_STRENGTH.get().floatValue();
        // La altura de las olas (en bloques): unos 2-3 píxeles con calma, más de medio bloque con temporal
        float h0 = (0.28f + 0.45f * energy) * strength;
        // Dónde rompen (bloques desde la orilla): más lejos cuanto más grandes
        float breakAt = 0.9f + 2.0f * h0;
        double range = Config.SHORE_WAVES_DISTANCE.get();
        float camX = (float) (cam.x - map.ox);
        float camZ = (float) (cam.z - map.oz);
        Vec3 look = Vec3.directionFromRotation(0.0f, Minecraft.getInstance().gameRenderer.getMainCamera().getYRot());
        // Cuántos píxeles por bloque de costa recorrido por la cresta y por bloque de altura de ola (rompiente y loma). Con más
        // presupuesto, más densa (el agua se ve más llena)
        float density = 70.0f + max * 0.05f;
        int n = map.n;
        for (int k = 0; k < map.emitterCount; k++) {
            int c = map.emitters[k];
            float d = map.dist[c] - 0.5f;
            if (d > breakAt + 3.5f || d < 0.0f) {
                continue;
            }
            int cxl = c % n;
            int czl = c / n;
            float centerX = cxl + 0.5f;
            float centerZ = czl + 0.5f;
            float ddx = centerX - camX;
            float ddz = centerZ - camZ;
            float dist = (float) Math.sqrt(ddx * ddx + ddz * ddz);
            if (dist > range) {
                continue;
            }
            // Más densa cerca de ti; detrás de la cámara, menos (no se ve)
            float weight = Mth.clamp(1.3f - dist / (float) range, 0.0f, 1.0f);
            if ((ddx * look.x + ddz * look.z) < -2.0f) {
                weight *= 0.3f;
            }
            if (weight <= 0.01f) {
                continue;
            }
            float c0 = speed(d);
            double wx = map.ox + centerX;
            double wz = map.oz + centerZ;
            double offset = (wx * SWELL_X + wz * SWELL_Z) / 45.0 + 0.6 * noise(wx / 26.0, wz / 26.0);
            double tau = travel(d) / period;
            double thetaNow = phase + tau + offset;
            double thetaPrev = prevPhase + tau + offset;
            long wave = Math.round(thetaNow);
            // Dónde está la cresta dentro de esta columna (a lo largo de la normal, hacia tierra), ahora y en el tick anterior
            float sNow = (float) ((thetaNow - wave) * c0 * period);
            float sPrev = (float) ((thetaPrev - wave) * c0 * period);
            float lo = Math.max(sPrev, -0.5f);
            float hi = Math.min(sNow, 0.5f);
            if (hi <= lo) {
                continue;
            }
            float amp = h0 * group(wave);
            boolean breaking = d <= breakAt;
            float nxc = map.nx[c];
            float nzc = map.nz[c];
            float ws = map.waterY[c];
            float expected;
            float ridge = 0.0f;
            if (breaking) {
                // (el frente que rompe deja el agua blanca por donde pasa)
                for (int s = 0; s < ShoreMap.WET; s++) {
                    float lateral = (s + 0.5f) / ShoreMap.WET - 0.5f;
                    if (RANDOM.nextFloat() < 0.75f) {
                        map.addFoam(centerX + nxc * hi - nzc * lateral, centerZ + nzc * hi + nxc * lateral, 1, (int) (150 + 105 * Math.min(1.0f, amp / 0.45f)));
                    }
                }
                expected = density * amp * (hi - lo) * weight * budget;
            } else {
                // La loma crece al acercarse a la rompiente (el fondo la levanta)
                ridge = 0.2f + 0.55f * (1.0f - (d - breakAt) / 3.5f);
                expected = density * 0.45f * amp * ridge * (hi - lo) * weight * budget;
            }
            int count = (int) expected;
            if (RANDOM.nextFloat() < expected - count) {
                count++;
            }
            for (int s = 0; s < count && P.count < max; s++) {
                float along = lo + RANDOM.nextFloat() * (hi - lo);
                float lateral = RANDOM.nextFloat() - 0.5f;
                float x = centerX + nxc * along - nzc * lateral;
                float z = centerZ + nzc * along + nxc * lateral;
                float f = RANDOM.nextFloat();
                float size = (RANDOM.nextFloat() < 0.35f ? 1.0f : 2.0f) / 16.0f;
                float jitter = (RANDOM.nextFloat() - 0.5f) * 0.25f * c0;
                if (breaking) {
                    // La rompiente: los de arriba (f alto) salen más altos y más deprisa hacia delante: el labio se curva y cae por delante
                    float up = (float) Math.sqrt(2.0f * 9.8f * amp * (0.3f + 0.7f * f));
                    float fwd = c0 * (0.75f + 1.05f * f * f) * (1.0f + 0.6f * energy);
                    float y = ws + size * 0.5f + 0.02f + f * amp * 0.25f;
                    P.spawn(x, y, z, nxc * fwd - nzc * jitter, up, nzc * fwd + nxc * jitter, SurfParticles.BREAKER,
                            f > 0.5f ? 0.95f : 0.3f + 0.3f * energy, size, 4.5f);
                } else {
                    // La loma: suben un poco y vuelven al agua mientras la cresta sigue (se ve pasar la ola)
                    float up = (float) Math.sqrt(2.0f * 9.8f * amp * ridge * (0.35f + 0.65f * f));
                    float fwd = c0 * 0.95f;
                    P.spawn(x, ws + size * 0.5f + 0.01f, z, nxc * fwd - nzc * jitter, up, nzc * fwd + nxc * jitter, SurfParticles.RIDGE,
                            ridge > 0.6f && f > 0.85f ? 0.4f : 0.0f, size, 2.0f);
                }
                spawnedTotal++;
            }
        }
    }

    // ---- Dibujo: un solo lote con todos los cubitos (y la arena mojada debajo) ----

    public static void render(Matrix4f modelView, Camera camera, float partialTick) {
        quads = 0;
        raised = false;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if ((P.count == 0 && map.wet.count == 0 && map.foam.count == 0 && map.emitterCount == 0) || level == null || !map.valid
                || com.comfyghoster.comfysatmosphere.IrisCompat.shaderPackInUse()) {
            return;
        }
        Vec3 c = camera.getPosition();
        float bx = (float) (map.ox - c.x);
        float by = (float) -c.y;
        float bz = (float) (map.oz - c.z);
        float day = Mth.clamp((level.getSkyDarken(partialTick) - 0.2f) / 0.8f, 0.0f, 1.0f);
        float pt = mc.isPaused() ? 1.0f : partialTick;

        Matrix4fStack stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.set(modelView);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();

        // La arena mojada: más oscura donde pasó el agua, secándose poco a poco (sin escribir profundidad: es una capa sobre la arena)
        if (map.wet.count > 0) {
            RenderSystem.depthMask(false);
            BufferBuilder wet = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            drawWet(wet, bx, by, bz, c);
            MeshData mesh = wet.build();
            if (mesh != null) {
                BufferUploader.drawWithShader(mesh);
            }
        }
        // Los bloques de agua de la ola (escriben profundidad: no se ven unos a través de otros)
        boolean blocks = Config.SHORE_WAVE_BLOCKS.get() && raiseSwell(pt);
        if (blocks && smoothStyle()) {
            raiseWater(bx, bz);
        } else if (blocks) {
            RenderSystem.depthMask(true);
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS);
            BufferBuilder water = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            drawSwell(water, bx, by, bz, day);
            MeshData mesh = water.build();
            if (mesh != null) {
                BufferUploader.drawWithShader(mesh);
            }
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
        }
        // La espuma que queda en el agua y en la arena
        if ((map.foam.count > 0 || blocks) && Config.SHORE_WAVE_FOAM.get() > 0.0) {
            RenderSystem.depthMask(false);
            BufferBuilder foam = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            drawFoam(foam, bx, by, bz, day, level.getGameTime() + pt);
            // (en el estilo realista, la espuma de la cresta ya la pinta el agua: ca_swellLight)
            if (blocks && !smoothStyle()) {
                drawCaps(foam, bx, by, bz, day, level.getGameTime() + pt);
            }
            MeshData mesh = foam.build();
            if (mesh != null) {
                BufferUploader.drawWithShader(mesh);
            }
        }
        // Los píxeles de agua: escriben profundidad (se tapan bien entre ellos y con lo que va después)
        if (P.count > 0) {
            RenderSystem.depthMask(true);
            BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            drawParticles(buffer, bx, by, bz, pt, day);
            MeshData mesh = buffer.build();
            if (mesh != null) {
                BufferUploader.drawWithShader(mesh);
            }
        }
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    // La espuma: un manto blanco recién rota la ola, que se abre en agujeros cada vez más grandes (encaje) hasta deshacerse. Los agujeros se mueven
    // despacio, como si hirviera
    private static void drawFoam(BufferBuilder buffer, float bx, float by, float bz, float day, double time) {
        int m = map.n * ShoreMap.WET;
        float cell = 1.0f / ShoreMap.WET;
        float range = Config.SHORE_WAVES_DISTANCE.get();
        float amount = Config.SHORE_WAVE_FOAM.get().floatValue();
        double drift = Math.floor(time / 4.0) * 0.06;
        for (int k = 0; k < map.foam.count; k++) {
            int i = map.foam.list[k];
            int cx = i % m;
            int cz = i / m;
            float x0 = cx * cell;
            float z0 = cz * cell;
            float x = x0 + bx;
            float z = z0 + bz;
            float xe = (cx + 1) * cell + bx;
            float ze = (cz + 1) * cell + bz;
            float fade = Mth.clamp((range - (float) Math.sqrt(x * x + z * z)) / 3.0f, 0.0f, 1.0f);
            int col = map.column(x0 + cell * 0.5f, z0 + cell * 0.5f);
            if (fade <= 0.0f || col < 0) {
                continue;
            }
            float v = Math.min(1.0f, (map.foam.value[i] & 255) / 255.0f * amount);
            // (fijo al mundo, no al mapa, que cambia de sitio contigo)
            int wx = map.ox * ShoreMap.WET + cx;
            int wz = map.oz * ShoreMap.WET + cz;
            float holes = 0.62f * noise(wx / 3.2 + drift, wz / 3.2 - drift) + 0.38f * hash(wx, wz);
            if (holes > v * 1.15f) {
                continue;
            }
            float y;
            if (map.type[col] == ShoreMap.LAND) {
                float h = map.groundAt(x0 + cell * 0.5f, z0 + cell * 0.5f);
                if (Float.isNaN(h)) {
                    continue;
                }
                y = h + 0.006f + by;
            } else if (map.type[col] == ShoreMap.NONE) {
                continue;
            } else {
                y = map.waterY[col] + 0.02f + by;
            }
            float lit = Math.max(0.12f, Math.max(map.light[col] * (0.22f + 0.78f * day), map.blockLight[col]));
            // (el borde de los agujeros, más fino y azulado)
            float thick = Mth.clamp((v * 1.15f - holes) * 3.0f, 0.0f, 1.0f);
            float r = Mth.lerp(thick, 0.78f, 0.97f) * lit;
            float g = Mth.lerp(thick, 0.9f, 0.99f) * lit;
            float b = Mth.lerp(thick, 0.95f, 1.0f) * lit;
            float a = Mth.lerp(thick, 0.5f, 0.92f) * fade;
            buffer.addVertex(x, y, z).setColor(r, g, b, a);
            buffer.addVertex(x, y, ze).setColor(r, g, b, a);
            buffer.addVertex(xe, y, ze).setColor(r, g, b, a);
            buffer.addVertex(xe, y, z).setColor(r, g, b, a);
            quads++;
        }
    }

    // ---- Los BLOQUES DE AGUA de la ola: mar adentro viene alta y ancha, hecha de bloques con la textura del agua de Minecraft, y va menguando hasta
    // desaparecer al llegar a la costa o a la roca, donde ya es todo píxeles y espuma. Solo se dibujan: no hay agua de más en el mundo

    // La altura de la ola en cada columna (0 = nada) y dónde la hay
    private static float[] swell = new float[0];

    private static float smooth(float from, float to, float v) {
        float t = Mth.clamp((v - from) / (to - from), 0.0f, 1.0f);
        return t * t * (3.0f - 2.0f * t);
    }

    private static boolean raiseSwell(float pt) {
        int n = map.n;
        if (swell.length != n * n) {
            swell = new float[n * n];
        } else {
            java.util.Arrays.fill(swell, 0.0f);
        }
        double period = 9.0 - 3.0 * Math.max(0.0f, energy);
        double now = Mth.lerp(pt, prevPhase, phase);
        float top = (1.25f + 0.9f * Math.max(0.0f, energy)) * Config.SHORE_WAVE_STRENGTH.get().floatValue();
        boolean any = false;
        HAS_WAVE.clear();
        for (int k = 0; k < map.emitterCount; k++) {
            int c = map.emitters[k];
            HAS_WAVE.set(c);
            float d = map.dist[c] - 0.5f;
            // (abundante lejos, nada en la orilla; y nace poco a poco mar adentro)
            float size = smooth(0.2f, 6.5f, d) * (1.0f - smooth(ShoreMap.OFFSHORE - 3.0f, ShoreMap.OFFSHORE - 0.5f, d));
            if (size <= 0.02f) {
                continue;
            }
            double wx = map.ox + c % n + 0.5;
            double wz = map.oz + c / n + 0.5;
            double theta = now + travel(d) / period + (wx * SWELL_X + wz * SWELL_Z) / 45.0 + 0.6 * noise(wx / 26.0, wz / 26.0);
            long wave = Math.round(theta);
            // Bloques desde la cresta: delante cae de golpe, detrás en rampa
            float s = (float) ((theta - wave) * speed(d) * period);
            float shape = s < 0.0f ? smooth(-2.0f, 0.0f, s) : 1.0f - smooth(0.0f, 4.5f, s);
            float h = top * Math.max(0.75f, group(wave)) * size * shape * (0.7f + 0.6f * noise(wx / 3.5 + wave * 7.3, wz / 3.5));
            // (en píxeles enteros, como todo)
            h = Math.round(h * 16.0f) / 16.0f;
            if (h > 0.0f) {
                swell[c] = h;
                any = true;
            }
        }
        return any;
    }

    private static void drawSwell(BufferBuilder buffer, float bx, float by, float bz, float day) {
        int n = map.n;
        float range = Config.SHORE_WAVES_DISTANCE.get();
        var atlas = Minecraft.getInstance().getTextureAtlas(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS);
        var sprite = atlas.apply(net.minecraft.resources.ResourceLocation.withDefaultNamespace("block/water_still"));
        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float vSpan = sprite.getV1() - v0;
        for (int k = 0; k < map.emitterCount; k++) {
            int c = map.emitters[k];
            float h = swell[c];
            if (h <= 0.0f) {
                continue;
            }
            int cx = c % n;
            int cz = c / n;
            float x = cx + bx;
            float z = cz + bz;
            // (el borde de este cuadro es justo el del siguiente: sumando 1 después, el último decimal no coincidía y quedaban rendijas)
            float xe = (cx + 1) + bx;
            float ze = (cz + 1) + bz;
            float fade = Mth.clamp((range - (float) Math.sqrt((x + 0.5f) * (x + 0.5f) + (z + 0.5f) * (z + 0.5f))) / 3.0f, 0.0f, 1.0f);
            if (fade <= 0.0f) {
                continue;
            }
            float lit = Math.max(0.12f, Math.max(map.light[c] * (0.22f + 0.78f * day), map.blockLight[c]));
            // (lo alto de la ola, más claro: le pasa la luz)
            float clear = 1.15f + 0.45f * Math.min(1.0f, h);
            int rgb = map.color[c];
            float r = Math.min(1.0f, ((rgb >> 16 & 255) / 255.0f * 0.85f + 0.12f) * clear) * lit;
            float g = Math.min(1.0f, ((rgb >> 8 & 255) / 255.0f * 0.85f + 0.12f) * clear) * lit;
            float b = Math.min(1.0f, ((rgb & 255) / 255.0f * 0.85f + 0.12f) * clear) * lit;
            float a = 0.86f * fade;
            float base = map.waterY[c] + by;
            float y = base + h;
            buffer.addVertex(x, y, z).setUv(u0, v0).setColor(r, g, b, a);
            buffer.addVertex(x, y, ze).setUv(u0, v0 + vSpan).setColor(r, g, b, a);
            buffer.addVertex(xe, y, ze).setUv(u1, v0 + vSpan).setColor(r, g, b, a);
            buffer.addVertex(xe, y, z).setUv(u1, v0).setColor(r, g, b, a);
            quads++;
            // Los lados que dan a una columna más baja
            side(buffer, cx > 0 ? swell[c - 1] : h, h, x, z, x, ze, base, u0, u1, v0, vSpan, r * 0.62f, g * 0.62f, b * 0.62f, a);
            side(buffer, cx < n - 1 ? swell[c + 1] : h, h, xe, ze, xe, z, base, u0, u1, v0, vSpan, r * 0.62f, g * 0.62f, b * 0.62f, a);
            side(buffer, cz > 0 ? swell[c - n] : h, h, xe, z, x, z, base, u0, u1, v0, vSpan, r * 0.8f, g * 0.8f, b * 0.8f, a);
            side(buffer, cz < n - 1 ? swell[c + n] : h, h, x, ze, xe, ze, base, u0, u1, v0, vSpan, r * 0.8f, g * 0.8f, b * 0.8f, a);
        }
    }

    private static void side(BufferBuilder buffer, float from, float to, float xa, float za, float xb, float zb, float base, float u0, float u1, float v0, float vSpan,
            float r, float g, float b, float a) {
        // (una ola de más de un bloque repite la textura)
        for (float low = from; low < to; low = (float) Math.floor(low + 1.0f)) {
            float high = Math.min(to, (float) Math.floor(low + 1.0f));
            float floor = (float) Math.floor(low);
            float vLow = v0 + vSpan * (1.0f - (low - floor));
            float vHigh = v0 + vSpan * (1.0f - (high - floor));
            buffer.addVertex(xa, base + high, za).setUv(u0, vHigh).setColor(r, g, b, a);
            buffer.addVertex(xa, base + low, za).setUv(u0, vLow).setColor(r, g, b, a);
            buffer.addVertex(xb, base + low, zb).setUv(u1, vLow).setColor(r, g, b, a);
            buffer.addVertex(xb, base + high, zb).setUv(u1, vHigh).setColor(r, g, b, a);
            quads++;
        }
    }

    // ---- EL ESTILO REALISTA (waterStyle): la ola es UNA superficie lisa en vez de bloques (idea del usuario, 2027-01-02). En el estilo pixel, los bloques de siempre

    private static boolean smoothStyle() {
        return Config.WATER_STYLE.get() == Config.WaterStyle.REALISTIC;
    }

    // Las cuatro esquinas de una columna: cada esquina, la media de las cuatro columnas que la comparten.
    private static final float[] CORNERS = new float[4];
    // Las columnas de agua por las que pasan olas (las que se dibujan)
    private static final java.util.BitSet HAS_WAVE = new java.util.BitSet();

    private static float corner(int cx, int cz) {
        int n = map.n;
        float sum = 0.0f;
        for (int j = -1; j <= 0; j++) {
            for (int i = -1; i <= 0; i++) {
                int x = cx + i;
                int z = cz + j;
                // (donde acaba la ola, a ras de agua: si no, quedaba un agujero hacia la columna de al lado, que no se dibuja)
                if (x < 0 || z < 0 || x >= n || z >= n || !HAS_WAVE.get(z * n + x)) {
                    return 0.0f;
                }
                sum += swell[z * n + x];
            }
        }
        return sum / 4.0f;
    }

    private static float[] corners(int cx, int cz) {
        CORNERS[0] = corner(cx, cz);
        CORNERS[1] = corner(cx, cz + 1);
        CORNERS[2] = corner(cx + 1, cz + 1);
        CORNERS[3] = corner(cx + 1, cz);
        return CORNERS;
    }

    // Las olas de choque LEVANTAN el agua de verdad (water_swell.glsl lee este mapa): así tienen su mismo color, su luz y sus reflejos
    static final int HEIGHTS_UNIT = 13;
    private static int heights;
    private static int heightsSize;
    private static java.nio.FloatBuffer heightsData;
    private static int heightsX;
    private static int heightsZ;
    private static boolean raised;

    private static void raiseWater(float bx, float bz) {
        int side = map.n + 1;
        if (heightsSize != side) {
            heightsSize = side;
            heightsData = org.lwjgl.system.MemoryUtil.memRealloc(heightsData, side * side);
        }
        float range = Config.SHORE_WAVES_DISTANCE.get();
        heightsData.clear();
        for (int cz = 0; cz < side; cz++) {
            for (int cx = 0; cx < side; cx++) {
                float h = corner(cx, cz);
                float x = cx + bx;
                float z = cz + bz;
                heightsData.put(h <= 0.0f ? 0.0f : h * Mth.clamp((range - Mth.sqrt(x * x + z * z)) / 3.0f, 0.0f, 1.0f));
            }
        }
        heightsData.flip();
        boolean first = heights == 0;
        if (first) {
            heights = GL11.glGenTextures();
        }
        com.comfyghoster.comfysatmosphere.GlHelp.with2D(HEIGHTS_UNIT, heights, () -> {
            com.comfyghoster.comfysatmosphere.GlHelp.cleanUpload(
                    () -> GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, org.lwjgl.opengl.GL30.GL_R32F, side, side, 0, GL11.GL_RED, GL11.GL_FLOAT, heightsData));
            if (first) {
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            }
        });
        heightsX = map.ox;
        heightsZ = map.oz;
        raised = true;
    }

    // Para el shader del agua: dónde está ese mapa (Swell lo manda con lo demás)
    static void sendHeights(int program) {
        int at = com.comfyghoster.comfysatmosphere.GlHelp.location(program, "ca_ShoreAt");
        if (!raised || !smoothStyle()) {
            org.lwjgl.opengl.GL20.glUniform4f(at, 0.0f, 0.0f, 0.0f, smoothStyle() ? 0.0f : 1.0f);
            return;
        }
        com.comfyghoster.comfysatmosphere.GlHelp.bind2D(HEIGHTS_UNIT, heights);
        Vec3 c = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        org.lwjgl.opengl.GL20.glUniform4f(at, (float) (c.x - heightsX), (float) (c.z - heightsZ), heightsSize, 0.0f);
    }

    // La altura en un punto de la columna (de 0 a 1 a cada lado), como la dibujan los dos triángulos del cuadrado (cortado de la esquina 0 a la 2)
    private static float slope(float h0, float h1, float h2, float h3, float fx, float fz) {
        return fz > fx ? h0 + (h1 - h0) * fz + (h2 - h1) * fx : h0 + (h3 - h0) * fx + (h2 - h3) * fz;
    }

    // La cresta de los bloques, con espuma: más cuanto más cerca de romper
    private static void drawCaps(BufferBuilder buffer, float bx, float by, float bz, float day, double time) {
        int n = map.n;
        float cell = 1.0f / ShoreMap.WET;
        float amount = Config.SHORE_WAVE_FOAM.get().floatValue();
        double drift = Math.floor(time / 4.0) * 0.06;
        for (int k = 0; k < map.emitterCount; k++) {
            int c = map.emitters[k];
            float h = swell[c];
            if (h < 0.2f) {
                continue;
            }
            int cx = c % n;
            int cz = c / n;
            float x = cx + bx;
            float z = cz + bz;
            if (x * x + z * z > 400.0f) {
                continue;
            }
            float white = (0.2f + 0.3f * (1.0f - smooth(1.0f, 7.0f, map.dist[c])) + 0.1f * Math.min(1.5f, h)) * amount;
            float lit = Math.max(0.12f, Math.max(map.light[c] * (0.22f + 0.78f * day), map.blockLight[c]));
            float y = map.waterY[c] + h + 0.006f + by;
            // (en la ola lisa, la espuma va pegada a la cuesta)
            boolean smooth = smoothStyle();
            float h0 = 0.0f;
            float h1 = 0.0f;
            float h2 = 0.0f;
            float h3 = 0.0f;
            if (smooth) {
                float[] at = corners(cx, cz);
                h0 = at[0];
                h1 = at[1];
                h2 = at[2];
                h3 = at[3];
                y = map.waterY[c] + 0.012f + by;
            }
            for (int i = 0; i < ShoreMap.WET * ShoreMap.WET; i++) {
                int px = i % ShoreMap.WET;
                int pz = i / ShoreMap.WET;
                int wx = (map.ox + cx) * ShoreMap.WET + px;
                int wz = (map.oz + cz) * ShoreMap.WET + pz;
                if (0.7f * noise(wx / 3.2 + drift, wz / 3.2 - drift) + 0.3f * hash(wx, wz) > white) {
                    continue;
                }
                float x0 = x + px * cell;
                float z0 = z + pz * cell;
                if (smooth) {
                    float fx = px * cell;
                    float fz = pz * cell;
                    buffer.addVertex(x0, y + slope(h0, h1, h2, h3, fx, fz), z0).setColor(0.95f * lit, 0.98f * lit, lit, 0.85f);
                    buffer.addVertex(x0, y + slope(h0, h1, h2, h3, fx, fz + cell), z0 + cell).setColor(0.95f * lit, 0.98f * lit, lit, 0.85f);
                    buffer.addVertex(x0 + cell, y + slope(h0, h1, h2, h3, fx + cell, fz + cell), z0 + cell).setColor(0.95f * lit, 0.98f * lit, lit, 0.85f);
                    buffer.addVertex(x0 + cell, y + slope(h0, h1, h2, h3, fx + cell, fz), z0).setColor(0.95f * lit, 0.98f * lit, lit, 0.85f);
                    quads++;
                    continue;
                }
                buffer.addVertex(x0, y, z0).setColor(0.95f * lit, 0.98f * lit, lit, 0.85f);
                buffer.addVertex(x0, y, z0 + cell).setColor(0.95f * lit, 0.98f * lit, lit, 0.85f);
                buffer.addVertex(x0 + cell, y, z0 + cell).setColor(0.95f * lit, 0.98f * lit, lit, 0.85f);
                buffer.addVertex(x0 + cell, y, z0).setColor(0.95f * lit, 0.98f * lit, lit, 0.85f);
                quads++;
            }
        }
    }

    private static void drawWet(BufferBuilder buffer, float bx, float by, float bz, Vec3 c) {
        int m = map.n * ShoreMap.WET;
        float cell = 1.0f / ShoreMap.WET;
        double range = Config.SHORE_WAVES_DISTANCE.get() + 2.0;
        for (int k = 0; k < map.wet.count; k++) {
            int i = map.wet.list[k];
            int wx = i % m;
            int wz = i / m;
            float x0 = wx * cell;
            float z0 = wz * cell;
            float dxw = x0 + bx;
            float dzw = z0 + bz;
            if (dxw * dxw + dzw * dzw > range * range) {
                continue;
            }
            float h = map.groundAt(x0 + cell * 0.5f, z0 + cell * 0.5f);
            if (Float.isNaN(h)) {
                continue;
            }
            float wet = (map.wet.value[i] & 255) / 255.0f;
            float a = 0.24f * Math.min(1.0f, wet * 1.6f);
            float y = h + 0.0035f + by;
            buffer.addVertex(dxw, y, dzw).setColor(0.06f, 0.04f, 0.02f, a);
            buffer.addVertex(dxw, y, dzw + cell).setColor(0.06f, 0.04f, 0.02f, a);
            buffer.addVertex(dxw + cell, y, dzw + cell).setColor(0.06f, 0.04f, 0.02f, a);
            buffer.addVertex(dxw + cell, y, dzw).setColor(0.06f, 0.04f, 0.02f, a);
            quads++;
        }
    }

    private static void drawParticles(BufferBuilder buffer, float bx, float by, float bz, float pt, float day) {
        float range = Config.SHORE_WAVES_DISTANCE.get();
        int n = map.n;
        for (int i = 0; i < P.count; i++) {
            float lx = Mth.lerp(pt, P.px[i], P.x[i]);
            float ly = Mth.lerp(pt, P.py[i], P.y[i]);
            float lz = Mth.lerp(pt, P.pz[i], P.z[i]);
            int col = map.column(lx, lz);
            if (col < 0) {
                continue;
            }
            float x = lx + bx;
            float y = ly + by;
            float z = lz + bz;
            float d2 = x * x + z * z;
            float fade = Mth.clamp((range - (float) Math.sqrt(d2)) / 3.0f, 0.0f, 1.0f);
            if (fade <= 0.0f) {
                continue;
            }
            // La luz del sitio (del cielo según la hora y de las antorchas)
            float lit = Math.max(0.12f, Math.max(map.light[col] * (0.22f + 0.78f * day), map.blockLight[col]));
            int rgb = map.color[col];
            float wr = ((rgb >> 16) & 255) / 255.0f;
            float wg = ((rgb >> 8) & 255) / 255.0f;
            float wb = (rgb & 255) / 255.0f;
            // Espuma: la de la cresta y la de los píxeles más rápidos (blanca); el resto, el agua del bioma aclarada (agua poco profunda)
            float speed2 = P.vx[i] * P.vx[i] + P.vy[i] * P.vy[i] + P.vz[i] * P.vz[i];
            float white = Math.max(P.foam[i], Mth.clamp((speed2 - 6.0f) / 10.0f, 0.0f, 0.7f));
            float r = Mth.lerp(white, 0.25f + 0.55f * wr, 0.93f) * lit;
            float g = Mth.lerp(white, 0.42f + 0.48f * wg, 0.96f) * lit;
            float b = Mth.lerp(white, 0.55f + 0.42f * wb, 1.0f) * lit;
            float a = Mth.lerp(white, 0.62f, 0.9f) * fade * Mth.clamp(P.life[i] / 0.4f, 0.0f, 1.0f);
            float s = P.size[i];
            float hw = s * 0.5f;
            float hh = hw;
            if ((P.flags[i] & (SurfParticles.GROUND | SurfParticles.FLOAT)) != 0) {
                // En la arena o flotando: una lámina de 1 píxel de alto y algo más ancha (se juntan en una capa de agua), en la rejilla de
                // 16 píxeles por bloque como las texturas
                hw = (s + 1.0f / 16.0f) * 0.5f;
                hh = 0.5f / 16.0f;
                x = Math.round((lx) * 16.0f) / 16.0f + bx;
                z = Math.round((lz) * 16.0f) / 16.0f + bz;
                y = ly - P.size[i] * 0.5f + hh + 0.004f + by;
            }
            cube(buffer, x, y, z, hw, hh, r, g, b, a);
        }
    }

    // Un cubito: solo las 3 caras que miran a la cámara (que está en el origen), con el sombreado de Minecraft por cara
    private static void cube(BufferBuilder buf, float x, float y, float z, float hw, float hh, float r, float g, float b, float a) {
        float x0 = x - hw;
        float x1 = x + hw;
        float y0 = y - hh;
        float y1 = y + hh;
        float z0 = z - hw;
        float z1 = z + hw;
        if (y1 < 0.0f) {
            buf.addVertex(x0, y1, z0).setColor(r, g, b, a);
            buf.addVertex(x0, y1, z1).setColor(r, g, b, a);
            buf.addVertex(x1, y1, z1).setColor(r, g, b, a);
            buf.addVertex(x1, y1, z0).setColor(r, g, b, a);
            quads++;
        } else if (y0 > 0.0f) {
            float k = 0.5f;
            buf.addVertex(x0, y0, z0).setColor(r * k, g * k, b * k, a);
            buf.addVertex(x1, y0, z0).setColor(r * k, g * k, b * k, a);
            buf.addVertex(x1, y0, z1).setColor(r * k, g * k, b * k, a);
            buf.addVertex(x0, y0, z1).setColor(r * k, g * k, b * k, a);
            quads++;
        }
        if (x1 < 0.0f || x0 > 0.0f) {
            float fx = x1 < 0.0f ? x1 : x0;
            float k = 0.62f;
            buf.addVertex(fx, y0, z0).setColor(r * k, g * k, b * k, a);
            buf.addVertex(fx, y1, z0).setColor(r * k, g * k, b * k, a);
            buf.addVertex(fx, y1, z1).setColor(r * k, g * k, b * k, a);
            buf.addVertex(fx, y0, z1).setColor(r * k, g * k, b * k, a);
            quads++;
        }
        if (z1 < 0.0f || z0 > 0.0f) {
            float fz = z1 < 0.0f ? z1 : z0;
            float k = 0.8f;
            buf.addVertex(x0, y0, fz).setColor(r * k, g * k, b * k, a);
            buf.addVertex(x1, y0, fz).setColor(r * k, g * k, b * k, a);
            buf.addVertex(x1, y1, fz).setColor(r * k, g * k, b * k, a);
            buf.addVertex(x0, y1, fz).setColor(r * k, g * k, b * k, a);
            quads++;
        }
    }

    // ---- Para las pruebas ----

    // El estado en una línea: partículas, columnas de rompiente, tiempo de física por tick (medio y máximo) desde la última vez
    public static String stats() {
        String s = String.format(java.util.Locale.ROOT,
                "particulas=%d emisores=%d energia=%.2f periodo=%.1fs fisica=%.3fms/tick (max %.3f) nacidas=%d reabsorbidas=%d paredes=%d caidas=%d mojadas=%d espuma=%d caras=%d",
                P.count, map.emitterCount, energy, 9.0 - 3.0 * Math.max(energy, 0.0f), physicsTicks > 0 ? physicsNanos / 1.0e6 / physicsTicks : 0.0,
                physicsMax / 1.0e6, spawnedTotal, P.absorbed, P.wallHits, P.plunges, map.wet.count, map.foam.count, quads);
        physicsNanos = 0;
        physicsMax = 0;
        physicsTicks = 0;
        return s;
    }

    // El sitio de mar a unos 6 bloques de la costa más cercano a (x, z): { x, z, hacia la costa x100, z x100 }, o null
    public static int[] offshore(double x, double z) {
        int[] best = null;
        double bestD = Double.MAX_VALUE;
        for (int k = 0; map.valid && k < map.emitterCount; k++) {
            int c = map.emitters[k];
            double wx = map.ox + c % map.n + 0.5;
            double wz = map.oz + c / map.n + 0.5;
            double d = (wx - x) * (wx - x) + (wz - z) * (wz - z);
            if (map.dist[c] >= 5.5f && map.dist[c] <= 7.0f && d < bestD) {
                bestD = d;
                best = new int[] { map.ox + c % map.n, map.oz + c / map.n, Math.round(map.nx[c] * 100), Math.round(map.nz[c] * 100) };
            }
        }
        return best;
    }

    // La orilla de arena más cercana a (x, z) con mar delante: {x, y del suelo, z, normal hacia el mar x100, z x100}, o null
    public static int[] nearestShore(double x, double z) {
        if (!map.valid) {
            return null;
        }
        int[] best = null;
        double bestD = Double.MAX_VALUE;
        int n = map.n;
        for (int i = 0; i < n * n; i++) {
            if (map.type[i] != ShoreMap.LAND || map.dist[i] > 1.01f || (map.nx[i] == 0.0f && map.nz[i] == 0.0f)) {
                continue;
            }
            int cx = i % n;
            int cz = i / n;
            float h = map.groundAt(cx + 0.5f, cz + 0.5f);
            // (una playa baja: el suelo justo por encima del agua, y otro bloque de arena plana detrás)
            int sea = map.column(cx + 0.5f + map.nx[i] * 1.2f, cz + 0.5f + map.nz[i] * 1.2f);
            int behind = map.column(cx + 0.5f - map.nx[i] * 1.5f, cz + 0.5f - map.nz[i] * 1.5f);
            if (sea < 0 || behind < 0 || map.type[sea] != ShoreMap.SEA || map.type[behind] != ShoreMap.LAND
                    || h - map.waterY[sea] > 0.3f) {
                continue;
            }
            // (y mar abierto delante: a 5 bloques sigue habiendo mar lejos de otra tierra)
            int open = map.column(cx + 0.5f + map.nx[i] * 5.0f, cz + 0.5f + map.nz[i] * 5.0f);
            if (open < 0 || map.type[open] != ShoreMap.SEA || map.dist[open] < 4.0f) {
                continue;
            }
            double wx = map.ox + cx + 0.5;
            double wz = map.oz + cz + 0.5;
            double d = (wx - x) * (wx - x) + (wz - z) * (wz - z);
            if (d < bestD) {
                bestD = d;
                best = new int[] { map.ox + cx, (int) Math.floor(h), map.oz + cz, Math.round(map.nx[i] * 100), Math.round(map.nz[i] * 100) };
            }
        }
        return best;
    }
}
