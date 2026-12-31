package com.comfyghoster.comfysmonitor.core;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GLCapabilities;

// Cuánto tarda cada FASE del dibujo de un fotograma, en la tarjeta gráfica (GPU) y en el procesador (CPU).
// Fases: cielo, terreno, entidades, bloques con datos, agua y cristal, partículas, nubes y clima, post-proceso (shaders) e interfaz.
//
// En el procesador basta un reloj (System.nanoTime) al pasar por cada fase. En la gráfica no: la gráfica trabaja por su cuenta, unos
// fotogramas por detrás. Para medirla se le piden "marcas de tiempo" (timestamp queries de OpenGL): "apunta la hora cuando llegues aquí".
// Las respuestas llegan 2 o 3 fotogramas después; solo se leen las que ya están listas (GL_QUERY_RESULT_AVAILABLE), así NUNCA se espera
// a la gráfica (esperarla frenaría el juego).
//
// La gráfica NO se puede medir por mod (no sabe de mods): solo por fase. Los mods que dibujan en una fase salen en esa fase.
// Todo esto ocurre en el hilo de dibujo, que es el único que puede hablar con OpenGL
public final class GpuTimer {
    // Las marcas: inicio del fotograma, inicio del mundo, después de cada fase y el final
    public static final int FRAME_START = 0;
    public static final int LEVEL_START = 1;
    public static final int AFTER_SKY = 2;
    public static final int AFTER_TERRAIN = 3;
    public static final int AFTER_ENTITIES = 4;
    public static final int AFTER_BLOCK_ENTITIES = 5;
    public static final int AFTER_TRANSLUCENT = 6;
    public static final int AFTER_PARTICLES = 7;
    public static final int AFTER_LEVEL = 8;
    public static final int GUI_START = 9;
    public static final int FRAME_END = 10;
    // (las marcas "principales": las de las fases)
    private static final int MAIN_MARKS = 11;
    // Las fases (entre dos marcas): PHASES[i] va de la marca i a la marca i+1
    public static final int PHASES = MAIN_MARKS - 1;

    // ---- EL DESGLOSE DE "MANO Y POST-PROCESO". Esa fase va de AFTER_LEVEL (el evento del final del mundo) hasta que empieza la
    // interfaz, y por medio pasan muchas cosas. Unas marcas más (puestas con un Mixin en GameRenderer, ver PostSplitMixin) la parten en
    // trozos que la cubren ENTERA: la suma de los trozos es la fase. Lo que pasa ahí (Minecraft 1.21.1 + NeoForge 21.1):
    //   GameRenderer.renderLevel(): levelRenderer.renderLevel(...) ya acabó -> [AFTER_LEVEL] los oyentes del evento AFTER_LEVEL
    //       -> [POST_LISTENERS_END] limpiar la profundidad + renderItemInHand (la mano) + lo que otros mods pongan al final
    //   GameRenderer.render(): renderLevel() vuelve -> [POST_LEVEL_END] tryTakeScreenshotIfNeeded -> [POST_OUTLINE_START]
    //       levelRenderer.doEntityOutline() (los contornos del efecto "brillo") -> [POST_OUTLINE_END]
    //       postEffect.process() (el efecto de cámara: ver como un creeper/araña en espectador...) -> [POST_EFFECT_END]
    //       bindWrite, limpiar, matrices de la interfaz, náusea, gui.render() hasta RenderGuiEvent.Pre = [GUI_START]
    // (OJO: el evento AFTER_LEVEL se lanza DESPUÉS de que LevelRenderer.renderLevel haya acabado: lo que haya al final de ese método va
    // en la fase "Nubes y clima", no aquí)
    public static final int POST_LISTENERS_END = 11;
    public static final int POST_LEVEL_END = 12;
    public static final int POST_OUTLINE_START = 13;
    public static final int POST_OUTLINE_END = 14;
    public static final int POST_EFFECT_END = 15;
    private static final int MARKS = 16;
    // Los trozos: el trozo i empieza en la marca POST_CHAIN[i] y acaba en la siguiente que se haya apuntado (o al acabar la fase)
    public static final int POST_SUBS = 6;
    private static final int[] POST_CHAIN = { AFTER_LEVEL, POST_LISTENERS_END, POST_LEVEL_END, POST_OUTLINE_START, POST_OUTLINE_END,
            POST_EFFECT_END };
    public static final String[] POST_SUB_IDS = { "after_level_listeners", "hand", "screenshot", "entity_outline", "camera_effect",
            "to_gui" };
    // Medias suavizadas (panel en directo) y sumas desde que arrancó el juego (sesiones), en ms; con los mismos fotogramas que las fases
    public static final float[] POST_GPU_MS = new float[POST_SUBS];
    public static final float[] POST_CPU_MS = new float[POST_SUBS];
    public static final double[] POST_GPU_SUM = new double[POST_SUBS];
    public static final double[] POST_CPU_SUM = new double[POST_SUBS];
    // Qué marcas del desglose han llegado alguna vez (bit = número de marca). Si una no llega nunca, otro mod cambió ese sitio y el
    // Mixin no lo encontró: su rato se suma al trozo de antes
    public static volatile int postSeenMask;
    // En qué trozo del dibujo está ahora el hilo de dibujo (lo apunta cada efecto medido, para saber dentro de qué fase va; ver GpuSpans):
    // 0..9 = la fase; ZONE_POST + i = el trozo i del post-proceso
    public static int zone;
    public static final int ZONE_POST = 100;

