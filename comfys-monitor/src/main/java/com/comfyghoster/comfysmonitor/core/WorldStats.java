package com.comfyghoster.comfysmonitor.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

// PARTÍCULAS y SONIDOS por mod. Lo apuntan dos parches (ParticleEngineMixin y SoundEngineMixin), siempre en el hilo de dibujo y solo
// con el monitor encendido:
// - cada partícula / sonido nuevo suma 1 a su TIPO ("minecraft:flame", "alexsmobs:...") → muy barato (buscar en un mapa)
// - para saber QUÉ MOD la pidió, 1 de cada 16 veces se mira la pila de llamadas (quién llamó a "crea una partícula") y se cuenta x16
// Una vez por segundo, el muestreador calcula cuántas por segundo (media suavizada de los últimos segundos) y prepara la "vista"
// que lee el panel (WorldStats.view): así el panel no calcula nada
public final class WorldStats {
    private WorldStats() {
    }

    // ---- Contadores por "clave" (tipo de partícula, id de sonido). Solo los escribe el hilo de dibujo
    public static final class Keys {
        final int cap;
        final HashMap<Object, Integer> index = new HashMap<>();
        final String[] name;
        final int[] mod;
        final long[] count;
        final long[] byMod = new long[ModResolver.MAX];
        volatile int size;
        volatile long total;
        // (para los "por segundo": lo que había hace un segundo y la media suavizada)
        final long[] lastCount;
        final float[] rate;
        final long[] lastByMod = new long[ModResolver.MAX];
        final float[] rateByMod = new float[ModResolver.MAX];
        long lastTotal;
        float rateTotal;
        int spawnCounter;

        Keys(int cap) {
            this.cap = cap;
            name = new String[cap];
            mod = new int[cap];
            count = new long[cap];
            lastCount = new long[cap];
            rate = new float[cap];
        }

        int key(Object key, ResourceLocation id) {
            Integer i = index.get(key);
            if (i != null) {
                return i;
            }
            int n = size;
            if (n >= cap) {
                return -1;
            }
            name[n] = id == null ? String.valueOf(key) : id.toString();
            mod[n] = id == null ? ModResolver.OTHER : ModResolver.ofNamespace(id.getNamespace());
            index.put(key, n);
            size = n + 1;
            return n;
        }

        void add(int keyIndex) {
            if (keyIndex >= 0) {
                count[keyIndex]++;
            }
            total++;
            // Quién la pidió: 1 de cada 16 se mira la pila
            if ((++spawnCounter & 15) == 0) {
                int who = spawner();
                if (who >= 0 && who < byMod.length) {
                    byMod[who] += 16;
                }
            }
        }

        // Una vez por segundo (hilo del muestreador): las medias suavizadas (más o menos de los últimos 4 segundos)
        void second() {
            int n = size;
            for (int i = 0; i < n; i++) {
                long c = count[i];
                rate[i] += ((c - lastCount[i]) - rate[i]) * 0.25f;
                lastCount[i] = c;
            }
            int mods = ModResolver.count();
            for (int m = 0; m < mods; m++) {
                long c = byMod[m];
                rateByMod[m] += ((c - lastByMod[m]) - rateByMod[m]) * 0.25f;
                lastByMod[m] = c;
            }
            long t = total;
            rateTotal += ((t - lastTotal) - rateTotal) * 0.25f;
            lastTotal = t;
        }

        KeyRow[] topKeys(int max) {
            int n = size;
            List<KeyRow> rows = new ArrayList<>();
            float sum = Math.max(0.001f, rateTotal);
            for (int i = 0; i < n; i++) {
                if (rate[i] >= 0.05f) {
                    rows.add(new KeyRow(name[i], ModResolver.name(mod[i]), mod[i], rate[i], rate[i] * 100.0f / sum, count[i]));
                }
            }
            rows.sort((a, b) -> Float.compare(b.perSec(), a.perSec()));
            return rows.subList(0, Math.min(max, rows.size())).toArray(new KeyRow[0]);
        }

