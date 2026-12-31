package com.comfyghoster.comfysmonitor.core;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

// El "interruptor general" del monitor y lo que comparten todas sus partes.
// "volatile" quiere decir que, cuando un hilo cambia el valor, los demás hilos lo ven enseguida (sin eso, cada hilo podría quedarse con
// una copia vieja). Lo usamos porque aquí escriben el hilo de dibujo (Render thread) y leen el hilo del muestreador, el del servidor...
//
// El monitor cuesta CERO cuando está apagado: todos los relojes, mixins y eventos miran primero "on" (o "detail") y, si es false,
// se van sin hacer nada. Se enciende SOLO:
// - mientras hay una SESIÓN grabando (automática cada X minutos, o "en directo" con el botón REC del panel)
// - mientras el panel (tecla Y) o el mini panel (F6) están a la vista (datos en directo solo mientras se miran)
public final class Monitor {
    public static final Logger LOG = LogUtils.getLogger();

    // ¿Midiendo? (muestreo, fotogramas, tirones, recolector, gráfica por fases, entidades... todo)
    public static volatile boolean on;
    // (lo mismo que "on": los mixins y la gráfica miran este; se deja aparte por si algún día se quiere un modo más ligero)
    public static volatile boolean detail;
    // ¿Hay algo a la vista (panel o mini panel)? Solo entonces se prepara el resumen en directo 4 veces por segundo
    public static volatile boolean uiVisible;

    private static volatile boolean overlay;
    private static volatile boolean panel;
    private static volatile boolean session;
    // (solo para las pruebas de desarrollo: apaga TODO, para medir cómo va el juego sin el monitor)
    private static volatile boolean forceOff;

    // Las opciones que se miran a menudo (copiadas aquí al cargar la config, para no leer el archivo cada vez)
    // ¿El juego está en pausa (menú de Esc en un mundo de un jugador)? Entonces el servidor no hace ticks, y ese rato no cuenta para el TPS
    public static volatile boolean gamePaused;
    // ¿Contar también partículas, sonidos, red y registro por mod? (opción "worldStats"; si se apaga, esos parches no hacen nada)
    public static volatile boolean trackers = true;
    public static volatile long lastPausedNs;
    public static volatile int intervalMs = 10;
    public static volatile float stutterMultiplier = 2.5f;
    public static volatile boolean jfrWanted;
    // El límite de FPS que aplica el juego ahora y si la sincronización vertical está puesta (los copia el hilo de dibujo)
    public static volatile int fpsLimit = 260;
    public static volatile boolean vsync;

    // Los dos hilos que se "fotografían": el de dibujo (siempre) y el del servidor integrado (solo en un mundo de un jugador)
    public static volatile Thread renderThread;
    public static volatile Thread serverThread;

    // El último resumen listo para dibujar (lo prepara el muestreador 4 veces por segundo; la pantalla solo lo lee)
    public static volatile Snapshot snapshot = Snapshot.EMPTY;

    // Petición de borrar todos los datos (botón "Reiniciar"): la atiende cada parte en su propio hilo
    public static volatile long resetGeneration;

    private Monitor() {
    }

    public static void setOverlay(boolean value) {
        overlay = value;
        update();
    }

    public static void setPanel(boolean value) {
        panel = value;
        update();
    }

    public static void setSession(boolean value) {
        session = value;
        update();
    }

    public static void setForceOff(boolean value) {
        forceOff = value;
        update();
    }

    public static boolean overlayVisible() {
        return overlay;
    }

    public static boolean panelOpen() {
        return panel;
    }

    public static boolean sessionActive() {
        return session;
    }

    private static void update() {
        boolean wasOn = on;
        boolean wasUi = uiVisible;
        on = !forceOff && (session || overlay || panel);
        detail = on;
        uiVisible = !forceOff && (overlay || panel);
        if ((on && !wasOn) || (uiVisible && !wasUi)) {
            // (despierta al muestreador para que empiece ya, sin esperar a su siguiente vuelta)
            Sampler.wake();
        }
    }

    public static void requestReset() {
        resetGeneration++;
        Sampler.wake();
    }

    // ¿Estamos en el hilo del servidor integrado?
    public static boolean onServerThread() {
        return Thread.currentThread() == serverThread;
    }
}
