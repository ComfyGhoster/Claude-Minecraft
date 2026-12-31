package com.comfyghoster.comfysmonitor.core;

import java.io.File;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.lang.management.MemoryUsage;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.LockSupport;

import com.comfyghoster.comfysmonitor.Config;
import com.comfyghoster.comfysmonitor.mixin.TextureAtlasAccessor;
import com.comfyghoster.comfysmonitor.mixin.TextureManagerAccessor;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ReloadInstance;

// MEMORIA DURANTE LAS RECARGAS DE RECURSOS (F3+T, cambiar paquetes de recursos, el arranque): para saber QUÉ parte se come la memoria.
// Cómo funciona (lo enganchan los parches ReloadableResourceManagerMixin y SimpleReloadInstanceMixin):
// - Una recarga la hacen muchos "oyentes" (PreparableReloadListener): texturas, modelos, sonidos, idiomas, Sodium, EMF/ETF... Cada uno
//   tiene dos fases: PREPARAR (en hilos de fondo, todos a la vez) y APLICAR (en el hilo principal, uno detrás de otro).
// - Envolvemos los "ejecutores" (quien reparte el trabajo) para saber de qué oyente es cada tarea, cuánto tarda y cuánta memoria PIDE
//   (bytes asignados por el hilo durante la tarea: lo da Java sin coste apreciable).
// - Un hilo vigía mira el heap cada 100 ms: apunta el PICO y qué oyentes estaban trabajando justo entonces.
// - El informe (comfysmonitor/recarga-<fecha-hora>.txt) se reescribe cada segundo mientras dura la recarga: si el juego crashea por falta
//   de memoria, el informe ya está en el disco con lo medido hasta ese instante.
// Fuera de las recargas no hace NADA (ni hilo, ni envoltorios): coste cero.
public final class ReloadMemory {
    private ReloadMemory() {
    }

    // (las pruebas de desarrollo lo bajan para probar el aviso de "casi sin memoria")
    public static volatile double warnFraction = 0.90;
    public static volatile String lastPath;
    private static final int SAMPLE_MS = 100;