    // MODO DIAGNÓSTICO (opción gpuSyncDiagnostic, apagada por defecto). En algunas gráficas (AMD sobre todo, y las integradas) la marca
    // de tiempo se apunta cuando la gráfica LEE la orden, no cuando ha acabado lo de antes: trabajo de fases anteriores (el terreno) puede
    // "caer" en la fase siguiente. Con esto se hace glFinish() (esperar a que la gráfica lo acabe TODO) justo antes de la marca AFTER_LEVEL,
    // de cada marca del desglose y de GUI_START: así cada trozo solo lleva lo suyo. Coste: el procesador se queda esperando a la gráfica
    // varias veces por fotograma y se pierde el trabajo "en paralelo" de los dos: bajan los FPS (fácilmente un 20-40 %). Solo para medir
    public static volatile boolean syncDiagnostic;
    public static final String[] PHASE_IDS = { "setup", "sky", "terrain", "entities", "block_entities", "translucent", "particles",
            "weather", "post", "gui" };

    // Resultado (medias suavizadas, en ms): por fase, en la GPU y en la CPU
    public static final float[] GPU_MS = new float[PHASES];
    public static final float[] CPU_MS = new float[PHASES];
    public static volatile float gpuFrameMs;
    public static volatile float cpuFrameMs;
    public static volatile float cpuTickMs;
    public static volatile boolean gpuWorking;
    public static volatile String gpuStatus = "off";
    // Sumas desde que arrancó el juego (para las sesiones: la media de una sesión = lo que han subido entre su inicio y su final)
    public static final double[] GPU_SUM = new double[PHASES];
    public static final double[] CPU_SUM = new double[PHASES];
    public static volatile double gpuFrameSum;
    public static volatile double cpuFrameSum;
    public static volatile double tickSum;
    public static volatile long gpuFrames;
    public static volatile long cpuFrames;

    private static final long[] CPU_MARK = new long[MARKS];
    private static int cpuMask;

    // Consultas a la gráfica: 6 juegos (uno por fotograma en vuelo) de 11 marcas
    private static final int SLOTS = 6;
    private static int[] queries;
    private static final int[] SLOT_MASK = new int[SLOTS];
    private static final boolean[] SLOT_PENDING = new boolean[SLOTS];
    private static final int[] SLOT_FRAME = new int[SLOTS];
    private static final long[] RESULT = new long[MARKS];
    private static int slot = -1;
    private static int frameIndex;
    private static boolean disabled;
    private static boolean supported;
    private static boolean checked;
    private static long seenReset;

    private GpuTimer() {
    }

    private static boolean ready() {
        if (!checked) {
            checked = true;
            try {
                GLCapabilities caps = GL.getCapabilities();
                supported = caps.OpenGL33 || caps.GL_ARB_timer_query;
                if (supported) {
                    queries = new int[SLOTS * MARKS];
                    GL15C.glGenQueries(queries);
                    gpuStatus = "ok";
                } else {
                    gpuStatus = "unsupported";
                }
            } catch (Throwable t) {
                fail(t);
            }
        }
        return supported && !disabled;
    }

    private static void fail(Throwable t) {
        disabled = true;
        supported = false;
        gpuWorking = false;
        gpuStatus = "error";
        Monitor.LOG.warn("[Comfy's Monitor] Se desactiva la medida de la gráfica: {}", t.toString());
    }

