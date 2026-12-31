package com.comfyghoster.comfysmonitor.core;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;

import javax.management.Notification;
import javax.management.NotificationEmitter;
import javax.management.NotificationListener;
import javax.management.openmbean.CompositeData;

import com.sun.management.GarbageCollectionNotificationInfo;
import com.sun.management.GcInfo;

// El "recolector de basura" (GC, garbage collector) de Java: cada cierto tiempo Java busca los objetos que ya nadie usa y libera su
// memoria. Algunas de esas limpiezas PARAN el juego entero unos milisegundos (una "pausa"): si son largas, se nota como un tirón.
// Java avisa de cada limpieza con una "notificación"; aquí las apuntamos (cuándo, cuánto, por qué) y medimos la memoria usada
public final class GcWatcher {
    public record Pause(long startNs, long endNs, long wallMs, float ms, String name, String cause, boolean pause) {
    }

    private static final int CAP = 128;
    private static final Pause[] PAUSES = new Pause[CAP];
    private static long written;
    private static volatile boolean installed;
    private static long offsetNs;
    private static MemoryMXBean memory;

    // Memoria usada, 4 veces por segundo durante 60 s (en MB)
    public static final int HEAP_CAP = 240;
    static final float[] HEAP_MB = new float[HEAP_CAP];
    static long heapWritten;
    static long heapUsed;
    static long heapMax;
    static long heapCommitted;

    private GcWatcher() {
    }

