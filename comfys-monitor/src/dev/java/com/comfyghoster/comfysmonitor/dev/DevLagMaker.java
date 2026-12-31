package com.comfyghoster.comfysmonitor.dev;

import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// Herramienta de desarrollo: SOLO al lanzar el juego desde el proyecto (runClient), y solo si DevMonitorTest la enciende.
// Fabrica "lag" a propósito para comprobar que el monitor encuentra al culpable:
// - en el hilo de dibujo: cada 3 s se queda ~80 ms dando vueltas sin hacer nada útil (un tirón)
// - en el servidor: cada 4 s, un tick de ~120 ms
// - basura: en cada fotograma crea ~1 MB de objetos que tira enseguida (para el recolector y la memoria por mod)
// - servidor lento (slowServerMs): todos los ticks tardan esos ms (el TPS baja)
// Como este código es de Comfy's Monitor, el monitor tiene que señalar a "Comfy's Monitor" (método DevLagMaker.burn...) como culpable
public final class DevLagMaker {
    public static volatile boolean renderLag;
    public static volatile boolean serverLag;
    public static volatile boolean garbage;
    // Servidor LENTO: cada tick tarda ~"slowServerMs" (80 ms = unos 12 TPS en vez de 20), para probar el TPS
    public static volatile int slowServerMs;
    public static volatile long lastRenderLagMs;
    private static long nextRender;
    private static long nextServer;
    private static volatile double sink;
    private static volatile Object keep;

    private DevLagMaker() {
    }

    public static void init() {
        if (FMLEnvironment.production) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, event -> onFrame());
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> onServerTick());
    }

    // Un solo tirón de "ms" milisegundos en el próximo fotograma (para una sesión de gravedad "atención")
    private static volatile int onceMs;

    public static void lagOnce(int ms) {
        onceMs = ms;
    }

    private static void onFrame() {
        int once = onceMs;
        if (once > 0) {
            onceMs = 0;
            burnRenderThread(once);
            lastRenderLagMs = System.currentTimeMillis();
        }
        if (!renderLag && !garbage) {
            return;
        }
        long now = System.nanoTime();
        if (renderLag && now >= nextRender) {
            nextRender = now + 3_000_000_000L;
            burnRenderThread(80);
            lastRenderLagMs = System.currentTimeMillis();
        }
        if (garbage) {
            makeGarbage();
        }
    }

    private static void onServerTick() {
        int slow = slowServerMs;
        if (slow > 0) {
            burnServerThread(slow);
        }
        if (!serverLag) {
            return;
        }
        long now = System.nanoTime();
        if (now >= nextServer) {
            nextServer = now + 4_000_000_000L;
            burnServerThread(120);
        }
    }

    // Dar vueltas sin parar durante "ms" milisegundos (un cálculo inútil que el compilador no puede quitar)
    private static void burnRenderThread(int ms) {
        long end = System.nanoTime() + ms * 1_000_000L;
        double x = 1.0;
        while (System.nanoTime() < end) {
            x = Math.sqrt(x + 1.5) * 1.0001;
        }
        sink = x;
    }

    private static void burnServerThread(int ms) {
        long end = System.nanoTime() + ms * 1_000_000L;
        double x = 2.0;
        while (System.nanoTime() < end) {
            x = Math.cbrt(x + 2.5) * 1.0001;
        }
        sink = x;
    }

    // ~1 MB de basura: 2000 trocitos de 512 bytes
    private static void makeGarbage() {
        Object[] pieces = new Object[2000];
        for (int i = 0; i < pieces.length; i++) {
            pieces[i] = new byte[512];
        }
        keep = pieces;
    }
}
