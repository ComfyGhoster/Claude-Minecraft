package com.comfyghoster.comfysmonitor.core;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// El uso del procesador (CPU) de TODOS los hilos del juego, una vez por segundo.
// Un "hilo" (thread) es una línea de trabajo que el procesador ejecuta a la vez que otras: Minecraft dibuja en uno, el servidor piensa
// en otro, y muchos mods tienen los suyos (generar terreno, cargar texturas...). Java nos dice cuánto tiempo de CPU ha gastado cada hilo
// desde que empezó: restando el valor de hace un segundo sabemos cuánto ha trabajado en ese segundo (100 % = un núcleo entero).
// Los hilos se agrupan por su nombre ("Worker-Main-3" y "Worker-Main-7" son el mismo grupo) y se adivina de qué mod son
public final class ThreadCpu {
    public record Group(String label, int mod, int threads, float cpuPct, float allocMBs) {
    }

    private static final com.sun.management.ThreadMXBean THREADS = threadBean();
    private static final com.sun.management.OperatingSystemMXBean OS = osBean();
    private static final Map<Long, long[]> PREVIOUS = new HashMap<>();
    private static final ConcurrentHashMap<String, Object[]> NAME_CACHE = new ConcurrentHashMap<>();
    private static long lastNs;
    private static Thread[] buffer = new Thread[256];
    private static boolean failed;

    static volatile Group[] groups = new Group[0];
    static volatile float processCpuPct = -1.0f;
    static volatile float allocMBs;
    static volatile float javaInternalPct;
    static final int CORES = Runtime.getRuntime().availableProcessors();

    private ThreadCpu() {
    }

    private static com.sun.management.ThreadMXBean threadBean() {
        try {
            if (ManagementFactory.getThreadMXBean() instanceof com.sun.management.ThreadMXBean bean) {
                if (bean.isThreadCpuTimeSupported() && !bean.isThreadCpuTimeEnabled()) {
                    bean.setThreadCpuTimeEnabled(true);
                }
                if (bean.isThreadAllocatedMemorySupported() && !bean.isThreadAllocatedMemoryEnabled()) {
                    bean.setThreadAllocatedMemoryEnabled(true);
                }
                return bean;
            }
        } catch (Throwable t) {
            Monitor.LOG.warn("[Comfy's Monitor] No se puede medir la CPU de cada hilo: {}", t.toString());
        }
        return null;
    }

    private static com.sun.management.OperatingSystemMXBean osBean() {
        try {
            if (ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean bean) {
                return bean;
            }
        } catch (Throwable ignored) {
            // (otra máquina virtual de Java: sin CPU total)
        }
        return null;
    }

    static void update(long now) {
        if (failed) {
            return;
        }
        try {
            if (OS != null) {
                double load = OS.getProcessCpuLoad();
                processCpuPct = load < 0 ? -1.0f : (float) (load * 100.0);
            }
            if (THREADS == null) {
                return;
            }
            // Todos los hilos vivos (sin parar el juego: no se piden sus pilas, solo la lista)
            ThreadGroup root = rootGroup();
            int n = root.enumerate(buffer, true);
            while (n >= buffer.length) {
                buffer = new Thread[buffer.length * 2];
                n = root.enumerate(buffer, true);
            }
            long[] ids = new long[n];
            for (int i = 0; i < n; i++) {
                ids[i] = buffer[i].threadId();
            }
            long[] cpu = THREADS.getThreadCpuTime(ids);
            long[] alloc = THREADS.isThreadAllocatedMemoryEnabled() ? THREADS.getThreadAllocatedBytes(ids) : null;
            double seconds = lastNs == 0 ? 0 : (now - lastNs) / 1e9;
            lastNs = now;
            Map<String, float[]> sums = new HashMap<>();
            Map<String, Integer> mods = new HashMap<>();
            float threadTotalPct = 0.0f;
            long allocTotal = 0;
            Map<Long, long[]> seen = new HashMap<>();
            for (int i = 0; i < n; i++) {
                long[] prev = PREVIOUS.get(ids[i]);
                long c = cpu[i];
                long a = alloc == null ? 0 : alloc[i];
                seen.put(ids[i], new long[] { c, a });
                if (prev == null || seconds <= 0 || c < 0) {
                    continue;
                }
                float pct = (float) (Math.max(0, c - prev[0]) / 1e9 / seconds * 100.0);
                long da = Math.max(0, a - prev[1]);
                allocTotal += da;
                threadTotalPct += pct;
                Object[] info = classify(buffer[i].getName());
                String label = (String) info[0];
                float[] sum = sums.computeIfAbsent(label, k -> new float[3]);
                sum[0] += pct;
                sum[1] += 1;
                sum[2] += da / 1048576.0f / seconds;
                mods.putIfAbsent(label, (Integer) info[1]);
            }
            PREVIOUS.clear();
            PREVIOUS.putAll(seen);
            java.util.Arrays.fill(buffer, 0, n, null);
            if (seconds <= 0) {
                return;
            }
            allocMBs = (float) (allocTotal / 1048576.0 / seconds);
            if (processCpuPct >= 0) {
                javaInternalPct = Math.max(0.0f, processCpuPct * CORES - threadTotalPct);
            }
            List<Group> list = new ArrayList<>();
            for (Map.Entry<String, float[]> e : sums.entrySet()) {
                float[] s = e.getValue();
                list.add(new Group(e.getKey(), mods.get(e.getKey()), (int) s[1], s[0], s[2]));
            }
            list.sort((x, y) -> Float.compare(y.cpuPct(), x.cpuPct()));
            groups = list.toArray(new Group[0]);
        } catch (Throwable t) {
            failed = true;
            Monitor.LOG.warn("[Comfy's Monitor] Se desactiva la medida de CPU por hilo: {}", t.toString());
        }
    }