    static synchronized void install() {
        if (installed) {
            return;
        }
        installed = true;
        try {
            memory = ManagementFactory.getMemoryMXBean();
            // Java cuenta el tiempo de las limpiezas desde que arrancó; nosotros usamos System.nanoTime(). Esta es la diferencia
            offsetNs = System.nanoTime() - ManagementFactory.getRuntimeMXBean().getUptime() * 1_000_000L;
            // Los "cajones" de memoria que son de Java (heap), para sumar lo que queda en ellos tras cada limpieza
            for (java.lang.management.MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
                if (pool.getType() == java.lang.management.MemoryType.HEAP) {
                    HEAP_POOLS.add(pool.getName());
                }
            }
            NotificationListener listener = GcWatcher::onNotification;
            for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans()) {
                if (gc instanceof NotificationEmitter emitter) {
                    emitter.addNotificationListener(listener, null, null);
                }
            }
        } catch (Throwable t) {
            Monitor.LOG.warn("[Comfy's Monitor] No se pueden vigilar las pausas de Java: {}", t.toString());
        }
    }

    private static void onNotification(Notification notification, Object handback) {
        if (!Monitor.on || !GarbageCollectionNotificationInfo.GARBAGE_COLLECTION_NOTIFICATION.equals(notification.getType())) {
            return;
        }
        try {
            GarbageCollectionNotificationInfo info = GarbageCollectionNotificationInfo.from((CompositeData) notification.getUserData());
            GcInfo gc = info.getGcInfo();
            long start = offsetNs + gc.getStartTime() * 1_000_000L;
            long duration = gc.getDuration();
            String name = info.getGcName();
            // "Cycles" (ZGC, Shenandoah) son limpiezas que trabajan a la vez que el juego: no lo paran
            boolean pause = name == null || !name.contains("Cycles");
            // Lo que quedó ocupado justo al acabar la limpieza (de las de ZGC, solo los ciclos enteros: sus "pausas" son trocitos de un ciclo)
            if (name == null || !name.contains("Pauses")) {
                long after = 0;
                boolean any = false;
                for (java.util.Map.Entry<String, MemoryUsage> e : gc.getMemoryUsageAfterGc().entrySet()) {
                    if (HEAP_POOLS.contains(e.getKey())) {
                        after += e.getValue().getUsed();
                        any = true;
                    }
                }
                if (any && after > 0) {
                    afterGc = after;
                }
            }
            add(new Pause(start, start + duration * 1_000_000L, System.currentTimeMillis(), duration, name, info.getGcCause(), pause));
        } catch (Throwable ignored) {
            // (si una notificación viene rara, se ignora)
        }
    }

    private static synchronized void add(Pause pause) {
        PAUSES[(int) (written % CAP)] = pause;
        written++;
        if (pause.pause()) {
            pauseCount++;
            pauseMsTotal += pause.ms();
            pauseMaxSinceMark = Math.max(pauseMaxSinceMark, pause.ms());
        }
    }

    // Totales desde que arrancó el juego (las sesiones restan el valor del principio) y la pausa más larga desde la última "marca"
    static long pauseCount;
    static double pauseMsTotal;
    static float pauseMaxSinceMark;

    static synchronized long[] totals() {
        return new long[] { pauseCount, Math.round(pauseMsTotal * 1000.0) };
    }

    static synchronized float peekMax() {
        return pauseMaxSinceMark;
    }

    static synchronized float takeMax() {
        float max = pauseMaxSinceMark;
        pauseMaxSinceMark = 0.0f;
        return max;
    }

    // Las pausas desde "sinceNs", de la más nueva a la más vieja
    static synchronized Pause[] since(long sinceNs) {
        int n = 0;
        Pause[] tmp = new Pause[(int) Math.min(CAP, written)];
        for (long k = written - 1; k >= 0 && k >= written - CAP; k--) {
            Pause p = PAUSES[(int) (k % CAP)];
            if (p == null || p.endNs() < sinceNs) {
                break;
            }
            tmp[n++] = p;
        }
        return java.util.Arrays.copyOf(tmp, n);
    }

    // Cuántos ms de pausa del recolector caen dentro de un fotograma o tick (y la pausa más larga, para el texto)
    record Overlap(float ms, Pause longest) {
    }

    static synchronized Overlap overlap(long startNs, long endNs) {
        float total = 0.0f;
        Pause longest = null;
        for (long k = written - 1; k >= 0 && k >= written - CAP; k--) {
            Pause p = PAUSES[(int) (k % CAP)];
            if (p == null || p.endNs() < startNs - 2_000_000_000L) {
                break;
            }
            if (!p.pause()) {
                continue;
            }
            long a = Math.max(startNs, p.startNs());
            long b = Math.min(endNs, p.endNs());
            if (b > a) {
                total += (b - a) / 1_000_000.0f;
                if (longest == null || p.ms() > longest.ms()) {
                    longest = p;
                }
            }
        }
        return new Overlap(total, longest);
    }

    // La RAM del PC entero (bytes; -1 = no se sabe). "Libre" es la que Windows puede dar ya sin quitársela a nadie: si baja de 1-2 GB,
    // Windows empieza a comprimir memoria y a usar el disco como RAM, y el juego da tirones aunque a Java le sobre memoria
    static volatile long sysFree = -1;
    static volatile long sysTotal = -1;
    // Minecraft ENTERO: toda la memoria que tiene apartada el proceso (la de Java y la de fuera: gráficos, sonido, el código de los mods...)
    static volatile long processMem = -1;
    // Lo que Java tenía ocupado justo después de la última limpieza (bytes; -1 = aún ninguna). Lo más bajo de esto en una sesión es lo
    // que el modpack necesita DE VERDAD (lo que sigue vivo); el resto de lo "usado" es basura esperando a que la recojan
    static volatile long afterGc = -1;
    private static final java.util.Set<String> HEAP_POOLS = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static com.sun.management.OperatingSystemMXBean os;
    private static boolean osLooked;
    static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).startsWith("windows");

    private static void sampleSystem() {
        try {
            if (!osLooked) {
                osLooked = true;
                if (ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean bean) {
                    os = bean;
                }
            }
            if (os != null) {
                // (solo en Windows: en Linux y Mac la memoria "libre" no cuenta la que el sistema usa de caché, y la "comprometida" es toda la
                // reservada en direcciones. Saldrían avisos falsos de falta de RAM: allí estos datos se quedan sin medir)
                if (!WINDOWS) {
                    return;
                }
                sysFree = os.getFreeMemorySize();
                sysTotal = os.getTotalMemorySize();
                // (en Windows es la memoria "comprometida" del proceso: la que Windows le tiene que guardar, en RAM o en el disco)
                processMem = os.getCommittedVirtualMemorySize();
            }
        } catch (Throwable ignored) {
            // (algunos Java no lo dan: se queda en -1)
        }
    }

    // Mide la memoria usada (lo llama el muestreador 4 veces por segundo)
    static void sampleHeap() {
        sampleSystem();
        if (memory == null) {
            return;
        }
        try {
            MemoryUsage heap = memory.getHeapMemoryUsage();
            heapUsed = heap.getUsed();
            heapCommitted = heap.getCommitted();
            heapMax = heap.getMax() > 0 ? heap.getMax() : Runtime.getRuntime().maxMemory();
            HEAP_MB[(int) (heapWritten % HEAP_CAP)] = heapUsed / 1048576.0f;
            heapWritten++;
        } catch (Throwable ignored) {
            // (no debería pasar)
        }
    }

    static synchronized void clear() {
        java.util.Arrays.fill(PAUSES, null);
        written = 0;
        heapWritten = 0;
    }
}
