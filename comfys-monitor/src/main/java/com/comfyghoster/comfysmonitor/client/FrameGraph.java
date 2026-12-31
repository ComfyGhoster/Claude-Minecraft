package com.comfyghoster.comfysmonitor.client;

import com.comfyghoster.comfysmonitor.core.FrameTimer;

import net.minecraft.client.gui.GuiGraphics;

// La gráfica del tiempo de cada fotograma: una columna por píxel (cada columna es un trocito de tiempo y su altura, el fotograma más
// lento de ese trocito). Verde = normal, ámbar = lento, rojo = tirón. Así se dibuja con un solo rectángulo por columna, sin crear nada
public final class FrameGraph {
    // Copia congelada (al pulsar "Pausar")
    private static float[] frozenMs;
    private static long[] frozenEnd;
    private static boolean[] frozenStutter;
    private static long frozenFrames;
    private static long frozenNow;
    private static boolean frozen;

    private static final float[] COLUMN_MS = new float[1024];
    private static final boolean[] COLUMN_STUTTER = new boolean[1024];

    private FrameGraph() {
    }

    public static void freeze(boolean value) {
        frozen = value;
        if (value) {
            frozenMs = FrameTimer.FRAME_MS.clone();
            frozenEnd = FrameTimer.FRAME_END.clone();
            frozenStutter = FrameTimer.FRAME_STUTTER.clone();
            frozenFrames = FrameTimer.frames;
            frozenNow = System.nanoTime();
        } else {
            frozenMs = null;
            frozenEnd = null;
            frozenStutter = null;
        }
    }

    // La gráfica del SERVIDOR (un jugador): cuánto tardó cada tick en los últimos "seconds" segundos. Raya = 50 ms (lo máximo sano);
    // rojo = tick de más de 50 ms (el mundo va más lento), ámbar = de más de 40. Un rectángulo por columna
    private static final float[] TICK_COLUMN = new float[1024];

    public static void drawTicks(GuiGraphics g, int x, int y, int w, int h, float seconds) {
        Look.Theme t = Look.T;
        g.fill(x, y, x + w, y + h, t.graphBg);
        int columns = Math.min(w, TICK_COLUMN.length);
        java.util.Arrays.fill(TICK_COLUMN, 0, columns, 0.0f);
        long now = frozen ? frozenNow : System.nanoTime();
        long ticks = FrameTimer.ticks;
        long window = (long) (seconds * 1e9);
        float max = 0.0f;
        for (long k = ticks - 1; k >= 0 && k > ticks - FrameTimer.TICK_CAP + 8; k--) {
            int i = (int) (k & (FrameTimer.TICK_CAP - 1));
            long age = now - FrameTimer.TICK_END[i];
            if (age < 0) {
                continue;
            }
            if (age > window) {
                break;
            }
            int col = columns - 1 - (int) (age * columns / Math.max(1, window));
            if (col >= 0 && col < columns) {
                TICK_COLUMN[col] = Math.max(TICK_COLUMN[col], FrameTimer.TICK_MS[i]);
            }
            max = Math.max(max, FrameTimer.TICK_MS[i]);
        }
        float top = Math.max(60.0f, Math.min(500.0f, max * 1.1f));
        int y50 = y + h - Math.round(h * 50.0f / top);
        g.fill(x, y50, x + w, y50 + 1, t.graphLine);
        float last = 0.0f;
        for (int c = 0; c < columns; c++) {
            float v = TICK_COLUMN[c];
            if (v <= 0.0f) {
                v = last;
            } else {
                last = v;
            }
            if (v <= 0.0f) {
                continue;
            }
            int bar = Math.max(1, Math.min(h, Math.round(h * v / top)));
            g.fill(x + c, y + h - bar, x + c + 1, y + h, v > 50.0f ? t.danger : v > 40.0f ? t.warn : t.accent);
        }
    }

    // El TPS de una sesión guardada (un valor por trocito; 20 = arriba del todo). Verde 18-20, ámbar 15-18, rojo por debajo de 15
    public static void drawTps(GuiGraphics g, int x, int y, int w, int h, float[] tps) {
        Look.Theme t = Look.T;
        g.fill(x, y, x + w, y + h, t.graphBg);
        int y15 = y + h - Math.round(h * 15.0f / 20.0f);
        g.fill(x, y15, x + w, y15 + 1, t.graphLine);
        int n = tps.length;
        if (n == 0 || w <= 0) {
            return;
        }
        for (int c = 0; c < w; c++) {
            int from = (int) ((long) c * n / w);
            int to = Math.max(from + 1, (int) ((long) (c + 1) * n / w));
            float v = 99.0f;
            for (int k = from; k < to && k < n; k++) {
                if (tps[k] >= 0) {
                    v = Math.min(v, tps[k]);
                }
            }
            if (v > 20.0f) {
                continue;
            }
            int bar = Math.max(1, Math.min(h, Math.round(h * v / 20.0f)));
            g.fill(x + c, y + h - bar, x + c + 1, y + h, v >= 18.0f ? t.accent : v >= 15.0f ? t.warn : t.danger);
        }
    }

