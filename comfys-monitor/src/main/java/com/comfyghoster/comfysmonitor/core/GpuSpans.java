package com.comfyghoster.comfysmonitor.core;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;

// LA GRÁFICA EFECTO A EFECTO. Las fases (GpuTimer) dicen cuánto tarda la gráfica en "el post-proceso" o en "nubes y clima", pero no
// QUIÉN. Aquí se cronometra cada efecto por su lado: los efectos de pantalla de Minecraft (PostChain, que usan muchos mods: su nombre
// dice de qué mod es), los de Veil (Sable) y Lodestone, la mano, las nubes, la lluvia y la nieve. Lo marcan unos Mixins al empezar y al
// acabar cada uno.
//
// Si un efecto va dentro de otro (Lodestone usa PostChain por dentro), solo cuenta el de FUERA, para no sumar dos veces lo mismo.
// La gráfica contesta 2 o 3 fotogramas después: hay 4 medidas "en vuelo" por efecto y solo se leen las que ya están listas (nunca se
// espera a la gráfica)
public final class GpuSpans {
    private static final int RING = 4;

    private static final class Span {
        final String name;
        final int[] queries = new int[RING * 2];
        final boolean[] pending = new boolean[RING];
        int next;
        // Total desde que arrancó el juego (las sesiones restan lo que había al empezar)
        volatile double totalMs;
        // Media reciente (para el panel en directo), ms por vez
        float recentMs;
        // En qué fase (o trozo del post-proceso) se dibujó la última vez: GpuTimer.zone
        volatile int zone = -1;

        Span(String name) {
            this.name = name;
            GL15C.glGenQueries(queries);
        }
    }

    private static final Map<String, Span> SPANS = new HashMap<>();
    // (la lee también el hilo del muestreador, al empezar y acabar las sesiones: por eso es una lista segura entre hilos)
    private static final List<Span> ORDER = new java.util.concurrent.CopyOnWriteArrayList<>();
    // Fotogramas medidos desde que arrancó el juego (para pasar de "ms en total" a "ms por fotograma")
    public static volatile long frames;
    private static int depth;
    private static Span open;
    private static boolean failed;

    private GpuSpans() {
    }

    private static boolean active() {
        return Monitor.on && Monitor.detail && !failed;
    }

    public static boolean enabled() {
        return active();
    }

    // Cronómetros que se quedaron abiertos (ya avisados en el registro): si otro mod corta un método a la mitad, su "fin" no llega
    private static final java.util.Set<String> LEAKED = new java.util.HashSet<>();

    // Al empezar cada fotograma: se leen las medidas que ya llegaron y se limpia lo que quedara abierto (si un efecto falló a mitad)
    public static void frameStart() {
        if (depth > 0 && open != null && LEAKED.size() < 16 && LEAKED.add(open.name)) {
            Monitor.LOG.warn("[Comfy's Monitor] El cronómetro de la gráfica de '{}' no se cerró (algún mod corta ese método a la mitad);"
                    + " lo que se dibujó después en ese fotograma no se ha podido medir", open.name);
        }
        depth = 0;
        open = null;
        if (!active()) {
            return;
        }
        frames++;
        // (los mods que dibujan colgándose del evento de dibujar el mundo: se envuelven para cronometrarlos, ver StageListeners)
        StageListeners.maintain();
        try {
            for (Span span : ORDER) {
                collect(span);
            }
        } catch (Throwable t) {
            fail(t);
        }
    }

    public static void begin(String name) {
        if (!active()) {
            return;
        }
        if (depth++ > 0) {
            return;
        }
        try {
            Span span = SPANS.get(name);
            if (span == null) {
                if (SPANS.size() >= 400) {
                    // (no debería pasar: solo se cronometran los efectos y los oyentes que de verdad dibujan)
                    return;
                }
                span = new Span(name);
                SPANS.put(name, span);
                ORDER.add(span);
            }
            int slot = span.next;
            span.pending[slot] = false;
            GL33C.glQueryCounter(span.queries[slot * 2], GL33C.GL_TIMESTAMP);
            span.zone = GpuTimer.zone;
            open = span;
        } catch (Throwable t) {
            fail(t);
        }
    }

    public static void end() {
        if (depth == 0) {
            return;
        }
        if (--depth > 0) {
            return;
        }
        Span span = open;
        open = null;
        if (span == null || !active()) {
            return;
        }
        try {
            int slot = span.next;
            GL33C.glQueryCounter(span.queries[slot * 2 + 1], GL33C.GL_TIMESTAMP);
            span.pending[slot] = true;
            span.next = (slot + 1) % RING;
        } catch (Throwable t) {
            fail(t);
        }
    }

    private static void collect(Span span) {
        for (int slot = 0; slot < RING; slot++) {
            if (!span.pending[slot]) {
                continue;
            }
            int endId = span.queries[slot * 2 + 1];
            if (GL15C.glGetQueryObjecti(endId, GL15C.GL_QUERY_RESULT_AVAILABLE) == 0) {
                continue;
            }
            long t0 = GL33C.glGetQueryObjecti64(span.queries[slot * 2], GL15C.GL_QUERY_RESULT);
            long t1 = GL33C.glGetQueryObjecti64(endId, GL15C.GL_QUERY_RESULT);
            span.pending[slot] = false;
            if (t1 > t0) {
                float ms = (t1 - t0) / 1_000_000.0f;
                span.totalMs += ms;
                span.recentMs = span.recentMs == 0.0f ? ms : span.recentMs * 0.95f + ms * 0.05f;
            }
        }
    }

    // Una copia de los totales (para que una sesión sepa cuánto había al empezar)
    public static Map<String, Double> totals() {
        Map<String, Double> copy = new HashMap<>();
        for (Span span : ORDER) {
            copy.put(span.name, span.totalMs);
        }
        return copy;
    }

    // En qué fase se dibujó cada efecto (GpuTimer.zone; -1 = no se sabe): para el desglose del post-proceso en el informe
    public static int zoneOf(String name) {
        for (Span span : ORDER) {
            if (span.name.equals(name)) {
                return span.zone;
            }
        }
        return -1;
    }

    private static void fail(Throwable t) {
        failed = true;
        Monitor.LOG.warn("[Comfy's Monitor] No se puede cronometrar la gráfica efecto a efecto: {}", t.toString());
    }
}
