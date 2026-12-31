package com.comfyghoster.comfysmonitor.core;

import java.util.HashMap;
import java.util.List;
import java.util.concurrent.locks.LockSupport;

import com.comfyghoster.comfysmonitor.core.FrameTimer.Spike;
import com.comfyghoster.comfysmonitor.core.Snapshot.Stutter;

// El MUESTREADOR: un hilo propio del monitor que, cada pocos milisegundos (10 por defecto), saca una "foto" de la pila de llamadas del
// hilo de dibujo y del hilo del servidor. Una foto dice qué función se estaba ejecutando justo en ese instante; con muchas fotos se sabe
// en qué se va el tiempo (si el 30 % de las fotos caen en un mod, ese mod se lleva más o menos el 30 % del tiempo). Es lo que hacen los
// "profilers" de verdad (como Spark), pero contado de forma fácil.
//
// Este hilo también hace todo lo pesado (analizar los tirones, ordenar los mods, preparar el resumen), para que el hilo de dibujo no
// tenga que hacerlo. Si el monitor está apagado, duerme (no gasta nada)
public final class Sampler implements Runnable {
    // ---- Las fotos, en un anillo de tamaño fijo (unos 80 s a 100 fotos por segundo de cada hilo)
    static final int CAP = 16384;
    final long[] time = new long[CAP];
    final byte[] thread = new byte[CAP];
    final short[] mod = new short[CAP];
    final int[] method = new int[CAP];
    int head;
    long total;

    // ---- Los métodos vistos (para "los métodos que más gastan" de cada mod)
    static final int MAX_METHODS = 32768;
    final String[] methodName = new String[MAX_METHODS];
    final short[] methodMod = new short[MAX_METHODS];
    int methodCount;
    private final HashMap<String, HashMap<String, Integer>> methodIds = new HashMap<>();

    // ---- Puntuación de tirones de cada mod (desde que se abrió el juego o se reinició)
    final int[] stutterTop = new int[ModResolver.MAX];
    final int[] stutterAny = new int[ModResolver.MAX];
    final float[] stutterMs = new float[ModResolver.MAX];
    float stutterMsTotal;

    // ---- Los últimos 50 tirones
    static final int STUTTER_CAP = 50;
    final Stutter[] stutters = new Stutter[STUTTER_CAP];
    long stutterCount;

    // Lo que tarda cada foto (para enseñar cuánto gasta el propio monitor)
    long sampleCostNs;
    long sampleCostWindowStart;
    float costPct;

    // La duración "normal" de un fotograma (mediana): con ella se decide qué es un tirón
    public static volatile float medianFrameMs = 16.7f;
    // (lo normal de un tick del servidor: un tick lento solo es un "tirón" si tarda más de 50 ms Y mucho más de lo normal; si TODOS van
    // lentos, eso no son tirones sino un TPS bajo, y se ve en el TPS)
    public static volatile float medianTickMs = 5.0f;
    public static volatile long lastStutterNs;

    // ---- La sesión que se está grabando (o null) y las peticiones del hilo de dibujo para empezarla o acabarla.
    // Una "cola" (ConcurrentLinkedQueue) es una fila de espera que pueden usar varios hilos a la vez: el de dibujo deja la petición y el
    // muestreador la recoge en su siguiente vuelta
    volatile Session session;

    record EndRequest(Session session, String reason, boolean complete, java.io.File gameDir, java.util.concurrent.CountDownLatch done) {
    }

    private static final java.util.concurrent.ConcurrentLinkedQueue<Object> REQUESTS = new java.util.concurrent.ConcurrentLinkedQueue<>();

    public static void requestStart(Session s) {
        REQUESTS.add(s);
        wake();
    }

    public static void requestEnd(Session s, String reason, boolean complete, java.io.File gameDir, java.util.concurrent.CountDownLatch done) {
        REQUESTS.add(new EndRequest(s, reason, complete, gameDir, done));
        wake();
    }

    private void processRequests(long now) {
        Object request;
        while ((request = REQUESTS.poll()) != null) {
            if (request instanceof Session s) {
                try {
                    s.begin();
                    session = s;
                } catch (Throwable t) {
                    Monitor.LOG.error("[Comfy's Monitor] No se pudo empezar la sesión", t);
                }
            } else if (request instanceof EndRequest e) {
                finishSession(e, now);
            }
        }
    }