    // La gráfica de una SESIÓN guardada: su línea de tiempo (el fotograma más lento de cada trocito). También un rectángulo por columna
    public static void drawTimeline(GuiGraphics g, int x, int y, int w, int h, float[] values, boolean[] stutter) {
        Look.Theme t = Look.T;
        g.fill(x, y, x + w, y + h, t.graphBg);
        int n = values.length;
        if (n == 0 || w <= 0) {
            return;
        }
        float max = 0.0f;
        for (float v : values) {
            max = Math.max(max, v);
        }
        float top = Math.max(40.0f, Math.min(500.0f, max * 1.1f));
        int y60 = y + h - Math.round(h * 16.7f / top);
        int y30 = y + h - Math.round(h * 33.3f / top);
        g.fill(x, y60, x + w, y60 + 1, t.graphLine);
        g.fill(x, y30, x + w, y30 + 1, t.graphLine);
        for (int c = 0; c < w; c++) {
            int from = (int) ((long) c * n / w);
            int to = Math.max(from + 1, (int) ((long) (c + 1) * n / w));
            float v = 0.0f;
            boolean st = false;
            for (int k = from; k < to && k < n; k++) {
                v = Math.max(v, values[k]);
                st |= k < stutter.length && stutter[k];
            }
            if (v <= 0.0f) {
                continue;
            }
            int bar = Math.max(1, Math.min(h, Math.round(h * v / top)));
            g.fill(x + c, y + h - bar, x + c + 1, y + h, st ? t.danger : v > 33.4f ? t.warn : t.accent);
        }
    }

    // Dibuja los últimos "seconds" segundos en el rectángulo (x, y, w, h). "budgetLines": las rayas de 60 y 30 FPS. Devuelve el máximo (ms)
    public static float draw(GuiGraphics g, int x, int y, int w, int h, float seconds, boolean background, boolean budgetLines) {
        Look.Theme t = Look.T;
        if (background) {
            g.fill(x, y, x + w, y + h, t.graphBg);
        }
        float[] ms = frozen ? frozenMs : FrameTimer.FRAME_MS;
        long[] end = frozen ? frozenEnd : FrameTimer.FRAME_END;
        boolean[] stutter = frozen ? frozenStutter : FrameTimer.FRAME_STUTTER;
        long frames = frozen ? frozenFrames : FrameTimer.frames;
        long now = frozen ? frozenNow : System.nanoTime();
        int columns = Math.min(w, COLUMN_MS.length);
        java.util.Arrays.fill(COLUMN_MS, 0, columns, 0.0f);
        java.util.Arrays.fill(COLUMN_STUTTER, 0, columns, false);
        long window = (long) (seconds * 1e9);
        float max = 0.0f;
        for (long k = frames - 1; k >= 0 && k > frames - FrameTimer.CAP + 32; k--) {
            int i = (int) (k & (FrameTimer.CAP - 1));
            long age = now - end[i];
            if (age > window) {
                break;
            }
            int col = columns - 1 - (int) (age * columns / Math.max(1, window));
            if (col < 0 || col >= columns) {
                continue;
            }
            // (un fotograma largo ocupa todas las columnas del tiempo que duró: así un tirón se ve como un bloque, no como una raya)
            long duration = (long) (ms[i] * 1_000_000.0f);
            int first = Math.max(0, columns - 1 - (int) ((age + duration) * columns / Math.max(1, window)));
            for (int c = first; c <= col; c++) {
                if (ms[i] > COLUMN_MS[c]) {
                    COLUMN_MS[c] = ms[i];
                }
                if (stutter[i]) {
                    COLUMN_STUTTER[c] = true;
                }
            }
            max = Math.max(max, ms[i]);
        }
        // Escala: siempre se ve la raya de 30 FPS (33 ms); si hay algo más lento, la escala crece (hasta 250 ms)
        float top = Math.max(40.0f, Math.min(250.0f, max * 1.1f));
        if (budgetLines) {
            int y60 = y + h - Math.round(h * 16.7f / top);
            int y30 = y + h - Math.round(h * 33.3f / top);
            g.fill(x, y60, x + w, y60 + 1, t.graphLine);
            g.fill(x, y30, x + w, y30 + 1, t.graphLine);
        }
        // Las columnas vacías (sin fotograma) siguen al vecino: si no, a muchos FPS la gráfica salta
        float last = 0.0f;
        for (int c = 0; c < columns; c++) {
            float v = COLUMN_MS[c];
            if (v <= 0.0f) {
                v = last;
            } else {
                last = v;
            }
            if (v <= 0.0f) {
                continue;
            }
            int bar = Math.max(1, Math.min(h, Math.round(h * v / top)));
            int color = COLUMN_STUTTER[c] ? t.danger : v > 33.4f ? t.warn : t.accent;
            g.fill(x + c, y + h - bar, x + c + 1, y + h, color);
        }
        return max;
    }
}
