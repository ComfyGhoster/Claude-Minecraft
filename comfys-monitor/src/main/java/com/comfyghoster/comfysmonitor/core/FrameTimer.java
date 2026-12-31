package com.comfyghoster.comfysmonitor.core;

import java.util.concurrent.ConcurrentLinkedQueue;

// Cronómetro de fotogramas (dibujo) y de ticks (servidor).
// Un "fotograma" es cada imagen que se dibuja (60 por segundo = 60 FPS: cada una tarda 16,7 ms). Un "tick" es cada paso de la lógica del
// juego (20 por segundo: cada uno debería tardar menos de 50 ms). Un "tirón" (stutter) es un fotograma que tarda mucho más de lo normal:
// el juego se congela un instante.
//
// Los datos se guardan en "anillos": tablas de tamaño fijo donde, al llegar al final, se vuelve a escribir desde el principio (así nunca
// crecen ni crean basura). Cada anillo lo escribe UN solo hilo (el de dibujo o el del servidor); los demás solo lo leen
public final class FrameTimer {
    public static final int CAP = 8192;
    // Fotogramas (los escribe el hilo de dibujo)
    public static final float[] FRAME_MS = new float[CAP];
    public static final long[] FRAME_END = new long[CAP];
    public static final boolean[] FRAME_STUTTER = new boolean[CAP];
    public static volatile long frames;
    private static long lastPre;

    // Ticks del servidor (los escribe el hilo del servidor)
    public static final int TICK_CAP = 2048;
    public static final float[] TICK_MS = new float[TICK_CAP];
    public static final long[] TICK_END = new long[TICK_CAP];
    public static volatile long ticks;
    private static long tickStart;

    // La "hora del mundo" (cuántos ticks lleva el mundo) cada vez que la manda el servidor (cada 20 ticks suyos), con la hora real. En un
    // servidor de otra persona no podemos medir sus ticks, pero sí ver a qué velocidad avanza: 20 por segundo = va bien (TPS estimado)
    public static final int GT_CAP = 512;
    public static final long[] GT_TIME = new long[GT_CAP];
    public static final long[] GT_NS = new long[GT_CAP];
    public static volatile long gtCount;
    // (true mientras el cliente adelanta la hora él solo en su tick: esa vez no es el servidor quien la manda)
    public static boolean inClientTimeTick;

    public static void clientGameTime(long gameTime, long now) {
        int i = (int) (gtCount & (GT_CAP - 1));
        GT_TIME[i] = gameTime;
        GT_NS[i] = now;
        gtCount = gtCount + 1;
    }

    // Ticks del cliente (los escribe el hilo de dibujo): cuánto tardan en este fotograma
    private static long clientTickStart;
    static long clientTickNsThisFrame;
    // (los ticks del cliente van ANTES de dibujar: al empezar el fotograma se guarda lo que tardaron, para la pestaña Gráfica)
    static long clientTickNsLastFrame;
    public static volatile long clientTicks;

    // Los fotogramas y ticks lentos, para que el muestreador los analice (con un poco de retraso, cuando ya tiene todas sus fotos)
    public record Spike(long startNs, long endNs, float ms, byte thread) {
    }

    static final ConcurrentLinkedQueue<Spike> SPIKES = new ConcurrentLinkedQueue<>();

    public static final byte RENDER = 0;
    public static final byte SERVER = 1;

    private static long seenReset;

    private FrameTimer() {
    }

    // Al empezar cada fotograma (RenderFrameEvent.Pre). "fpsLimit": el límite de FPS que se aplica ahora (para no contar como tirones
    // los fotogramas lentos a propósito, p. ej. en un menú a 60 FPS o con el juego minimizado)
    public static void framePre(long now, int fpsLimit) {
        if (seenReset != Monitor.resetGeneration) {
            seenReset = Monitor.resetGeneration;
            frames = 0;
            lastPre = 0;
        }
        if (lastPre != 0) {
            long dt = now - lastPre;
            float ms = dt / 1_000_000.0f;
            boolean stutter = false;
            if (ms < 30_000.0f) {
                float threshold = Math.max(50.0f, Monitor.stutterMultiplier * Sampler.medianFrameMs);
                // (con un límite bajo, p. ej. ventana minimizada, un fotograma lento es normal)
                float limitMs = fpsLimit > 0 && fpsLimit < 260 ? 1000.0f / fpsLimit : 0.0f;
                stutter = ms > threshold && ms > limitMs * 2.5f;
            }
            int i = (int) (frames & (CAP - 1));
            FRAME_MS[i] = ms;
            FRAME_END[i] = now;
            FRAME_STUTTER[i] = stutter;
            frames = frames + 1;
            if (stutter && SPIKES.size() < 64) {
                SPIKES.add(new Spike(lastPre, now, ms, RENDER));
                Sampler.lastStutterNs = now;
            }
        }
        lastPre = now;
        clientTickNsLastFrame = clientTickNsThisFrame;
        clientTickNsThisFrame = 0;
    }

    // Si el monitor se apaga, se olvida el último fotograma (si no, al volver a encenderlo el primero parecería larguísimo)
    public static void pause() {
        lastPre = 0;
    }

    public static void clientTickPre(long now) {
        clientTickStart = now;
    }

    public static void clientTickPost(long now) {
        if (clientTickStart != 0) {
            clientTickNsThisFrame += now - clientTickStart;
            clientTickStart = 0;
            clientTicks = clientTicks + 1;
        }
    }

    public static void serverTickPre(long now) {
        tickStart = now;
        EntityStats.resetServerDepth();
    }

    public static void serverTickPost(long now) {
        if (tickStart == 0) {
            return;
        }
        long dt = now - tickStart;
        tickStart = 0;
        float ms = dt / 1_000_000.0f;
        int i = (int) (ticks & (TICK_CAP - 1));
        TICK_MS[i] = ms;
        TICK_END[i] = now;
        ticks = ticks + 1;
        // Un tick "tirón": más de 50 ms y mucho más lento de lo normal (si todos van lentos, es un TPS bajo, no un tirón)
        if (ms > Math.max(50.0f, Monitor.stutterMultiplier * Sampler.medianTickMs) && ms < 60_000.0f && SPIKES.size() < 64) {
            SPIKES.add(new Spike(now - dt, now, ms, SERVER));
        }
    }

    public static void serverStopped() {
        tickStart = 0;
    }
}