    // Acaba una sesión: reparte y ordena lo apuntado UNA vez, escribe el informe (.txt) y su resumen (.json) para el histórico, y borra los
    // guardados de seguridad ("-parcial")
    private void finishSession(EndRequest e, long now) {
        try {
            Session s = e.session();
            synchronized (SESSION_LOCK) {
                if (session == s) {
                    session = null;
                }
                if (s.finished) {
                    return;
                }
                s.finished = true;
            }
            s.collect(now, GcWatcher.heapUsed / 1048576.0f);
            Snapshot snap = builder.buildSession(s, now, e.reason(), e.complete(), true);
            if (!e.complete()) {
                snap.lastSeconds = lastSecondsText(now);
                // ¿Hubo un crash mientras tanto? (p. ej. el servidor del mundo se cayó y te sacó al menú): se enlaza su informe de error
                CrashReports.link(snap, e.gameDir(), s.startWall - 5_000L, System.currentTimeMillis() + 5_000L);
                if (snap.crashFile != null) {
                    snap.interrupted = true;
                    snap.endReason = snap.crashFile.endsWith("-server.txt") ? "interrumpida por un crash del servidor del mundo"
                            : "interrumpida por un cierre inesperado (crash)";
                    Severity.apply(snap);
                }
            }
            ReportWriter.writeSession(snap, e.gameDir(), s.gameInfo);
            ReportWriter.deletePartial(e.gameDir(), s.base);
            History.prune(e.gameDir());
            History.markDirty();
        } catch (Throwable t) {
            Monitor.LOG.error("[Comfy's Monitor] No se pudo guardar la sesión", t);
        } finally {
            if (e.done() != null) {
                e.done().countDown();
            }
        }
    }

    // (para que el final normal y el del cierre inesperado no escriban la misma sesión a la vez)
    private static final Object SESSION_LOCK = new Object();

    // ---- Guardado de seguridad: cada 30 s, mientras graba una sesión, se escribe tal como va ("-parcial"). Si el juego se cierra de
    // golpe o se congela y hay que matarlo, al abrirlo otra vez se recupera desde ahí
    private long nextCheckpoint;

    private void checkpoint(long now) {
        Session s = session;
        if (s == null) {
            nextCheckpoint = 0;
            return;
        }
        if (nextCheckpoint == 0) {
            // (el primero, a los 10 s; luego, cada 30 s)
            nextCheckpoint = now + 10_000_000_000L;
            return;
        }
        if (now < nextCheckpoint) {
            return;
        }
        nextCheckpoint = now + 30_000_000_000L;
        try {
            Snapshot snap = builder.buildSession(s, now, "en curso (guardado de seguridad)", false, false);
            snap.lastSeconds = lastSecondsText(now);
            ReportWriter.writePartial(snap, s.gameDir, s.gameInfo);
        } catch (Throwable t) {
            Monitor.LOG.warn("[Comfy's Monitor] No se pudo hacer el guardado de seguridad: {}", t.toString());
        }
    }

    // ---- Al cerrarse Java (también tras un crash: Minecraft escribe su informe de error y llama a System.exit, y entonces Java avisa a
    // los "shutdown hooks"). Si una sesión sigue abierta, el cierre no fue normal: se guarda con lo que haya, enlazando el informe de
    // error si lo hay. Rápido, sin tocar OpenGL ni nada de Minecraft: solo los datos ya apuntados
    // (al cerrarse Java: el muestreador termina su vuelta y se para)
    private static volatile boolean stopping;

    private static void onShutdown() {
        try {
            stopping = true;
            Thread w = worker;
            if (w != null && w != Thread.currentThread()) {
                LockSupport.unpark(w);
                w.join(500);
            }
            Session s;
            synchronized (SESSION_LOCK) {
                s = INSTANCE.session;
                if (s == null || s.finished) {
                    return;
                }
                s.finished = true;
                INSTANCE.session = null;
            }
            long now = System.nanoTime();
            Snapshot snap = INSTANCE.builder.buildSession(s, now, "interrumpida por un cierre inesperado (crash)", false, true);
            snap.interrupted = true;
            snap.lastSeconds = INSTANCE.lastSecondsText(now);
            CrashReports.link(snap, s.gameDir, s.startWall - 5_000L, System.currentTimeMillis() + 5_000L);
            Severity.apply(snap);
            ReportWriter.writeSession(snap, s.gameDir, s.gameInfo);
            ReportWriter.deletePartial(s.gameDir, s.base);
        } catch (Throwable t) {
            // (en un cierre no se puede hacer mucho más)
        }
    }

