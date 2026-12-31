package com.comfyghoster.comfysmonitor.core;

import java.util.HashMap;

import com.comfyghoster.comfysmonitor.core.Snapshot.Stutter;

// Una SESIÓN de medida: un rato (10 minutos las automáticas, o lo que quieras las "en directo") en el que se apunta TODO lo que pasa,
// para guardar al final un informe del rato entero (no solo de los últimos segundos).
// Todo lo de aquí lo escribe y lo lee el hilo del muestreador (el dueño de los datos), salvo lo marcado como "volatile".
// Son contadores sencillos: cuántas fotos ha tenido cada mod, cuántos fotogramas y de cuánto, cuántos tirones... Al final se reparten
// y se ordenan una sola vez
public final class Session {
    public static final byte AUTO = 0;
    public static final byte LIVE = 1;

    public final byte type;
    public final long startWall;
    final long startNs;
    final String gameInfo;

    // ---- Fotos por mod (dibujo y servidor) y por método
    final int[] render = new int[ModResolver.MAX];
    final int[] server = new int[ModResolver.MAX];
    int renderTotal;
    int serverTotal;
    final int[] methods = new int[Sampler.MAX_METHODS];

    // ---- Tirones
    final int[] stutterTop = new int[ModResolver.MAX];
    final int[] stutterAny = new int[ModResolver.MAX];
    final float[] stutterMs = new float[ModResolver.MAX];
    float stutterMsTotal;
    int stutterCount;
    int renderStutters;
    int serverStutters;
    float worstStutter;
    static final int STUTTER_KEEP = 50;
    final Stutter[] stutters = new Stutter[STUTTER_KEEP];
    long stutterWritten;

    // ---- Fotogramas: un histograma (cuántos fotogramas duraron 0-0,5 ms, 0,5-1 ms...) para sacar la mediana y el 1 % bajo sin guardarlos
    static final int HIST = 1001;
    final int[] hist = new int[HIST];
    long frames;
    double frameMsSum;
    float frameMax;
    long nextFrame = -1;

    // ---- Ticks del servidor
    long ticks;
    double tickMsSum;
    float tickMax;
    int tickSpikes;
    long nextTick = -1;

    // ---- Línea de tiempo (para la gráfica de la sesión guardada): el fotograma más lento de cada trocito y la RAM.
    // Empieza con trocitos de 1 s; si la sesión es larga y se llena, se juntan de dos en dos (2 s, 4 s...)
    static final int TL = 600;
    final float[] tlMs = new float[TL];
    final boolean[] tlStutter = new boolean[TL];
    final float[] tlHeap = new float[TL];
    // La RAM libre del PC (MB): la MÍNIMA de cada trocito (0 = sin dato)
    final float[] tlFree = new float[TL];
    float sysFreeMinMb = -1.0f;
    double sysFreeSumMb;
    int sysFreeN;
    // Minecraft entero en el peor momento (MB), lo de fuera de Java en el peor momento, y lo mínimo que dejó ocupado una limpieza de Java
    float processMaxMb = -1.0f;
    float outsideJavaMaxMb = -1.0f;
    float liveMinMb = -1.0f;
    int tlCount;
    int tlBucketS = 1;

    // ---- Valores al empezar (para restar al final)
    // (la gráfica efecto a efecto: totales de cada efecto y fotogramas medidos, ver GpuSpans)
    java.util.Map<String, Double> spans0 = java.util.Map.of();
    long spanFrames0;
    // (el desglose del post-proceso y la espera del modo diagnóstico, ver GpuTimer)
    double[] postGpuSum0;
    double[] postCpuSum0;
    double syncWait0;
    long[] gc0;
    double[] gpuSum0;
    double[] cpuSum0;
    double gpuFrameSum0;
    double cpuFrameSum0;
    double tickSum0;
    long gpuFrames0;
    long cpuFrames0;
    final HashMap<EntityStats.TypeStat, long[]> entity0 = new HashMap<>();
    long frames0;
    long ticks0;
    long clientTicks0;
    final long[] alloc0 = new long[ModResolver.MAX];
    long allocTotal0;

    // ---- Medias de cada segundo
    double cpuSum;
    int cpuCount;
    double allocMbSum;
    int allocSeconds;