    private static volatile Reload current;
    private static boolean seenFirst;
    // El oyente al que pertenece el trabajo que corre ahora en este hilo (se "hereda" por las tareas que ese trabajo encarga)
    private static final ThreadLocal<Stat> CURRENT = new ThreadLocal<>();
    // Tareas medidas una dentro de otra (un ejecutor que corre la tarea en el acto): solo cuenta la de fuera
    private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);
    // Qué hilo está corriendo ahora una tarea de qué oyente (para que el vigía mire su pila)
    private static final java.util.concurrent.ConcurrentHashMap<Thread, Stat> RUNNING = new java.util.concurrent.ConcurrentHashMap<>();

    private static final com.sun.management.ThreadMXBean THREADS = threadBean();

    // ---- Lo que se apunta de cada oyente
    static final class Stat {
        final PreparableReloadListener listener;
        final String name;
        final long startNs;
        volatile long prepEndNs;
        volatile long doneNs;
        volatile boolean failed;
        final long heapAtStart;
        volatile long heapAtPrepEnd;
        volatile long peakWhileActive;
        final AtomicLong prepTaskNs = new AtomicLong();
        final AtomicLong prepAlloc = new AtomicLong();
        final AtomicInteger prepTasks = new AtomicInteger();
        final AtomicLong applyTaskNs = new AtomicLong();
        final AtomicLong applyAlloc = new AtomicLong();
        final AtomicInteger applyTasks = new AtomicInteger();
        final AtomicInteger inflight = new AtomicInteger();
        volatile int busySamples;
        // (veces que el vigía vio el código de cada mod trabajando DENTRO de las tareas de este oyente: así salen los mods que
        // parchean a otro oyente, p. ej. Sodium o ModernFix dentro de ModelManager). Solo lo escribe el hilo vigía
        int[] codeHits;
        int codeTotal;

        Stat(PreparableReloadListener listener, String name, long startNs) {
            this.listener = listener;
            this.name = name;
            this.startNs = startNs;
            this.heapAtStart = heapUsed();
        }

        boolean preparing() {
            return listener != null && prepEndNs == 0 && doneNs == 0;
        }

        long alloc() {
            return prepAlloc.get() + applyAlloc.get();
        }

        long prepWallNs(long nowNs) {
            long end = prepEndNs != 0 ? prepEndNs : doneNs != 0 ? doneNs : nowNs;
            return Math.max(0, end - startNs);
        }
    }

    // ---- Una recarga
    static final class Reload {
        final Thread creator = Thread.currentThread();
        volatile boolean creating = true;
        // Los oyentes de ESTA recarga del cliente (los registrados en su ReloadableResourceManager). Sirve para reconocerlos aunque
        // otro mod retrase la creación de la recarga a otro momento u otro hilo (Moonlight lo hace para generar antes sus paquetes
        // dinámicos): por eso no basta con mirar "el hilo que la creó"
        final java.util.Set<PreparableReloadListener> clientListeners = Collections.newSetFromMap(new IdentityHashMap<>());
        final long startNs = System.nanoTime();
        final long startWall = System.currentTimeMillis();
        final String stamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(new Date(startWall));
        final File file;
        final long max = Runtime.getRuntime().maxMemory();
        final long heapBefore = heapUsed();
        final long committedBefore = Runtime.getRuntime().totalMemory();
        final long privateBefore = processPrivate();
        final long afterGcBefore = afterLastGc();
        final long[] gcBefore = gcTotals();
        final int packs;
        final boolean startup;
        final List<Stat> stats = Collections.synchronizedList(new ArrayList<>());
        final Map<PreparableReloadListener, Stat> byListener = Collections.synchronizedMap(new IdentityHashMap<>());
        final Stat orphan;
        final List<String> timeline = Collections.synchronizedList(new ArrayList<>());
        volatile long peakHeap;
        volatile long peakAtNs;
        volatile long peakPrivate;
        volatile String peakActive = "-";
        volatile boolean warned;
        volatile boolean finished;
        volatile boolean allPrepared;
        // (al terminar)
        volatile long heapAfter;
        volatile long privateAfter;
        volatile long afterGcAfter;
        volatile long[] gcAfter;
        volatile long endNs;
        volatile String error;
        volatile List<String> atlases = List.of();

        Reload(File dir, int packs, boolean startup) {
            this.file = new File(dir, "recarga-" + stamp + ".txt");
            this.packs = packs;
            this.startup = startup;
            this.orphan = new Stat(null, "(sin oyente conocido: tareas de fondo encargadas fuera de un oyente)", startNs);
            this.peakHeap = heapBefore;
            this.peakAtNs = startNs;
            this.peakPrivate = privateBefore;
        }
    }

    // ---------------------------------------------------------------- Ganchos (los llaman los parches)

    public static boolean enabled() {
        try {
            return Config.RELOAD_MEMORY_LOG.get(); // (si la config aún no está cargada, get() falla: entonces, encendido)
        } catch (Throwable t) {
            return true;
        }
    }

    // Empieza una recarga del cliente (ReloadableResourceManager.createReload). Devuelve el ejecutor de fondo envuelto
    public static Executor begin(Executor background, List<PreparableReloadListener> listeners) {
        if (!enabled()) {
            return background;
        }
        try {
            Reload old = current;
            if (old != null && !old.finished) {
                old.error = "interrumpida: empezó otra recarga antes de que esta acabara";
                finish(old);
            }
            Minecraft mc = Minecraft.getInstance();
            int packs = -1;
            boolean startup = !seenFirst;
            seenFirst = true;
            try {
                packs = mc == null ? -1 : mc.getResourcePackRepository().getSelectedIds().size();
            } catch (Throwable ignored) {
                // (al arrancar puede no estar lista)
            }
            File dir = ReportWriter.folder(net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().toFile());
            Files.createDirectories(dir.toPath());
            prune(dir);
            Reload r = new Reload(dir, packs, startup);
            if (listeners != null) {
                r.clientListeners.addAll(listeners);
            }
            current = r;
            line(r, "empieza la recarga: heap " + mb(r.heapBefore) + " de " + mb(r.max) + " (" + pct(r.heapBefore, r.max) + ")");
            write(r, true);
            Thread t = new Thread(() -> sampleLoop(r), "Comfy's Monitor recarga");
            t.setDaemon(true);
            t.setPriority(Thread.MAX_PRIORITY - 1);
            t.start();
            Monitor.LOG.info("[Comfy's Monitor] Recarga de recursos: midiendo la memoria en {}", r.file.getName());
            return new TrackingExecutor(background, null, false);
        } catch (Throwable t) {
            Monitor.LOG.warn("[Comfy's Monitor] No se pudo empezar a medir la recarga: {}", t.toString());
            return background;
        }
    }

    // ¿Es este oyente de la recarga del cliente que medimos? (las recargas del servidor tienen otros oyentes: pasan sin tocar)
    private static boolean tracks(PreparableReloadListener listener) {
        Reload r = current;
        return r != null && !r.finished && listener != null && r.clientListeners.contains(listener);
    }

    // (el oyente que SimpleReloadInstance está arrancando ahora mismo en este hilo: entre wrapBarrier y listenerStarted)
    private static final ThreadLocal<Stat> STARTING = new ThreadLocal<>();

    // Antes de que un oyente empiece (SimpleReloadInstance, justo antes de llamar a su "reload"): su ficha, y queda como el oyente "actual"
    private static Stat stat(PreparableReloadListener listener) {
        Reload r = current;
        Stat s = r.byListener.get(listener);
        if (s == null) {
            String name;
            try {
                name = listener.getName();
            } catch (Throwable t) {
                name = null;
            }
            if (name == null || name.isBlank()) {
                name = listener.getClass().getName();
            }
            s = new Stat(listener, name, System.nanoTime());
            r.byListener.put(listener, s);
            r.stats.add(s);
        }
        CURRENT.set(s);
        STARTING.set(s);
        return s;
    }

    public static PreparableReloadListener.PreparationBarrier wrapBarrier(PreparableReloadListener.PreparationBarrier barrier,
            PreparableReloadListener listener) {
        if (barrier == null || !tracks(listener)) {
            return barrier;
        }
        Stat s = stat(listener);
        return new PreparableReloadListener.PreparationBarrier() {
            @Override
            public <T> CompletableFuture<T> wait(T value) {
                if (s.prepEndNs == 0) {
                    s.prepEndNs = System.nanoTime();
                    s.heapAtPrepEnd = heapUsed();
                }
                return barrier.wait(value);
            }
        };
    }

    public static Executor wrapGameExecutor(Executor game, PreparableReloadListener listener) {
        if (game == null || !tracks(listener)) {
            return game;
        }
        return new TrackingExecutor(game, stat(listener), true);
    }

    // El oyente ya está en marcha (su "reload" devolvió el futuro): deja de ser el "actual" y apuntamos cuándo acaba
    public static Object listenerStarted(Object future) {
        Stat s = STARTING.get();
        if (s == null) {
            return future;
        }
        STARTING.remove();
        CURRENT.remove();
        if (s != null && future instanceof CompletableFuture<?> f) {
            f.whenComplete((v, e) -> {
                s.doneNs = System.nanoTime();
                if (e != null) {
                    s.failed = true;
                }
            });
        }
        return future;
    }

    // La recarga ya está creada: al acabar (bien o mal) se escribe el informe final
    public static void created(ReloadInstance instance) {
        Reload r = current;
        if (r == null || r.creator != Thread.currentThread() || !r.creating) {
            return;
        }
        r.creating = false;
        CURRENT.remove();
        line(r, r.stats.size() + " de " + r.clientListeners.size() + " oyentes en marcha (si son menos, otro mod arranca el resto un poco después)");
        if (instance == null) {
            return;
        }
        instance.done().whenComplete((v, e) -> {
            if (e != null) {
                r.error = Privacy.clean(String.valueOf(e));
            }
            // (las texturas se leen en el hilo principal: allí no las toca nadie a la vez)
            Minecraft mc = Minecraft.getInstance();
            if (RenderSystem.isOnRenderThread() || mc == null) {
                finish(r);
            } else {
                mc.execute(() -> finish(r));
            }
        });
    }

    // ---------------------------------------------------------------- El ejecutor que mide

    private static final class TrackingExecutor implements Executor {
        private final Executor delegate;
        private final Stat bound;
        private final boolean apply;

        TrackingExecutor(Executor delegate, Stat bound, boolean apply) {
            this.delegate = delegate;
            this.bound = bound;
            this.apply = apply;
        }

        @Override
        public void execute(Runnable task) {
            Reload r = current;
            if (r == null || r.finished) {
                delegate.execute(task);
                return;
            }
            Stat s = bound != null ? bound : CURRENT.get();
            if (s == null) {
                s = r.orphan;
            }
            Stat owner = s;
            delegate.execute(() -> run(owner, apply, task));
        }
    }

    private static void run(Stat s, boolean apply, Runnable task) {
        int[] depth = DEPTH.get();
        Stat previous = CURRENT.get();
        CURRENT.set(s);
        if (depth[0]++ > 0) {
            try {
                task.run();
            } finally {
                depth[0]--;
                restore(previous);
            }
            return;
        }
        s.inflight.incrementAndGet();
        Thread self = Thread.currentThread();
        RUNNING.put(self, s);
        long a0 = allocated();
        long t0 = System.nanoTime();
        try {
            task.run();
        } finally {
            long dt = System.nanoTime() - t0;
            long da = Math.max(0, allocated() - a0);
            s.inflight.decrementAndGet();
            RUNNING.remove(self);
            if (apply) {
                s.applyTaskNs.addAndGet(dt);
                s.applyAlloc.addAndGet(da);
                s.applyTasks.incrementAndGet();
            } else {
                s.prepTaskNs.addAndGet(dt);
                s.prepAlloc.addAndGet(da);
                s.prepTasks.incrementAndGet();
            }
            depth[0]--;
            restore(previous);
        }
    }

    private static void restore(Stat previous) {
        if (previous == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(previous);
        }
    }

    // ---------------------------------------------------------------- El vigía (cada 100 ms, solo durante la recarga)

    private static void sampleLoop(Reload r) {
        int n = 0;
        try {
            while (!r.finished && current == r) {
                LockSupport.parkNanos(SAMPLE_MS * 1_000_000L);
                if (r.finished) {
                    break;
                }
                sample(r);
                n++;
                if (n % 10 == 0) {
                    timelineLine(r);
                    write(r, true);
                }
                // (si en 10 minutos no ha acabado, algo va mal: el vigía se retira; el informe queda como parcial)
                if (n > 6000) {
                    line(r, "el vigía se retira: la recarga lleva más de 10 minutos");
                    write(r, true);
                    break;
                }
            }
        } catch (Throwable t) {
            Monitor.LOG.warn("[Comfy's Monitor] Error vigilando la recarga: {}", t.toString());
        }
    }

    private static void sample(Reload r) {
        long used = heapUsed();
        sampleCode(r);
        Stat[] all = r.stats.toArray(new Stat[0]);
        for (Stat s : all) {
            boolean busy = s.inflight.get() > 0;
            if (busy) {
                s.busySamples++;
            }
            if ((busy || s.preparing()) && used > s.peakWhileActive) {
                s.peakWhileActive = used;
            }
        }
        if (r.orphan.inflight.get() > 0) {
            r.orphan.busySamples++;
            if (used > r.orphan.peakWhileActive) {
                r.orphan.peakWhileActive = used;
            }
        }
        if (used > r.peakHeap) {
            r.peakHeap = used;
            r.peakAtNs = System.nanoTime();
            r.peakActive = activeNames(r, all, 12);
        }
        long priv = processPrivate();
        if (priv > r.peakPrivate) {
            r.peakPrivate = priv;
        }
        if (!r.allPrepared && !r.creating && all.length > 0 && all.length >= r.clientListeners.size()) {
            boolean done = true;
            for (Stat s : all) {
                if (s.preparing()) {
                    done = false;
                    break;
                }
            }
            if (done) {
                r.allPrepared = true;
                line(r, "todos los oyentes terminaron de PREPARAR (ahora solo queda aplicar en el hilo principal)");
            }
        }
        if (!r.warned && used > r.max * warnFraction) {
            r.warned = true;
            line(r, "¡AVISO! el heap pasa del " + Math.round(warnFraction * 100) + " % del máximo (" + mb(used) + " de " + mb(r.max)
                    + "). Trabajando: " + activeNames(r, all, 20));
            write(r, true);
            Monitor.LOG.warn("[Comfy's Monitor] Recarga: el heap pasa del {} % ({} de {}). Informe en {}", Math.round(warnFraction * 100), mb(used),
                    mb(r.max), r.file.getName());
        }
    }

    // Mira la pila de cada hilo que corre una tarea de la recarga y apunta de qué mod es el código que trabaja (como el muestreador normal)
    private static void sampleCode(Reload r) {
        if (!ModResolver.ready()) {
            ModResolver.init();
        }
        for (Map.Entry<Thread, Stat> e : RUNNING.entrySet()) {
            Stat s = e.getValue();
            StackTraceElement[] stack = e.getKey().getStackTrace();
            int mod = -1;
            boolean vanilla = false;
            for (StackTraceElement frame : stack) {
                if (frame.getClassName().startsWith("com.comfyghoster.comfysmonitor.")) {
                    continue;
                }
                int c = ModResolver.classify(frame);
                if (c < 0) {
                    continue;
                }
                int index = c & ~ModResolver.WRAP;
                if (index == ModResolver.VANILLA) {
                    vanilla = true;
                    continue;
                }
                mod = index;
                break;
            }
            if (mod < 0 && vanilla) {
                mod = ModResolver.VANILLA;
            }
            if (mod < 0 || mod >= ModResolver.MAX) {
                continue;
            }
            if (s.codeHits == null) {
                s.codeHits = new int[ModResolver.MAX];
            }
            s.codeHits[mod]++;
            s.codeTotal++;
        }
    }

    private static String codeText(int[] hits, int total, int max) {
        if (hits == null || total <= 0) {
            return null;
        }
        List<int[]> rows = new ArrayList<>();
        for (int k = 0; k < hits.length; k++) {
            if (hits[k] > 0) {
                rows.add(new int[] { k, hits[k] });
            }
        }
        rows.sort((a, b) -> Integer.compare(b[1], a[1]));
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < Math.min(max, rows.size()); k++) {
            sb.append(k == 0 ? "" : " · ").append(ModResolver.name(rows.get(k)[0])).append(' ')
                    .append(pct(rows.get(k)[1], total)).append(" (").append(rows.get(k)[1] * SAMPLE_MS).append(" ms)");
        }
        return sb.toString();
    }

    private static void timelineLine(Reload r) {
        long used = heapUsed();
        long priv = processPrivate();
        String fuera = priv > 0 ? " · fuera del heap ≈ " + mb(Math.max(0, priv - Runtime.getRuntime().totalMemory())) : "";
        line(r, "heap " + mb(used) + " (" + pct(used, r.max) + ")" + fuera + " · trabajando: " + activeNames(r, r.stats.toArray(new Stat[0]), 8));
    }

    // Los oyentes con tareas corriendo ahora (con cuántas) y, si no hay, los que siguen preparando
    private static String activeNames(Reload r, Stat[] all, int max) {
        StringBuilder sb = new StringBuilder();
        int shown = 0;
        int more = 0;
        for (Stat s : all) {
            int k = s.inflight.get();
            if (k > 0) {
                if (shown < max) {
                    sb.append(shown == 0 ? "" : ", ").append(s.name).append(" (").append(k).append(')');
                    shown++;
                } else {
                    more++;
                }
            }
        }
        if (r.orphan.inflight.get() > 0) {
            sb.append(shown == 0 ? "" : ", ").append("sin oyente (").append(r.orphan.inflight.get()).append(')');
            shown++;
        }
        if (shown == 0) {
            int waiting = 0;
            for (Stat s : all) {
                if (s.preparing()) {
                    if (waiting < max) {
                        sb.append(waiting == 0 ? "nadie con tareas; aún preparando: " : ", ").append(s.name);
                    }
                    waiting++;
                }
            }
            if (waiting == 0) {
                return "nadie";
            }
            if (waiting > max) {
                sb.append(" y ").append(waiting - max).append(" más");
            }
            return sb.toString();
        }
        if (more > 0) {
            sb.append(" y ").append(more).append(" más");
        }
        return sb.toString();
    }

    // ---------------------------------------------------------------- Final

    private static void finish(Reload r) {
        if (r.finished) {
            return;
        }
        r.endNs = System.nanoTime();
        r.finished = true;
        r.heapAfter = heapUsed();
        r.privateAfter = processPrivate();
        r.afterGcAfter = afterLastGc();
        r.gcAfter = gcTotals();
        try {
            if (RenderSystem.isOnRenderThread()) {
                r.atlases = atlases();
            }
        } catch (Throwable t) {
            r.atlases = List.of("(no se pudieron leer: " + t + ")");
        }
        line(r, "fin de la recarga" + (r.error != null ? " (con error: " + r.error + ")" : ""));
        Thread t = new Thread(() -> {
            write(r, false);
            lastPath = r.file.toPath().toAbsolutePath().normalize().toString();
            Monitor.LOG.info("[Comfy's Monitor] Recarga de recursos: {} s, pico de heap {} de {}. Informe en {}", sec(r.endNs - r.startNs),
                    mb(r.peakHeap), mb(r.max), r.file.getName());
        }, "Comfy's Monitor informe recarga");
        t.setDaemon(true);
        t.start();
        if (current == r) {
            current = null;
        }
    }

    // Los atlas de texturas (las texturas "pegadas" en una imagen grande) y las texturas dinámicas que guardan su copia en la RAM
    private static List<String> atlases() {
        Minecraft mc = Minecraft.getInstance();
        Map<ResourceLocation, AbstractTexture> all = ((TextureManagerAccessor) mc.getTextureManager()).comfysmonitor$byPath();
        List<long[]> sizes = new ArrayList<>();
        List<String> names = new ArrayList<>();
        long dynamicBytes = 0;
        int dynamic = 0;
        long atlasBytes = 0;
        for (Map.Entry<ResourceLocation, AbstractTexture> e : all.entrySet()) {
            AbstractTexture tex = e.getValue();
            if (tex instanceof TextureAtlas atlas) {
                TextureAtlasAccessor a = (TextureAtlasAccessor) atlas;
                long w = a.comfysmonitor$width();
                long h = a.comfysmonitor$height();
                int mips = a.comfysmonitor$mipLevel();
                double factor = 0;
                for (int i = 0; i <= mips; i++) {
                    factor += 1.0 / (1L << (2 * i));
                }
                long bytes = (long) (w * h * 4 * factor);
                atlasBytes += bytes;
                sizes.add(new long[] { bytes, w, h, mips, sizes.size() });
                names.add(e.getKey().toString());
            } else if (tex instanceof DynamicTexture d) {
                NativeImage img = d.getPixels();
                if (img != null) {
                    dynamic++;
                    dynamicBytes += (long) img.getWidth() * img.getHeight() * img.format().components();
                }
            }
        }
        sizes.sort((x, y) -> Long.compare(y[0], x[0]));
        List<String> out = new ArrayList<>();
        out.add(all.size() + " texturas cargadas; " + sizes.size() + " atlas ≈ " + mb(atlasBytes) + " en la tarjeta gráfica (con mipmaps); "
                + dynamic + " texturas dinámicas con copia en la RAM ≈ " + mb(dynamicBytes));
        for (long[] s : sizes) {
            out.add(names.get((int) s[4]) + ": " + s[1] + " x " + s[2] + " px, mipmaps " + s[3] + " → ≈ " + mb(s[0]));
        }
        return out;
    }

    // ---------------------------------------------------------------- El informe

    private static void line(Reload r, String text) {
        r.timeline.add("+" + sec(System.nanoTime() - r.startNs) + " s  " + text);
    }

    // Se guarda un informe en cada arranque y en cada recarga: solo se conservan los últimos (el nombre lleva la fecha: por orden alfabético)
    private static final int KEEP_REPORTS = 30;

    private static void prune(File dir) {
        File[] old = dir.listFiles((d, n) -> n.startsWith("recarga-") && n.endsWith(".txt"));
        if (old == null || old.length < KEEP_REPORTS) {
            return;
        }
        java.util.Arrays.sort(old, java.util.Comparator.comparing(File::getName));
        for (int i = 0; i <= old.length - KEEP_REPORTS; i++) {
            old[i].delete();
        }
    }

    private static synchronized void write(Reload r, boolean partial) {
        try {
            SafeFiles.write(r.file, build(r, partial));
        } catch (Throwable e) {
            Monitor.LOG.warn("[Comfy's Monitor] No se pudo escribir el informe de la recarga: {}", e.toString());
        }
    }

    private static String build(Reload r, boolean partial) {
        long now = partial ? System.nanoTime() : r.endNs;
        StringBuilder sb = new StringBuilder(16_384);
        sb.append("Comfy's Monitor · MEMORIA DURANTE UNA RECARGA DE RECURSOS\n");
        sb.append("Empezó: ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date(r.startWall)));
        sb.append(r.startup ? " (la carga del arranque)" : "").append('\n');
        if (partial) {
            sb.append("ESTADO: EN CURSO (informe parcial, se reescribe cada segundo). Si el juego se cerró por falta de memoria,\n");
            sb.append("        esto es lo último que se midió antes del cierre.\n");
        } else {
            sb.append("ESTADO: terminada en ").append(sec(r.endNs - r.startNs)).append(" s").append(r.error != null ? " CON ERROR: " + r.error : "")
                    .append('\n');
        }
        if (r.packs >= 0) {
            sb.append("Paquetes de recursos activos: ").append(r.packs).append('\n');
        }
        sb.append('\n');
        sb.append("== MEMORIA (heap de Java: máximo ").append(mb(r.max)).append(") ==\n");
        sb.append("  Antes:   ").append(mb(r.heapBefore)).append(" (").append(pct(r.heapBefore, r.max)).append(")");
        if (r.afterGcBefore > 0) {
            sb.append(" · tras el último GC: ").append(mb(r.afterGcBefore));
        }
        sb.append('\n');
        sb.append("  PICO:    ").append(mb(r.peakHeap)).append(" (").append(pct(r.peakHeap, r.max)).append(") a los ")
                .append(sec(r.peakAtNs - r.startNs)).append(" s\n");
        sb.append("           trabajando en ese momento: ").append(r.peakActive).append('\n');
        if (!partial) {
            sb.append("  Después: ").append(mb(r.heapAfter)).append(" (").append(pct(r.heapAfter, r.max)).append(")");
            if (r.afterGcAfter > 0) {
                sb.append(" · tras el último GC: ").append(mb(r.afterGcAfter));
            }
            sb.append('\n');
            if (r.gcAfter != null) {
                sb.append("  Recolecciones de basura (GC) durante la recarga: ").append(r.gcAfter[0] - r.gcBefore[0]).append(", ")
                        .append(r.gcAfter[1] - r.gcBefore[1]).append(" ms en total\n");
            }
        }
        if (r.privateBefore > 0) {
            sb.append("  Memoria privada del proceso (heap + nativa: texturas en RAM, drivers, Java por dentro): antes ").append(mb(r.privateBefore))
                    .append(" · pico ").append(mb(r.peakPrivate));
            if (!partial) {
                sb.append(" · después ").append(mb(r.privateAfter));
            }
            sb.append('\n');
            sb.append("  Fuera del heap (aprox., privada − heap reservado): antes ").append(mb(Math.max(0, r.privateBefore - r.committedBefore)));
            sb.append(" · ahora ").append(mb(Math.max(0, processPrivate() - Runtime.getRuntime().totalMemory()))).append('\n');
        }
        long totalAlloc = r.orphan.alloc();
        Stat[] all = r.stats.toArray(new Stat[0]);
        for (Stat s : all) {
            totalAlloc += s.alloc();
        }
        sb.append("  Memoria PEDIDA por todos los oyentes (bytes asignados, incluye basura que luego se recoge): ").append(mb(totalAlloc))
                .append('\n');
        sb.append('\n');
        sb.append("Cómo leerlo: \"pidió\" = memoria que asignó ese oyente en sus tareas (lo que más empuja el heap hacia arriba);\n");
        sb.append("\"pico mientras trabajaba\" = el heap más alto visto mientras ese oyente tenía tareas o seguía preparando (como muchos trabajan\n");
        sb.append("a la vez, varios comparten el mismo pico). La preparación corre en paralelo; la aplicación, en el hilo principal.\n");
        sb.append("\"código visto trabajando dentro\" = de qué mod era el código que corría en sus tareas (fotos cada 100 ms): así salen los mods\n");
        sb.append("que parchean a otro oyente. Ojo: ModelManager carga también las texturas de bloques y objetos (el atlas), no solo los modelos.\n\n");

        List<Stat> list = new ArrayList<>(List.of(all));
        if (r.orphan.prepTasks.get() > 0 || r.orphan.applyTasks.get() > 0) {
            list.add(r.orphan);
        }
        list.sort((a, b) -> Long.compare(b.alloc(), a.alloc()));
        sb.append("== OYENTES POR MEMORIA PEDIDA ==\n");
        int i = 0;
        for (Stat s : list) {
            i++;
            sb.append(String.format(Locale.ROOT, "%3d. ", i)).append(s.name).append("  [").append(modOf(s)).append("]\n");
            sb.append("       pidió ").append(mb(s.alloc())).append(" (preparar ").append(mb(s.prepAlloc.get())).append(" · aplicar ")
                    .append(mb(s.applyAlloc.get())).append(")");
            if (s.peakWhileActive > 0) {
                sb.append(" · pico mientras trabajaba ").append(mb(s.peakWhileActive));
            }
            if (s.listener != null && s.heapAtPrepEnd > 0) {
                sb.append(" · heap al empezar/acabar de preparar ").append(mb(s.heapAtStart)).append(" → ").append(mb(s.heapAtPrepEnd));
            }
            sb.append('\n');
            sb.append("       preparar ").append(ms(s.listener == null ? 0 : s.prepWallNs(now))).append(" (").append(s.prepTasks.get())
                    .append(" tareas, ").append(ms(s.prepTaskNs.get())).append(" de trabajo) · aplicar ").append(ms(s.applyTaskNs.get()))
                    .append(" (").append(s.applyTasks.get()).append(" tareas)");
            if (s.failed) {
                sb.append(" · FALLÓ");
            } else if (s.listener != null && s.doneNs == 0) {
                sb.append(partial ? " · sin acabar" : "");
            }
            sb.append('\n');
            String code = codeText(s.codeHits, s.codeTotal, 5);
            if (code != null) {
                sb.append("       código visto trabajando dentro: ").append(code).append('\n');
            }
            if (s.listener != null && !s.name.equals(s.listener.getClass().getName())) {
                sb.append("       clase: ").append(s.listener.getClass().getName()).append('\n');
            }
        }
        sb.append('\n');

        list.sort((a, b) -> Long.compare(b.prepWallNs(now) + b.applyTaskNs.get(), a.prepWallNs(now) + a.applyTaskNs.get()));
        sb.append("== OYENTES POR TIEMPO (preparar + aplicar) ==\n");
        i = 0;
        for (Stat s : list) {
            if (s.listener == null) {
                continue;
            }
            i++;
            if (i > 40) {
                sb.append("  ... y ").append(list.size() - 40).append(" más (todos salen en la lista de memoria)\n");
                break;
            }
            sb.append(String.format(Locale.ROOT, "%3d. ", i)).append(s.name).append("  [").append(modOf(s)).append("]: preparar ")
                    .append(ms(s.prepWallNs(now))).append(" · aplicar ").append(ms(s.applyTaskNs.get())).append(" (bloquea el juego)\n");
        }
        sb.append('\n');

        // Por mod
        Map<String, long[]> mods = new LinkedHashMap<>();
        for (Stat s : list) {
            long[] v = mods.computeIfAbsent(modOf(s), k -> new long[3]);
            v[0] += s.alloc();
            v[1] += s.listener == null ? 0 : s.prepWallNs(now);
            v[2] += s.applyTaskNs.get();
        }
        List<Map.Entry<String, long[]>> modList = new ArrayList<>(mods.entrySet());
        modList.sort((a, b) -> Long.compare(b.getValue()[0], a.getValue()[0]));
        sb.append("== POR MOD (suma de sus oyentes) ==\n");
        for (Map.Entry<String, long[]> e : modList) {
            sb.append("  ").append(e.getKey()).append(": pidió ").append(mb(e.getValue()[0])).append(" · preparar ").append(ms(e.getValue()[1]))
                    .append(" · aplicar ").append(ms(e.getValue()[2])).append('\n');
        }
        sb.append('\n');

        int[] hits = new int[ModResolver.MAX];
        int total = 0;
        for (Stat s : list) {
            if (s.codeHits != null) {
                for (int k = 0; k < hits.length; k++) {
                    hits[k] += s.codeHits[k];
                }
                total += s.codeTotal;
            }
        }
        String code = codeText(hits, total, 25);
        if (code != null) {
            sb.append("== CÓDIGO VISTO TRABAJANDO EN LAS TAREAS DE LA RECARGA (por mod, incluye los parches de un mod dentro de otro oyente) ==\n");
            sb.append("  ").append(code.replace(" · ", "\n  ")).append('\n').append('\n');
        }

        if (!r.atlases.isEmpty()) {
            sb.append("== TEXTURAS AL ACABAR ==\n");
            for (String a : r.atlases) {
                sb.append("  ").append(a).append('\n');
            }
            sb.append('\n');
        }

        sb.append("== REGISTRO EN VIVO (una línea por segundo) ==\n");
        String[] lines = r.timeline.toArray(new String[0]);
        for (String l : lines) {
            sb.append("  ").append(l).append('\n');
        }
        return sb.toString();
    }

    private static String modOf(Stat s) {
        if (s.listener == null) {
            return "?";
        }
        try {
            if (!ModResolver.ready()) {
                ModResolver.init();
            }
            int m = ModResolver.ofClass(s.listener.getClass());
            if (m < 0) {
                m = ModResolver.ofClassName(s.listener.getClass().getName());
            }
            return m < 0 ? "?" : ModResolver.name(m);
        } catch (Throwable t) {
            return "?";
        }
    }

    // ---------------------------------------------------------------- Medidas

    static long heapUsed() {
        Runtime rt = Runtime.getRuntime();
        return rt.totalMemory() - rt.freeMemory();
    }

    private static long allocated() {
        try {
            return THREADS == null ? 0 : THREADS.getCurrentThreadAllocatedBytes();
        } catch (Throwable t) {
            return 0;
        }
    }

    private static com.sun.management.ThreadMXBean threadBean() {
        try {
            if (ManagementFactory.getThreadMXBean() instanceof com.sun.management.ThreadMXBean b && b.isThreadAllocatedMemorySupported()) {
                if (!b.isThreadAllocatedMemoryEnabled()) {
                    b.setThreadAllocatedMemoryEnabled(true);
                }
                return b;
            }
        } catch (Throwable ignored) {
            // (Java sin esta medida: la memoria pedida saldrá a 0)
        }
        return null;
    }

    // Memoria privada (reservada de verdad) de todo el proceso: en Windows es la "PrivateUsage" (heap + nativa)
    private static long processPrivate() {
        try {
            // (en Linux y Mac ese número es otra cosa, mucho mayor: sin el dato)
            if (GcWatcher.WINDOWS && ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os) {
                return os.getCommittedVirtualMemorySize();
            }
        } catch (Throwable ignored) {
            // (sin el dato)
        }
        return -1;
    }

    // Lo que quedó ocupado en el heap tras la última recolección de basura (lo "vivo" de verdad, aproximado)
    private static long afterLastGc() {
        long sum = 0;
        try {
            for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
                if (pool.getType() == MemoryType.HEAP) {
                    MemoryUsage u = pool.getCollectionUsage();
                    if (u != null) {
                        sum += u.getUsed();
                    }
                }
            }
        } catch (Throwable ignored) {
            return -1;
        }
        return sum;
    }

    private static long[] gcTotals() {
        long count = 0;
        long time = 0;
        for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
            count += Math.max(0, gc.getCollectionCount());
            time += Math.max(0, gc.getCollectionTime());
        }
        return new long[] { count, time };
    }

    // ---------------------------------------------------------------- Texto

    static String mb(long bytes) {
        long v = Math.round(bytes / 1048576.0);
        String s = Long.toString(Math.abs(v));
        StringBuilder sb = new StringBuilder();
        int first = s.length() % 3;
        for (int k = 0; k < s.length(); k++) {
            if (k > 0 && (k - first) % 3 == 0) {
                sb.append('.');
            }
            sb.append(s.charAt(k));
        }
        return (v < 0 ? "-" : "") + sb + " MB";
    }

    private static String pct(long part, long whole) {
        return whole <= 0 ? "-" : Fmt.dec(part * 100.0 / whole, 0, true) + " %";
    }

    private static String sec(long nanos) {
        return Fmt.dec(nanos / 1e9, 1, true);
    }

    private static String ms(long nanos) {
        double v = nanos / 1e6;
        return v >= 10_000 ? Fmt.dec(v / 1000, 1, true) + " s" : Fmt.dec(v, 0, true) + " ms";
    }
}