    // ---- "Lo último antes del cierre": qué pasaba en los últimos 30 s (tirones, quién trabajaba, memoria, FPS y TPS). Ayuda a entender
    // un crash o un cuelgue
    String lastSecondsText(long now) {
        long window = 30_000_000_000L;
        StringBuilder b = new StringBuilder(1024);
        // FPS y el peor fotograma
        long f = FrameTimer.frames;
        int frames = 0;
        double sum = 0;
        float worst = 0;
        for (long k = f - 1; k >= 0 && k > f - FrameTimer.CAP + 32; k--) {
            int i = (int) (k & (FrameTimer.CAP - 1));
            if (now - FrameTimer.FRAME_END[i] > window) {
                break;
            }
            frames++;
            sum += FrameTimer.FRAME_MS[i];
            worst = Math.max(worst, FrameTimer.FRAME_MS[i]);
        }
        b.append("- FPS: ").append(frames == 0 ? "?" : Fmt.dec(1000.0 * frames / Math.max(1.0, sum), 0, true)).append(" de media · peor fotograma ")
                .append(Fmt.dec(worst, 0, true)).append(" ms");
        if (frames > 0) {
            long lastEnd = FrameTimer.FRAME_END[(int) ((f - 1) & (FrameTimer.CAP - 1))];
            b.append(" · el último fotograma acabó hace ").append(Fmt.dec((now - lastEnd) / 1e9, 1, true)).append(" s");
        }
        b.append('\n');
        // TPS y MSPT
        long t = FrameTimer.ticks;
        int ticks = 0;
        double tickSum = 0;
        float tickMax = 0;
        for (long k = t - 1; k >= 0 && k > t - FrameTimer.TICK_CAP + 8; k--) {
            int i = (int) (k & (FrameTimer.TICK_CAP - 1));
            if (now - FrameTimer.TICK_END[i] > window) {
                break;
            }
            ticks++;
            tickSum += FrameTimer.TICK_MS[i];
            tickMax = Math.max(tickMax, FrameTimer.TICK_MS[i]);
        }
        if (ticks > 0) {
            b.append("- Servidor: ").append(Fmt.dec(Math.min(20.0, ticks / 30.0), 1, true)).append(" TPS · ").append(Fmt.dec(tickSum / ticks, 1, true))
                    .append(" ms por tick de media (el peor ").append(Fmt.dec(tickMax, 0, true)).append(" ms)\n");
        }
        // Memoria y recolector
        GcWatcher.Pause[] pauses = GcWatcher.since(now - window);
        float gcMs = 0;
        float gcMax = 0;
        for (GcWatcher.Pause p : pauses) {
            if (p.pause()) {
                gcMs += p.ms();
                gcMax = Math.max(gcMax, p.ms());
            }
        }
        b.append("- Memoria: ").append(GcWatcher.heapUsed / 1048576).append(" de ").append(GcWatcher.heapMax / 1048576).append(" MB · pausas del recolector: ")
                .append(pauses.length).append(" (").append(Fmt.dec(gcMs, 0, true)).append(" ms, la más larga ").append(Fmt.dec(gcMax, 0, true))
                .append(" ms)\n");
        // Tirones de los últimos 30 s
        long wallLimit = System.currentTimeMillis() - 30_000L;
        int shown = 0;
        java.text.SimpleDateFormat hms = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.ROOT);
        for (Stutter st : stutterList()) {
            if (st.wallMs() < wallLimit) {
                break;
            }
            if (shown == 0) {
                b.append("- Tirones:\n");
            }
            if (shown++ < 6) {
                b.append("    [").append(hms.format(new java.util.Date(st.wallMs()))).append("] ").append(Fmt.dec(st.ms(), 0, true)).append(" ms · ")
                        .append(st.thread() == FrameTimer.SERVER ? "servidor" : "dibujo").append(" · ").append(ReportWriter.stutterCause(st, true))
                        .append('\n');
            }
        }
        if (shown == 0) {
            b.append("- Tirones: ninguno\n");
        }
        // Quién trabajaba (fotos de los últimos 30 s)
        int[] r = new int[ModResolver.MAX];
        int[] sv = new int[ModResolver.MAX];
        int rt = 0;
        int st = 0;
        java.util.HashMap<Integer, Integer> methods = new java.util.HashMap<>();
        long available = Math.min(total, CAP);
        for (long k = 0, i = (head - 1) & (CAP - 1); k < available; k++, i = (i - 1) & (CAP - 1)) {
            int idx = (int) i;
            if (now - time[idx] > window) {
                break;
            }
            if (thread[idx] == FrameTimer.RENDER) {
                r[mod[idx]]++;
                rt++;
            } else {
                sv[mod[idx]]++;
                st++;
            }
            if (method[idx] >= 0) {
                methods.merge(method[idx], 1, Integer::sum);
            }
        }
        b.append("- Quién trabajaba en el dibujo: ").append(topList(r, rt)).append('\n');
        if (st > 0) {
            b.append("- Quién trabajaba en el servidor: ").append(topList(sv, st)).append('\n');
        }
        List<java.util.Map.Entry<Integer, Integer>> top = new java.util.ArrayList<>(methods.entrySet());
        top.sort((x, y) -> Integer.compare(y.getValue(), x.getValue()));
        if (!top.isEmpty()) {
            b.append("- Métodos que más salen: ");
            for (int k = 0; k < Math.min(4, top.size()); k++) {
                if (k > 0) {
                    b.append(" · ");
                }
                b.append(methodName[top.get(k).getKey()]).append(' ').append(Fmt.dec(top.get(k).getValue() * 100.0 / Math.max(1, rt + st), 0, true))
                        .append(" %");
            }
            b.append('\n');
        }
        return b.toString();
    }

    private static String topList(int[] counts, int total) {
        if (total == 0) {
            return "(sin fotos)";
        }
        StringBuilder b = new StringBuilder();
        boolean[] used = new boolean[counts.length];
        for (int k = 0; k < 5; k++) {
            int best = -1;
            for (int m = 0; m < counts.length; m++) {
                if (!used[m] && counts[m] > 0 && (best < 0 || counts[m] > counts[best])) {
                    best = m;
                }
            }
            if (best < 0) {
                break;
            }
            used[best] = true;
            if (k > 0) {
                b.append(" · ");
            }
            b.append(ModResolver.name(best)).append(' ').append(Fmt.dec(counts[best] * 100.0 / total, 0, true)).append(" %");
        }
        return b.toString();
    }

    // (para las pruebas: el TPS ESTIMADO por la hora del mundo, como se haría en un servidor ajeno, para compararlo con el de verdad)
    public static Snapshot estimateTpsNow() {
        Snapshot s = new Snapshot();
        SnapshotBuilder.estimateTps(s, System.nanoTime());
        return s;
    }

    private static final Sampler INSTANCE = new Sampler();
    private static Thread worker;
    private static volatile boolean snapshotWanted;
    private long seenReset;
    private final SnapshotBuilder builder = new SnapshotBuilder(this);
    // (tablas de trabajo, reutilizadas para no crear basura)
    private final int[] counts = new int[ModResolver.MAX];
    private final int[] touched = new int[ModResolver.MAX];

    private Sampler() {
    }

    public static synchronized void start() {
        if (worker != null) {
            return;
        }
        worker = new Thread(INSTANCE, "Comfy's Monitor sampler");
        worker.setDaemon(true);
        worker.start();
        // Si Java se cierra con una sesión abierta (crash...), se guarda igual
        try {
            Runtime.getRuntime().addShutdownHook(new Thread(Sampler::onShutdown, "Comfy's Monitor shutdown"));
        } catch (Throwable t) {
            Monitor.LOG.warn("[Comfy's Monitor] No se pudo preparar el guardado al cerrar: {}", t.toString());
        }
    }

    public static void wake() {
        snapshotWanted = true;
        Thread t = worker;
        if (t != null) {
            LockSupport.unpark(t);
        }
    }

    @Override
    public void run() {
        try {
            ModResolver.init();
            GcWatcher.install();
            // Sesiones que se quedaron a medias la última vez (el juego se cerró de golpe o se congeló): se pasan al histórico
            CrashReports.recover(net.minecraft.client.Minecraft.getInstance().gameDirectory);
            // El detector de spam en el registro (solo cuenta cuando el monitor está encendido)
            LogSpam.install();
            preloadClasses();
        } catch (Throwable t) {
            Monitor.LOG.error("[Comfy's Monitor] No se pudo preparar el monitor", t);
        }
        long nextSample = 0;
        long nextSecond = 0;
        long nextQuarter = 0;
        long nextSnapshot = 0;
        int errors = 0;
        while (true) {
            if (stopping) {
                // (Java se está cerrando: el guardado final lo hace el "shutdown hook", y este hilo se aparta para no pisarle los datos)
                return;
            }
            try {
                long now = System.nanoTime();
                if (seenReset != Monitor.resetGeneration) {
                    seenReset = Monitor.resetGeneration;
                    clear();
                }
                // Peticiones de las sesiones (empezar / acabar): se atienden aunque el monitor esté apagado
                processRequests(now);
                AllocTracker.tick(now);
                if (!Monitor.on) {
                    // Apagado: a dormir. Se despierta solo cada medio segundo (o al momento si alguien lo enciende)
                    nextSample = 0;
                    LockSupport.parkNanos(500_000_000L);
                    continue;
                }
                long interval = Math.max(2, Monitor.intervalMs) * 1_000_000L;
                if (now >= nextSample) {
                    sampleOnce();
                    nextSample = nextSample == 0 || now - nextSample > interval * 3 ? now + interval : nextSample + interval;
                }
                float heapMb = -1.0f;
                if (now >= nextQuarter) {
                    nextQuarter = now + 250_000_000L;
                    builder.updateMedian(now);
                    GcWatcher.sampleHeap();
                    heapMb = GcWatcher.heapUsed / 1048576.0f;
                }
                if (now >= nextSecond) {
                    nextSecond = now + 1_000_000_000L;
                    ThreadCpu.update(now);
                    updateCost(now);
                    // Partículas, sonidos, red y registro: las medias por segundo (y la vista del panel, si se ve)
                    try {
                        boolean publish = Monitor.uiVisible;
                        WorldStats.second(publish);
                        NetStats.second(publish);
                        LogSpam.second(publish);
                        if (publish) {
                            CallTree.publish();
                        }
                    } catch (Throwable t) {
                        Monitor.LOG.debug("[Comfy's Monitor] Error en las estadísticas del mundo: {}", t.toString());
                    }
                    Session s = session;
                    if (s != null) {
                        if (ThreadCpu.processCpuPct >= 0) {
                            s.cpuSum += ThreadCpu.processCpuPct;
                            s.cpuCount++;
                        }
                        s.allocMbSum += ThreadCpu.allocMBs;
                        s.allocSeconds++;
                    }
                }
                processSpikes(now);
                if (session != null) {
                    session.collect(now, heapMb);
                }
                checkpoint(now);
                if (Monitor.uiVisible && (now >= nextSnapshot || snapshotWanted)) {
                    snapshotWanted = false;
                    nextSnapshot = now + 250_000_000L;
                    Monitor.snapshot = builder.build(now);
                }
                long wait = nextSample - System.nanoTime();
                if (wait > 0) {
                    // (como mínimo 1 ms: en Windows, una espera más corta vuelve al instante y el hilo daría vueltas sin descansar)
                    LockSupport.parkNanos(Math.max(wait, 1_000_000L));
                }
                errors = 0;
            } catch (Throwable t) {
                // Nunca se cae: si algo falla, se apunta y se sigue (y si falla muchas veces seguidas, se descansa un poco)
                if (errors++ < 3) {
                    Monitor.LOG.error("[Comfy's Monitor] Error en el muestreador", t);
                }
                LockSupport.parkNanos(errors > 3 ? 2_000_000_000L : 50_000_000L);
            }
        }
    }

    // Carga por adelantado (sin ejecutarlas) las clases del panel, para que la primera vez que se abre no haya que leerlas del disco
    private static void preloadClasses() {
        String base = "com.comfyghoster.comfysmonitor.";
        String[] names = { "client.MonitorScreen", "client.Look", "client.Look$Theme", "client.Overlay", "client.FrameGraph", "client.tabs.Tab",
                "client.tabs.SummaryTab", "client.tabs.ModsTab", "client.tabs.StuttersTab", "client.tabs.EntitiesTab", "client.tabs.MemoryTab",
                "client.tabs.GpuTab", "client.tabs.HistoryTab", "client.Tr", "core.Fmt", "core.ReportWriter", "core.SessionJson", "core.History",
                "core.SessionBuilder", "core.Severity" };
        ClassLoader loader = Sampler.class.getClassLoader();
        for (String name : names) {
            try {
                Class.forName(base + name, false, loader);
            } catch (Throwable ignored) {
                // (no pasa nada: se cargará al abrir)
            }
        }
    }

    private void clear() {
        head = 0;
        total = 0;
        java.util.Arrays.fill(stutterTop, 0);
        java.util.Arrays.fill(stutterAny, 0);
        java.util.Arrays.fill(stutterMs, 0.0f);
        stutterMsTotal = 0.0f;
        WorldStats.clear();
        NetStats.clear();
        LogSpam.clear();
        java.util.Arrays.fill(stutters, null);
        stutterCount = 0;
        FrameTimer.SPIKES.clear();
        GcWatcher.clear();
        ThreadCpu.clear();
        AllocTracker.clear();
        builder.clear();
        snapshotWanted = true;
    }

    // ---- Una foto de cada hilo

    private void sampleOnce() {
        Thread render = Monitor.renderThread;
        if (render != null) {
            sample(render, FrameTimer.RENDER);
        }
        Thread server = Monitor.serverThread;
        if (server != null && server.isAlive()) {
            sample(server, FrameTimer.SERVER);
        }
    }

    private void sample(Thread target, byte kind) {
        long t0 = System.nanoTime();
        StackTraceElement[] stack = target.getStackTrace();
        long t1 = System.nanoTime();
        sampleCostNs += t1 - t0;
        if (stack.length == 0) {
            return;
        }
        int result = attribute(stack, kind);
        // (si en la pestaña Mods hay un mod desplegado, su árbol de llamadas)
        if (CallTree.focus >= 0) {
            CallTree.add(stack, result >>> 16);
        }
        int i = head;
        time[i] = (t0 + t1) >>> 1;
        thread[i] = kind;
        mod[i] = (short) (result >>> 16);
        method[i] = (result & 0xFFFF) == 0xFFFF ? -1 : lastMethod;
        head = (i + 1) & (CAP - 1);
        Session s = session;
        if (s != null) {
            s.addSample(kind, mod[i], method[i]);
        }
        total++;
    }

    private int lastMethod;

    // Reparte una foto: recorre la pila desde dentro hacia fuera y se la da al PRIMER mod que no sea Minecraft ni NeoForge (Java por
    // dentro y las librerías de Minecraft se saltan). Si no aparece ningún mod, es trabajo del propio Minecraft.
    // Devuelve (mod << 16) | 0 si hay método, o | 0xFFFF si no
    private int attribute(StackTraceElement[] stack, byte kind) {
        if (kind == FrameTimer.RENDER && isRenderWait(stack)) {
            return ModResolver.WAIT << 16 | 0xFFFF;
        }
        if (kind == FrameTimer.SERVER && isServerIdle(stack)) {
            return ModResolver.IDLE << 16 | 0xFFFF;
        }
        boolean sawGame = false;
        int vanillaFrame = -1;
        for (int i = 0; i < stack.length; i++) {
            int c = ModResolver.classify(stack[i]);
            if (c == ModResolver.SKIP) {
                continue;
            }
            boolean wrap = (c & ModResolver.WRAP) != 0;
            int index = c & ~ModResolver.WRAP;
            if (index == ModResolver.VANILLA) {
                if (vanillaFrame < 0) {
                    vanillaFrame = i;
                }
                sawGame = true;
                continue;
            }
            // (un parche que envuelve a la función original: mientras la original trabaja, el parche solo espera)
            if (wrap && sawGame) {
                continue;
            }
            lastMethod = methodId(stack[i], index);
            return index << 16;
        }
        if (vanillaFrame < 0) {
            return ModResolver.VANILLA << 16 | 0xFFFF;
        }
        lastMethod = methodId(stack[vanillaFrame], ModResolver.VANILLA);
        return ModResolver.VANILLA << 16;
    }

    // El hilo de dibujo esperando: a que la gráfica acabe de enseñar el fotograma (swap) o al límite de FPS
    private static boolean isRenderWait(StackTraceElement[] stack) {
        int n = Math.min(stack.length, 6);
        for (int i = 0; i < n; i++) {
            String cls = stack[i].getClassName();
            String m = stack[i].getMethodName();
            if (cls.startsWith("org.lwjgl.glfw.GLFW") && (m.contains("SwapBuffers") || m.contains("WaitEvents"))) {
                return true;
            }
            if (cls.equals("com.mojang.blaze3d.systems.RenderSystem") && (m.equals("limitDisplayFPS") || m.equals("flipFrame"))) {
                return true;
            }
        }
        return stack[0].getClassName().equals("java.lang.Thread") && stack[0].getMethodName().startsWith("yield")
                && stack.length > 1 && stack[1].getMethodName().equals("runTick");
    }

    // El servidor descansando entre tick y tick (dormido esperando a que toque el siguiente)
    private static boolean isServerIdle(StackTraceElement[] stack) {
        String top = stack[0].getMethodName();
        String cls = stack[0].getClassName();
        boolean parked = (cls.equals("jdk.internal.misc.Unsafe") && top.equals("park")) || (cls.equals("java.lang.Thread")
                && (top.startsWith("sleep") || top.startsWith("yield"))) || (cls.equals("java.lang.Object") && top.startsWith("wait"));
        if (!parked) {
            return false;
        }
        int n = Math.min(stack.length, 16);
        for (int i = 1; i < n; i++) {
            String m = stack[i].getMethodName();
            if (m.equals("getChunk") || m.equals("getChunkBlocking") || m.equals("join")) {
                return false;
            }
            if (m.equals("waitUntilNextTick")) {
                return true;
            }
        }
        return false;
    }

    private int methodId(StackTraceElement frame, int modIndex) {
        String cls = frame.getClassName();
        HashMap<String, Integer> byMethod = methodIds.get(cls);
        if (byMethod == null) {
            if (methodCount >= MAX_METHODS) {
                return -1;
            }
            byMethod = new HashMap<>();
            methodIds.put(cls, byMethod);
        }
        String name = frame.getMethodName();
        Integer id = byMethod.get(name);
        if (id == null) {
            if (methodCount >= MAX_METHODS) {
                return -1;
            }
            id = methodCount++;
            methodName[id] = prettyMethod(cls, name);
            methodMod[id] = (short) modIndex;
            byMethod.put(name, id);
        }
        return id;
    }

    // "net.minecraft.client.renderer.LevelRenderer" + "renderLevel" -> "LevelRenderer.renderLevel";
    // "handler$idh000$diegesis$fill" -> "Gui.fill (parche)"
    static String prettyMethod(String cls, String method) {
        String simple = cls.substring(cls.lastIndexOf('.') + 1);
        String m = method;
        boolean lambda = m.startsWith("lambda$");
        if (lambda) {
            m = m.substring(7);
            int end = m.lastIndexOf('$');
            if (end > 0) {
                m = m.substring(0, end);
            }
        }
        String[] parts = m.split("\\$");
        if (parts.length >= 4 && parts[1].length() >= 4 && parts[1].length() <= 8) {
            return simple + "." + parts[parts.length - 1] + " (mixin)";
        }
        return simple + "." + m + (lambda ? " (lambda)" : "");
    }

    // ---- Tirones

    private void processSpikes(long now) {
        Spike spike;
        // (se espera 120 ms tras el fotograma lento: así ya están todas sus fotos y el aviso del recolector, si lo hubo)
        while ((spike = FrameTimer.SPIKES.peek()) != null && now - spike.endNs() > 120_000_000L) {
            FrameTimer.SPIKES.poll();
            analyze(spike);
        }
    }

    private void analyze(Spike spike) {
        int n = 0;
        int nt = 0;
        // (en el dibujo se mira un poquito antes y después del fotograma; en el servidor, justo el tick, y sin contar sus ratos de descanso)
        long slack = spike.thread() == FrameTimer.RENDER ? Math.max(2, Monitor.intervalMs) * 500_000L : 0L;
        long from = spike.startNs() - slack;
        long to = spike.endNs() + slack;
        int[] methodsSeen = new int[64];
        int[] methodsMod = new int[64];
        int nm = 0;
        for (long k = 0, i = (head - 1) & (CAP - 1); k < Math.min(total, CAP); k++, i = (i - 1) & (CAP - 1)) {
            long t = time[(int) i];
            if (t < from) {
                break;
            }
            if (t > to || thread[(int) i] != spike.thread()) {
                continue;
            }
            int m = mod[(int) i];
            if (m == ModResolver.IDLE && spike.thread() == FrameTimer.SERVER) {
                continue;
            }
            if (counts[m]++ == 0) {
                touched[nt++] = m;
            }
            if (nm < 64) {
                methodsSeen[nm] = method[(int) i];
                methodsMod[nm] = m;
                nm++;
            }
            n++;
        }
        // De mayor a menor
        int[] order = new int[nt];
        System.arraycopy(touched, 0, order, 0, nt);
        sortByCount(order);
        int keep = Math.min(4, nt);
        int[] mods = new int[keep];
        float[] pct = new float[keep];
        for (int j = 0; j < keep; j++) {
            mods[j] = order[j];
            pct[j] = n == 0 ? 0 : counts[order[j]] * 100.0f / n;
        }
        GcWatcher.Overlap gc = GcWatcher.overlap(spike.startNs(), spike.endNs());
        byte cause;
        if (gc.ms() >= spike.ms() * 0.4f) {
            cause = Stutter.CAUSE_GC;
        } else if (n == 0) {
            cause = Stutter.CAUSE_NO_SAMPLES;
        } else {
            cause = Stutter.CAUSE_MODS;
        }
        // El método más repetido del principal culpable
        String topMethod = null;
        if (keep > 0) {
            int best = -1;
            int bestCount = 0;
            for (int a = 0; a < nm; a++) {
                if (methodsMod[a] != mods[0] || methodsSeen[a] < 0) {
                    continue;
                }
                int c = 0;
                for (int b = 0; b < nm; b++) {
                    if (methodsSeen[b] == methodsSeen[a]) {
                        c++;
                    }
                }
                if (c > bestCount) {
                    bestCount = c;
                    best = methodsSeen[a];
                }
            }
            if (best >= 0) {
                topMethod = methodName[best];
            }
        }
        Stutter stutter = new Stutter(System.currentTimeMillis() - (System.nanoTime() - spike.endNs()) / 1_000_000L, spike.endNs(), spike.ms(),
                spike.thread(), gc.ms(), gc.longest() == null ? null : gc.longest().name(), mods, pct, n, topMethod, cause, null);
        stutters[(int) (stutterCount % STUTTER_CAP)] = stutter;
        stutterCount++;
        // Puntuación: el principal culpable suma un tirón; cada uno suma los ms que le tocan
        int culprit = stutter.culprit();
        if (culprit >= 0) {
            stutterTop[culprit]++;
        }
        if (cause == Stutter.CAUSE_GC) {
            stutterMs[ModResolver.GC] += gc.ms();
            stutterAny[ModResolver.GC]++;
        }
        float rest = cause == Stutter.CAUSE_GC ? Math.max(0, spike.ms() - gc.ms()) : spike.ms();
        Session s = session;
        if (s != null) {
            s.addStutter(stutter);
            if (culprit >= 0) {
                s.stutterTop[culprit]++;
            }
            if (cause == Stutter.CAUSE_GC) {
                s.stutterMs[ModResolver.GC] += gc.ms();
                s.stutterAny[ModResolver.GC]++;
            }
        }
        for (int j = 0; j < nt; j++) {
            int m = touched[j];
            float share = rest * counts[m] / Math.max(1, n);
            stutterMs[m] += share;
            stutterAny[m]++;
            if (s != null) {
                s.stutterMs[m] += share;
                s.stutterAny[m]++;
            }
        }
        stutterMsTotal += spike.ms();
        for (int j = 0; j < nt; j++) {
            counts[touched[j]] = 0;
        }
        snapshotWanted = true;
    }

    private void sortByCount(int[] order) {
        // (pocas entradas: una ordenación sencilla por inserción)
        for (int a = 1; a < order.length; a++) {
            int v = order[a];
            int b = a - 1;
            while (b >= 0 && counts[order[b]] < counts[v]) {
                order[b + 1] = order[b];
                b--;
            }
            order[b + 1] = v;
        }
    }

    // Los tirones, del más nuevo al más viejo
    Stutter[] stutterList() {
        int n = (int) Math.min(stutterCount, STUTTER_CAP);
        Stutter[] out = new Stutter[n];
        for (int k = 0; k < n; k++) {
            out[k] = stutters[(int) ((stutterCount - 1 - k) % STUTTER_CAP)];
        }
        return out;
    }

    private void updateCost(long now) {
        if (sampleCostWindowStart != 0) {
            costPct = sampleCostNs * 100.0f / Math.max(1, now - sampleCostWindowStart);
        }
        sampleCostNs = 0;
        sampleCostWindowStart = now;
    }
}