    // La carpeta del juego y el nombre de los archivos de esta sesión (sin ".txt"/".json"): sesion-<fecha-hora>-auto (o -directo)
    final java.io.File gameDir;
    final String base;
    // (para que el informe final y el del "cierre inesperado" no se escriban a la vez)
    volatile boolean finished;

    // ---- TPS: ticks del servidor por trocito (un jugador) y la hora del mundo al principio y al final de cada trocito (multijugador)
    final int[] tlTicks = new int[TL];
    // (trocitos con el juego en pausa: el servidor no hace ticks y no cuentan para el TPS)
    final boolean[] tlPaused = new boolean[TL];
    long pausedNs;
    private long lastCollectNs;
    final long[] tlGame0 = new long[TL];
    final long[] tlGameNs = new long[TL];
    long gameFirst = -1;
    long gameLast = -1;
    long gameFirstNs;
    long gameLastNs;
    long nextGame = -1;

    public Session(byte type, String gameInfo, java.io.File gameDir) {
        this.type = type;
        this.startWall = System.currentTimeMillis();
        this.startNs = System.nanoTime();
        this.gameInfo = gameInfo;
        this.gameDir = gameDir;
        this.base = "sesion-" + new java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", java.util.Locale.ROOT).format(new java.util.Date(startWall))
                + (type == LIVE ? "-directo" : "-auto");
        java.util.Arrays.fill(tlGame0, -1L);
    }

    // Al empezar (en el hilo del muestreador): apunta cómo están los contadores generales
    void begin() {
        gc0 = GcWatcher.totals();
        GcWatcher.takeMax();
        gpuSum0 = GpuTimer.GPU_SUM.clone();
        cpuSum0 = GpuTimer.CPU_SUM.clone();
        gpuFrameSum0 = GpuTimer.gpuFrameSum;
        cpuFrameSum0 = GpuTimer.cpuFrameSum;
        tickSum0 = GpuTimer.tickSum;
        gpuFrames0 = GpuTimer.gpuFrames;
        cpuFrames0 = GpuTimer.cpuFrames;
        spans0 = GpuSpans.totals();
        spanFrames0 = GpuSpans.frames;
        postGpuSum0 = GpuTimer.POST_GPU_SUM.clone();
        postCpuSum0 = GpuTimer.POST_CPU_SUM.clone();
        syncWait0 = GpuTimer.syncWaitSum;
        for (EntityStats.TypeStat st : EntityStats.STATS.values()) {
            entity0.put(st, new long[] { st.renderNs, st.renderCalls, st.tickNs, st.tickCalls, st.clientTickNs, st.clientTickCalls });
        }
        frames0 = FrameTimer.frames;
        ticks0 = FrameTimer.ticks;
        clientTicks0 = FrameTimer.clientTicks;
        System.arraycopy(AllocTracker.BYTES, 0, alloc0, 0, alloc0.length);
        allocTotal0 = AllocTracker.totalBytes;
        nextFrame = FrameTimer.frames;
        nextTick = FrameTimer.ticks;
        nextGame = FrameTimer.gtCount;
    }

    void addSample(byte thread, int mod, int method) {
        if (thread == FrameTimer.RENDER) {
            render[mod]++;
            renderTotal++;
        } else {
            server[mod]++;
            serverTotal++;
        }
        if (method >= 0) {
            methods[method]++;
        }
    }

    void addStutter(Stutter st) {
        stutters[(int) (stutterWritten % STUTTER_KEEP)] = st;
        stutterWritten++;
        stutterCount++;
        if (st.thread() == FrameTimer.SERVER) {
            serverStutters++;
        } else {
            renderStutters++;
        }
        worstStutter = Math.max(worstStutter, st.ms());
        stutterMsTotal += st.ms();
    }