        KeyRow[] topMods(int max) {
            int n = ModResolver.count();
            List<KeyRow> rows = new ArrayList<>();
            float sum = 0;
            for (int m = 0; m < n; m++) {
                sum += rateByMod[m];
            }
            sum = Math.max(0.001f, sum);
            for (int m = 0; m < n; m++) {
                if (rateByMod[m] >= 0.05f) {
                    rows.add(new KeyRow(ModResolver.name(m), ModResolver.id(m), m, rateByMod[m], rateByMod[m] * 100.0f / sum, byMod[m]));
                }
            }
            rows.sort((a, b) -> Float.compare(b.perSec(), a.perSec()));
            return rows.subList(0, Math.min(max, rows.size())).toArray(new KeyRow[0]);
        }

        void clear() {
            // (lo llama el hilo del muestreador al "Reiniciar": solo pone a cero, no borra las claves)
            java.util.Arrays.fill(count, 0);
            java.util.Arrays.fill(lastCount, 0);
            java.util.Arrays.fill(rate, 0);
            java.util.Arrays.fill(byMod, 0);
            java.util.Arrays.fill(lastByMod, 0);
            java.util.Arrays.fill(rateByMod, 0);
            total = 0;
            lastTotal = 0;
            rateTotal = 0;
        }
    }

    // Una fila para el panel: nombre, de qué mod, cuántas por segundo, qué parte del total y cuántas en total
    public record KeyRow(String name, String mod, int index, float perSec, float pct, long total) {
    }

    public static final Keys PARTICLES = new Keys(1024);
    public static final Keys SOUNDS = new Keys(2048);

    // Partículas vivas ahora mismo (se cuenta 2 veces por segundo) y lo que tardan: lógica (tick) y dibujo
    public static volatile int particlesActive;
    public static volatile int particlesActiveMax;
    static long particleTickNs;
    static long particleTicks;
    static long particleRenderNs;
    static long particleRenders;
    private static long tickStart;
    private static long renderStart;
    private static long lastTickNs;
    private static long lastTicks;
    private static long lastRenderNs;
    private static long lastRenders;
    private static float tickMsPerTick;
    private static float renderMsPerFrame;
    private static long nextActiveCount;

    // ---- Lo que llaman los parches (hilo de dibujo)

    public static void particleCreated(ParticleOptions options) {
        try {
            Object type = options.getType();
            int k = PARTICLES.index.containsKey(type) ? PARTICLES.index.get(type) : PARTICLES.key(type, BuiltInRegistries.PARTICLE_TYPE.getKey(options.getType()));
            if (k >= 0) {
                PARTICLES.count[k]++;
            }
        } catch (Throwable ignored) {
            // (medir nunca debe romper el juego)
        }
    }

    // Cada partícula que entra al motor (también las que no pasan por createParticle: las de romper bloques...)
    public static void particleAdded() {
        long start = System.nanoTime();
        PARTICLES.add(-1);
        hookNs += System.nanoTime() - start;
    }

    public static void soundPlayed(ResourceLocation id) {
        try {
            int k = SOUNDS.key(id, id);
            SOUNDS.add(k);
        } catch (Throwable ignored) {
            // (medir nunca debe romper el juego)
        }
    }

    public static void particleTickStart() {
        tickStart = System.nanoTime();
    }

    public static void particleTickEnd() {
        if (tickStart != 0) {
            particleTickNs += System.nanoTime() - tickStart;
            particleTicks++;
            tickStart = 0;
        }
    }

    public static void particleRenderStart() {
        renderStart = System.nanoTime();
    }

    public static void particleRenderEnd() {
        if (renderStart != 0) {
            particleRenderNs += System.nanoTime() - renderStart;
            particleRenders++;
            renderStart = 0;
        }
    }