    // Una marca. Solo se apunta la primera vez en cada fotograma (algunas fases se repiten)
    public static void mark(int mark) {
        if (!Monitor.detail) {
            return;
        }
        long now = System.nanoTime();
        if (mark == FRAME_START) {
            beginFrame(now);
            return;
        }
        int bit = 1 << mark;
        // (agua y cristal: hay dos pasos seguidos; vale el último)
        if ((cpuMask & bit) != 0 && mark != AFTER_TRANSLUCENT) {
            return;
        }
        cpuMask |= bit;
        if (mark >= POST_LISTENERS_END) {
            postSeenMask |= bit;
        }
        // (el trozo en el que entra ahora el dibujo: lo apuntan los efectos medidos, ver GpuSpans)
        zone = mark == AFTER_LEVEL ? ZONE_POST : mark >= POST_LISTENERS_END ? ZONE_POST + (mark - POST_LISTENERS_END + 1) : mark;
        // Modo diagnóstico: antes de las marcas del post-proceso se espera a que la gráfica acabe todo lo anterior (ver syncDiagnostic).
        // La espera se apunta aparte y la hora del procesador se toma DESPUÉS, así la espera va al trozo de antes
        if (syncDiagnostic && slot >= 0 && (mark == AFTER_LEVEL || mark == GUI_START || mark >= POST_LISTENERS_END)) {
            try {
                GL11C.glFinish();
            } catch (Throwable t) {
                fail(t);
                slot = -1;
            }
            long after = System.nanoTime();
            syncWaitSum += (after - now) / 1_000_000.0;
            now = after;
        }
        CPU_MARK[mark] = now;
        if (slot >= 0) {
            try {
                GL33C.glQueryCounter(queries[slot * MARKS + mark], GL33C.GL_TIMESTAMP);
                SLOT_MASK[slot] |= bit;
            } catch (Throwable t) {
                fail(t);
                slot = -1;
            }
        }
        if (mark == FRAME_END) {
            endFrame();
        }
    }

    private static void beginFrame(long now) {
        if (seenReset != Monitor.resetGeneration) {
            seenReset = Monitor.resetGeneration;
            java.util.Arrays.fill(GPU_MS, 0.0f);
            java.util.Arrays.fill(CPU_MS, 0.0f);
            java.util.Arrays.fill(POST_GPU_MS, 0.0f);
            java.util.Arrays.fill(POST_CPU_MS, 0.0f);
            gpuFrameMs = 0.0f;
            cpuFrameMs = 0.0f;
        }
        cpuMask = 1;
        zone = 0;
        CPU_MARK[FRAME_START] = now;
        slot = -1;
        if (!ready()) {
            return;
        }
        try {
            collect();
            int next = frameIndex % SLOTS;
            frameIndex++;
            if (!SLOT_PENDING[next]) {
                slot = next;
                SLOT_MASK[slot] = 1;
                GL33C.glQueryCounter(queries[slot * MARKS + FRAME_START], GL33C.GL_TIMESTAMP);
            }
        } catch (Throwable t) {
            fail(t);
            slot = -1;
        }
    }

    private static void endFrame() {
        // CPU: cada fase va de una marca a la siguiente que SÍ se apuntó (si falta una marca, ese rato se suma a la fase anterior)
        int prev = FRAME_START;
        for (int m = 1; m < MAIN_MARKS; m++) {
            if ((cpuMask & (1 << m)) != 0) {
                float ms = (CPU_MARK[m] - CPU_MARK[prev]) / 1_000_000.0f;
                CPU_SUM[prev] += ms;
                for (int p = prev; p < m; p++) {
                    CPU_MS[p] += ((p == prev ? ms : 0.0f) - CPU_MS[p]) * 0.05f;
                }
                prev = m;
            }
        }
        splitPost(CPU_MARK, cpuMask, POST_CPU_SUM, POST_CPU_MS);
        cpuFrameMs += ((CPU_MARK[FRAME_END] - CPU_MARK[FRAME_START]) / 1_000_000.0f - cpuFrameMs) * 0.05f;
        cpuTickMs += (FrameTimer.clientTickNsLastFrame / 1_000_000.0f - cpuTickMs) * 0.05f;
        cpuFrameSum += (CPU_MARK[FRAME_END] - CPU_MARK[FRAME_START]) / 1_000_000.0;
        tickSum += FrameTimer.clientTickNsLastFrame / 1_000_000.0;
        cpuFrames++;
        if (slot >= 0) {
            SLOT_PENDING[slot] = true;
            SLOT_FRAME[slot] = frameIndex;
            slot = -1;
        }
    }

