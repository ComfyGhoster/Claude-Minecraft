package com.comfyghoster.comfysmonitor.core;

// "¿Qué mod crea más basura?" (memoria por mod), con JFR (Java Flight Recorder: la "caja negra" que trae Java).
// Cuando un programa crea objetos, gasta memoria; cuando ya no los usa, quedan como basura que el recolector tiene que limpiar. Cuanta más
// basura, más limpiezas, y algunas paran el juego (tirones). JFR avisa unas 100 veces por segundo de "se acaba de crear memoria aquí"
// (con su pila de llamadas), y repartimos esos avisos entre los mods igual que el muestreador.
//
// Lo que NO se puede medir: cuánta RAM "tiene guardada" cada mod (Java no apunta de quién es cada objeto vivo).
// JFR puede no existir en algunas versiones de Java, así que todo va protegido: si falla, se enseña "no disponible" y ya está.
// El código que toca JFR va aparte (JfrStream): esta clase no lo nombra hasta que hace falta, para que nunca dé error al cargarse
public final class AllocTracker {
    static final long[] BYTES = new long[ModResolver.MAX];
    static volatile long totalBytes;
    static volatile long events;
    // Estado: off, starting, on, unavailable
    public static volatile String status = "off";
    public static volatile String error = "";
    private static Object stream;
    private static long offSinceNs;

    private AllocTracker() {
    }

    // Lo llama el muestreador en cada vuelta: arranca o para JFR según la opción (y lo para si el monitor lleva 60 s apagado)
    static void tick(long now) {
        boolean wanted = Monitor.jfrWanted;
        if (wanted && !Monitor.on) {
            if (offSinceNs == 0) {
                offSinceNs = now;
            }
            wanted = now - offSinceNs < 60_000_000_000L && stream != null;
        } else {
            offSinceNs = 0;
        }
        if (wanted && stream == null && !"unavailable".equals(status)) {
            start();
        } else if (!wanted && stream != null) {
            stop();
        }
    }

    private static void start() {
        status = "starting";
        try {
            stream = JfrStream.start();
            status = "on";
            Monitor.LOG.info("[Comfy's Monitor] JFR: asignación de memoria por mod activada");
        } catch (Throwable t) {
            stream = null;
            status = "unavailable";
            error = t.getClass().getSimpleName() + ": " + t.getMessage();
            Monitor.LOG.warn("[Comfy's Monitor] JFR no está disponible en este Java: {}", error);
        }
    }

    static void stop() {
        Object s = stream;
        stream = null;
        if (s != null) {
            try {
                JfrStream.stop(s);
            } catch (Throwable t) {
                Monitor.LOG.warn("[Comfy's Monitor] Error al parar JFR: {}", t.toString());
            }
        }
        if (!"unavailable".equals(status)) {
            status = "off";
        }
    }

    // Un aviso de JFR ya repartido: "weight" son los bytes que representa
    static void add(int mod, long bytes) {
        if (mod < 0 || mod >= ModResolver.MAX) {
            mod = ModResolver.VANILLA;
        }
        BYTES[mod] += bytes;
        totalBytes += bytes;
        events++;
    }

    static void clear() {
        java.util.Arrays.fill(BYTES, 0L);
        totalBytes = 0;
    }
}