    // Lee los fotogramas y ticks nuevos (los anillos los escriben otros hilos) y los suma
    void collect(long now, float heapMb) {
        long f = FrameTimer.frames;
        if (nextFrame < 0 || f - nextFrame > FrameTimer.CAP - 64) {
            nextFrame = Math.max(0, f - (FrameTimer.CAP - 64));
        }
        for (long k = nextFrame; k < f; k++) {
            int i = (int) (k & (FrameTimer.CAP - 1));
            float ms = FrameTimer.FRAME_MS[i];
            frames++;
            frameMsSum += ms;
            frameMax = Math.max(frameMax, ms);
            hist[Math.min(HIST - 1, (int) (ms * 2.0f))]++;
            timeline(FrameTimer.FRAME_END[i], ms, FrameTimer.FRAME_STUTTER[i], -1);
        }
        nextFrame = f;
        long t = FrameTimer.ticks;
        if (nextTick < 0 || t - nextTick > FrameTimer.TICK_CAP - 16) {
            nextTick = Math.max(0, t - (FrameTimer.TICK_CAP - 16));
        }
        for (long k = nextTick; k < t; k++) {
            int i = (int) (k & (FrameTimer.TICK_CAP - 1));
            float ms = FrameTimer.TICK_MS[i];
            ticks++;
            tickMsSum += ms;
            tickMax = Math.max(tickMax, ms);
            if (ms > 50.0f) {
                tickSpikes++;
            }
            int b = bucket(FrameTimer.TICK_END[i]);
            if (b >= 0) {
                tlTicks[b]++;
            }
        }
        nextTick = t;
        // La hora del mundo (para estimar el TPS de un servidor ajeno)
        long g = FrameTimer.gtCount;
        if (nextGame < 0 || g - nextGame > FrameTimer.GT_CAP - 16) {
            nextGame = Math.max(0, g - (FrameTimer.GT_CAP - 16));
        }
        for (long k = nextGame; k < g; k++) {
            int i = (int) (k & (FrameTimer.GT_CAP - 1));
            long time = FrameTimer.GT_TIME[i];
            long ns = FrameTimer.GT_NS[i];
            if (gameFirst < 0) {
                gameFirst = time;
                gameFirstNs = ns;
            }
            gameLast = time;
            gameLastNs = ns;
            int b = bucket(ns);
            if (b >= 0) {
                if (tlGame0[b] < 0) {
                    tlGame0[b] = time;
                    tlGameNs[b] = ns;
                }
            }
        }
        nextGame = g;
        // El rato en pausa (menú de Esc en un mundo de un jugador)
        if (Monitor.gamePaused && lastCollectNs > 0) {
            pausedNs += now - lastCollectNs;
            int b = bucket(now);
            if (b >= 0) {
                tlPaused[b] = true;
            }
        }
        lastCollectNs = now;
        if (heapMb >= 0) {
            int b = bucket(now);
            if (b >= 0) {
                tlHeap[b] = Math.max(tlHeap[b], heapMb);
            }
            long sysFree = GcWatcher.sysFree;
            if (sysFree > 0) {
                float free = sysFree / 1048576.0f;
                sysFreeMinMb = sysFreeMinMb < 0 ? free : Math.min(sysFreeMinMb, free);
                sysFreeSumMb += free;
                sysFreeN++;
                if (b >= 0) {
                    tlFree[b] = minKnown(tlFree[b], free);
                }
            }
            long process = GcWatcher.processMem;
            if (process > 0) {
                processMaxMb = Math.max(processMaxMb, process / 1048576.0f);
                long committed = GcWatcher.heapCommitted;
                if (committed > 0 && process > committed) {
                    outsideJavaMaxMb = Math.max(outsideJavaMaxMb, (process - committed) / 1048576.0f);
                }
            }
            long after = GcWatcher.afterGc;
            if (after > 0) {
                float live = after / 1048576.0f;
                liveMinMb = liveMinMb < 0 ? live : Math.min(liveMinMb, live);
            }
        }
    }

    // El menor de dos valores de RAM libre, sabiendo que 0 es "sin dato"
    private static float minKnown(float a, float b) {
        if (a <= 0) {
            return b;
        }
        return b <= 0 ? a : Math.min(a, b);
    }

    private void timeline(long atNs, float frameMs, boolean stutter, float heapMb) {
        int b = bucket(atNs);
        if (b >= 0 && frameMs >= 0) {
            tlMs[b] = Math.max(tlMs[b], frameMs);
            tlStutter[b] |= stutter;
        }
    }