    // Lee las respuestas que ya hayan llegado (de fotogramas anteriores), sin esperar
    private static void collect() {
        for (int s = 0; s < SLOTS; s++) {
            if (!SLOT_PENDING[s]) {
                continue;
            }
            int last = queries[s * MARKS + FRAME_END];
            if (GL15C.glGetQueryObjecti(last, GL15C.GL_QUERY_RESULT_AVAILABLE) == 0) {
                // (si una respuesta no llega nunca, a los 60 fotogramas se da por perdida y el juego de consultas vuelve a usarse)
                if (frameIndex - SLOT_FRAME[s] > 60) {
                    SLOT_PENDING[s] = false;
                }
                continue;
            }
            int mask = SLOT_MASK[s];
            for (int m = 0; m < MARKS; m++) {
                if ((mask & (1 << m)) != 0) {
                    RESULT[m] = GL33C.glGetQueryObjecti64(queries[s * MARKS + m], GL15C.GL_QUERY_RESULT);
                }
            }
            SLOT_PENDING[s] = false;
            if ((mask & 1) == 0 || (mask & (1 << FRAME_END)) == 0) {
                continue;
            }
            int prev = FRAME_START;
            for (int m = 1; m < MAIN_MARKS; m++) {
                if ((mask & (1 << m)) != 0) {
                    float ms = Math.max(0, RESULT[m] - RESULT[prev]) / 1_000_000.0f;
                    GPU_SUM[prev] += ms;
                    for (int p = prev; p < m; p++) {
                        GPU_MS[p] += ((p == prev ? ms : 0.0f) - GPU_MS[p]) * 0.05f;
                    }
                    prev = m;
                }
            }
            splitPost(RESULT, mask, POST_GPU_SUM, POST_GPU_MS);
            float frame = Math.max(0, RESULT[FRAME_END] - RESULT[FRAME_START]) / 1_000_000.0f;
            gpuFrameMs = gpuWorking ? gpuFrameMs + (frame - gpuFrameMs) * 0.05f : frame;
            gpuFrameSum += frame;
            gpuFrames++;
            gpuWorking = true;
        }
    }

    // (para no crear un array en cada fotograma)
    private static final float[] SPLIT = new float[POST_SUBS];

    // Reparte la fase "post" (de AFTER_LEVEL a la siguiente marca principal que se apuntó, igual que la fase) entre sus trozos. Si falta
    // una marca del desglose, su rato va al trozo de antes; así la suma de los trozos es SIEMPRE la fase. Vale para la gráfica (horas de
    // las consultas) y para el procesador (System.nanoTime): las dos en nanosegundos
    private static void splitPost(long[] time, int mask, double[] sum, float[] smooth) {
        if ((mask & (1 << AFTER_LEVEL)) == 0) {
            return;
        }
        int end = -1;
        for (int m = AFTER_LEVEL + 1; m < MAIN_MARKS; m++) {
            if ((mask & (1 << m)) != 0) {
                end = m;
                break;
            }
        }
        if (end < 0) {
            return;
        }
        java.util.Arrays.fill(SPLIT, 0.0f);
        long endTime = time[end];
        long prevTime = time[AFTER_LEVEL];
        int prevSub = 0;
        for (int i = 1; i < POST_SUBS; i++) {
            int m = POST_CHAIN[i];
            if ((mask & (1 << m)) == 0) {
                continue;
            }
            long t = time[m];
            // (una marca fuera de orden no vale: su rato se queda en el trozo de antes)
            if (t < prevTime || t > endTime) {
                continue;
            }
            SPLIT[prevSub] += (t - prevTime) / 1_000_000.0f;
            prevSub = i;
            prevTime = t;
        }
        SPLIT[prevSub] += Math.max(0, endTime - prevTime) / 1_000_000.0f;
        for (int i = 0; i < POST_SUBS; i++) {
            sum[i] += SPLIT[i];
            smooth[i] += (SPLIT[i] - smooth[i]) * 0.05f;
        }
    }

    // Lo que ha esperado el modo diagnóstico (glFinish) desde que arrancó el juego, en ms
    public static volatile double syncWaitSum;

    // Si se deja de medir con detalle, se olvidan las consultas a medias (al volver se empieza limpio)
    public static void stop() {
        java.util.Arrays.fill(SLOT_PENDING, false);
        slot = -1;
        gpuWorking = false;
    }
}