    // 2 veces por segundo (hilo de dibujo, monitor encendido): cuántas partículas hay vivas
    public static void countActive(long now) {
        if (now < nextActiveCount) {
            return;
        }
        nextActiveCount = now + 500_000_000L;
        try {
            var engine = net.minecraft.client.Minecraft.getInstance().particleEngine;
            if (engine != null) {
                int n = Integer.parseInt(engine.countParticles());
                particlesActive = n;
                particlesActiveMax = Math.max(particlesActiveMax, n);
            }
        } catch (Throwable ignored) {
            // (si falla, se queda el último valor)
        }
    }

    // ---- ¿Quién llamó? Se mira la pila desde fuera del motor de partículas hacia atrás: el primer mod que aparece (que no sea este)
    private static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);

    static int spawner() {
        long start = System.nanoTime();
        try {
            return WALKER.walk(frames -> {
                Iterator<StackWalker.StackFrame> it = frames.iterator();
                int n = 0;
                while (it.hasNext() && n++ < 32) {
                    StackWalker.StackFrame f = it.next();
                    String method = f.getMethodName();
                    // (se saltan las líneas de este propio contador: su clase y sus parches dentro de Minecraft)
                    if (f.getDeclaringClass().getName().startsWith(SELF_PACKAGE) || method.contains("comfysmonitor$")) {
                        continue;
                    }
                    int m = ModResolver.ofFrame(f.getDeclaringClass(), method);
                    if (m >= ModResolver.FIRST_MOD) {
                        return m;
                    }
                }
                return ModResolver.VANILLA;
            });
        } catch (Throwable t) {
            return ModResolver.VANILLA;
        } finally {
            walkNs += System.nanoTime() - start;
            walks++;
        }
    }

    private static final String SELF_PACKAGE = "com.comfyghoster.comfysmonitor.core.";
    // (para medir lo que cuesta: tiempo total mirando pilas y cuántas veces)
    public static long walkNs;
    public static long walks;
    public static long hookNs;

    // ---- La vista del panel (la prepara el muestreador una vez por segundo)
    public record View(int particlesActive, int particlesActiveMax, float particlesPerSec, float particleTickMs, float particleRenderMs,
            KeyRow[] particleTypes, KeyRow[] particleMods, float soundsPerSec, KeyRow[] soundTypes, KeyRow[] soundMods) {
    }

    public static volatile View view = new View(0, 0, 0, 0, 0, new KeyRow[0], new KeyRow[0], 0, new KeyRow[0], new KeyRow[0]);

    // Una vez por segundo, en el hilo del muestreador
    static void second(boolean publish) {
        PARTICLES.second();
        SOUNDS.second();
        long ticksNow = particleTicks;
        long tickNs = particleTickNs;
        if (ticksNow > lastTicks) {
            tickMsPerTick += ((tickNs - lastTickNs) / 1e6f / (ticksNow - lastTicks) - tickMsPerTick) * 0.3f;
        }
        lastTicks = ticksNow;
        lastTickNs = tickNs;
        long rendersNow = particleRenders;
        long renderNs = particleRenderNs;
        if (rendersNow > lastRenders) {
            renderMsPerFrame += ((renderNs - lastRenderNs) / 1e6f / (rendersNow - lastRenders) - renderMsPerFrame) * 0.3f;
        }
        lastRenders = rendersNow;
        lastRenderNs = renderNs;
        if (publish) {
            view = new View(particlesActive, particlesActiveMax, PARTICLES.rateTotal, tickMsPerTick, renderMsPerFrame, PARTICLES.topKeys(15),
                    PARTICLES.topMods(10), SOUNDS.rateTotal, SOUNDS.topKeys(12), SOUNDS.topMods(8));
        }
    }

    static void clear() {
        PARTICLES.clear();
        SOUNDS.clear();
        particlesActiveMax = particlesActive;
    }
}
