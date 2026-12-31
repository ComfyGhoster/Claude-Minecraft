package com.comfyghoster.comfysatmosphere.shadow;

// SOLO PARA LAS PRUEBAS (src/dev: no va en el jar publicado). En el mismo paquete que ShadowCasters para leer sus contadores
public final class DevShadowStats {
    private DevShadowStats() {
    }

    // "peor fotograma en ms / fotogramas de más de 10 ms" desde la última llamada, y vuelve a empezar
    public static String takeStats() {
        String text = String.format("peor %.1f ms, %d fotogramas > 10 ms, pendientes %d, por rehacer %d", ShadowCasters.worstNs / 1.0e6,
                ShadowCasters.slowFrames, ShadowCasters.QUEUE.size(), ShadowCasters.DIRTY.size());
        ShadowCasters.worstNs = 0;
        ShadowCasters.slowFrames = 0;
        return text;
    }
}
