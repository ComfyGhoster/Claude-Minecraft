package com.comfyghoster.comfyspanorama;

// Estado del modo panorámico: si está activado y cómo va la transición (0 = apagado del todo, 1 = encendido del todo).
// El progreso avanza en tiempo real (no en ticks del juego) para que la animación vaya fluida a cualquier FPS.
public final class PanoramaState {
    private static boolean enabled;
    // Encendido por OTRO mod (el modo Focus de Comfy's Combat, como al fijar a un enemigo en Ocarina of Time). Va aparte de la tecla: al
    // soltar el Focus se apaga, pero si lo encendiste tú con la tecla se queda
    private static boolean external;
    private static float linear;
    private static long lastNanos = System.nanoTime();

    private PanoramaState() {
    }

    public static boolean isEnabled() {
        return enabled;
    }

    // Lo llama Comfy's Combat por reflexión: NO cambiar el nombre ni los parámetros
    public static void setExternal(boolean on) {
        external = on;
    }

    public static void toggle() {
        enabled = !enabled;
    }

    // Avanza la animación hasta "ahora". Se llama desde todo lo que lee el progreso
    private static void advance() {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastNanos) / 1_000_000_000f);
        lastNanos = now;
        double seconds = Config.TRANSITION_SECONDS.get();
        if (seconds <= 0.0) {
            linear = enabled || external ? 1.0f : 0.0f;
            return;
        }
        float step = dt / (float) seconds;
        linear = enabled || external ? Math.min(1.0f, linear + step) : Math.max(0.0f, linear - step);
    }

    // Progreso suavizado (curva "smoothstep": arranca y frena despacio). 0 a 1
    public static float progress() {
        advance();
        return linear * linear * (3.0f - 2.0f * linear);
    }
}