    // Nombre del hilo -> {grupo, mod que se adivina}. Se calcula una vez por nombre
    private static Object[] classify(String name) {
        Object[] cached = NAME_CACHE.get(name);
        if (cached != null) {
            return cached;
        }
        String label = name.replaceAll("[#\\-_ ]*\\d+$", "").replaceAll("\\d+", "#").trim();
        if (label.isEmpty()) {
            label = name;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        int mod;
        if (lower.equals("render thread") || lower.equals("server thread") || lower.startsWith("worker-main") || lower.startsWith("io-worker")
                || lower.startsWith("netty") || lower.contains("sound") || lower.startsWith("download") || lower.startsWith("timer hack")
                || lower.startsWith("server watchdog") || lower.startsWith("chunk") && !lower.contains("sodium") || lower.startsWith("worldgen")
                || lower.startsWith("realms") || lower.startsWith("texture") || lower.startsWith("resource")) {
            mod = ModResolver.VANILLA;
            int found = ModResolver.findModInText(lower);
            if (found >= 0 && (lower.startsWith("chunk") || lower.startsWith("worldgen"))) {
                mod = found;
            }
        } else if (lower.startsWith("comfy's monitor")) {
            mod = ModResolver.byModId("comfysmonitor");
        } else if (lower.contains("jfr") || lower.startsWith("reference handler") || lower.startsWith("finalizer")
                || lower.startsWith("signal dispatcher") || lower.startsWith("common-cleaner") || lower.startsWith("notification thread")
                || lower.startsWith("attach listener") || lower.startsWith("forkjoinpool") || lower.startsWith("process reaper")
                || lower.startsWith("log4j") || lower.startsWith("destroyjavavm") || lower.contains("rmi") || lower.startsWith("jmx")) {
            mod = -2;
        } else {
            mod = ModResolver.findModInText(lower);
            if (mod < 0 && lower.contains("chunk render task executor")) {
                mod = ModResolver.byModId("sodium");
            }
        }
        Object[] info = { label, mod };
        if (NAME_CACHE.size() < 10_000) {
            NAME_CACHE.put(name, info);
        }
        return info;
    }

    private static ThreadGroup rootGroup() {
        ThreadGroup root = Thread.currentThread().getThreadGroup();
        while (root.getParent() != null) {
            root = root.getParent();
        }
        return root;
    }

    // Todos los hilos vivos de Java. (Thread.getAllStackTraces() también los da, pero para el juego entero mientras copia todas las pilas)
    static Thread[] liveThreads() {
        ThreadGroup root = rootGroup();
        Thread[] all = new Thread[256];
        int n = root.enumerate(all, true);
        while (n >= all.length) {
            all = new Thread[all.length * 2];
            n = root.enumerate(all, true);
        }
        return java.util.Arrays.copyOf(all, n);
    }

    static void clear() {
        groups = new Group[0];
    }
}