    // El trocito de la línea de tiempo que toca a un instante (o -1 si es de antes de empezar). Si se llena, se juntan los trocitos de
    // dos en dos (el más lento de cada pareja, los ticks sumados...) y cada trocito pasa a durar el doble
    private int bucket(long atNs) {
        long sinceStart = atNs - startNs;
        if (sinceStart < 0) {
            return -1;
        }
        int bucket = (int) (sinceStart / (tlBucketS * 1_000_000_000L));
        while (bucket >= TL) {
            for (int k = 0; k < TL / 2; k++) {
                tlMs[k] = Math.max(tlMs[2 * k], tlMs[2 * k + 1]);
                tlStutter[k] = tlStutter[2 * k] || tlStutter[2 * k + 1];
                tlHeap[k] = Math.max(tlHeap[2 * k], tlHeap[2 * k + 1]);
                tlFree[k] = minKnown(tlFree[2 * k], tlFree[2 * k + 1]);
                tlTicks[k] = tlTicks[2 * k] + tlTicks[2 * k + 1];
                tlPaused[k] = tlPaused[2 * k] || tlPaused[2 * k + 1];
                int first = tlGame0[2 * k] >= 0 ? 2 * k : 2 * k + 1;
                tlGame0[k] = tlGame0[first];
                tlGameNs[k] = tlGameNs[first];
            }
            java.util.Arrays.fill(tlMs, TL / 2, TL, 0.0f);
            java.util.Arrays.fill(tlStutter, TL / 2, TL, false);
            java.util.Arrays.fill(tlHeap, TL / 2, TL, 0.0f);
            java.util.Arrays.fill(tlFree, TL / 2, TL, 0.0f);
            java.util.Arrays.fill(tlTicks, TL / 2, TL, 0);
            java.util.Arrays.fill(tlPaused, TL / 2, TL, false);
            java.util.Arrays.fill(tlGame0, TL / 2, TL, -1L);
            java.util.Arrays.fill(tlGameNs, TL / 2, TL, 0L);
            tlBucketS *= 2;
            tlCount = Math.min(tlCount, TL / 2);
            bucket = (int) (sinceStart / (tlBucketS * 1_000_000_000L));
        }
        tlCount = Math.max(tlCount, bucket + 1);
        return bucket;
    }

    // El TPS de cada trocito: en un mundo de un jugador, ticks / segundos; en un servidor ajeno, lo que avanzó la hora del mundo
    float[] tpsTimeline(boolean server, long now) {
        float[] out = new float[tlCount];
        // (el último trocito está a medias: se divide por lo que lleva, no por lo que dura)
        float lastSeconds = (float) Math.max(0.0, (now - startNs) / 1e9 - (double) (tlCount - 1) * tlBucketS);
        for (int b = 0; b < tlCount; b++) {
            float seconds = b == tlCount - 1 ? Math.min(tlBucketS, lastSeconds) : tlBucketS;
            if (server && !tlPaused[b] && seconds >= 0.5f) {
                out[b] = Math.min(20.0f, tlTicks[b] / seconds);
            } else {
                out[b] = -1.0f;
            }
        }
        if (!server) {
            // Servidor ajeno: de un aviso de la hora del mundo al siguiente (pueden faltar trocitos si el servidor va muy lento)
            int prev = -1;
            for (int b = 0; b < tlCount; b++) {
                if (tlGame0[b] < 0) {
                    continue;
                }
                if (prev >= 0 && tlGameNs[b] > tlGameNs[prev]) {
                    float tps = (float) Math.max(0.0, Math.min(20.0, (tlGame0[b] - tlGame0[prev]) / ((tlGameNs[b] - tlGameNs[prev]) / 1e9)));
                    for (int k = prev; k < b; k++) {
                        out[k] = tps;
                    }
                }
                prev = b;
            }
        }
        return out;
    }

    // El valor del histograma en un percentil (0,5 = mediana, 0,99 = el 1 % más lento)
    float percentile(double p) {
        long target = (long) Math.ceil(frames * p);
        long seen = 0;
        for (int b = 0; b < HIST; b++) {
            seen += hist[b];
            if (seen >= target && target > 0) {
                return b >= HIST - 1 ? frameMax : (b + 0.5f) / 2.0f;
            }
        }
        return frameMax;
    }

    // Los tirones guardados, del más nuevo al más viejo
    Stutter[] stutterList() {
        int n = (int) Math.min(stutterWritten, STUTTER_KEEP);
        Stutter[] out = new Stutter[n];
        for (int k = 0; k < n; k++) {
            out[k] = stutters[(int) ((stutterWritten - 1 - k) % STUTTER_KEEP)];
        }
        return out;
    }
}
