package com.comfyghoster.comfysreload.reload;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;

// Mide la memoria de Java (el "heap", lo que limita -Xmx) durante una recarga: la usada al empezar, al acabar y el PICO (lo máximo
// que llegó a usar entre medias, que es lo que provoca el OutOfMemoryError). Las imágenes de las texturas viven fuera del heap
// (memoria nativa) y no salen aquí
public final class MemoryProbe {
    private final long usedBefore;

    private MemoryProbe() {
        for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
            if (pool.getType() == MemoryType.HEAP) {
                try {
                    pool.resetPeakUsage();
                } catch (RuntimeException ignored) {
                    // (alguna zona no lo admite)
                }
            }
        }
        this.usedBefore = used();
    }

    public static MemoryProbe start() {
        return new MemoryProbe();
    }

    public static long used() {
        Runtime rt = Runtime.getRuntime();
        return rt.totalMemory() - rt.freeMemory();
    }

    private static long peak() {
        long sum = 0;
        for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
            if (pool.getType() == MemoryType.HEAP) {
                sum += pool.getPeakUsage().getUsed();
            }
        }
        return sum;
    }

    // "memoria: 1234 MB antes → 1250 MB después (pico 1300 MB, máx. 7040 MB)"
    public String report() {
        return String.format(java.util.Locale.ROOT, "memoria: %d MB antes -> %d MB despues (pico %d MB, max. %d MB)", mb(usedBefore), mb(used()),
                mb(peak()), mb(Runtime.getRuntime().maxMemory()));
    }

    private static long mb(long bytes) {
        return bytes / (1024L * 1024L);
    }
}
