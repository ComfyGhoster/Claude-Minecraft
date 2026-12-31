package com.comfyghoster.comfysmonitor.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

// COMPARAR DOS SESIONES (Histórico → marca 2 → "Comparar"): para ver si un cambio (quitar un mod, cambiar la memoria, otros ajustes)
// ha mejorado o empeorado el juego. Para cada número: lo que dio la sesión A (la más vieja), la B (la más nueva) y la diferencia, en
// verde si es mejor y en rojo si es peor. También cómo cambió cada mod y qué mods se añadieron, quitaron o actualizaron entre una y otra.
// Las dos sesiones se leen en un hilo aparte; el panel solo dibuja el resultado
public final class Compare {
    private Compare() {
    }

    // Una fila: nombre, valor A, valor B, diferencia y si es mejor (1), peor (-1) o igual (0)
    public record Line(String label, String a, String b, String delta, int better) {
    }

    public record Result(Snapshot a, Snapshot b, List<Line> lines, List<Line> mods, List<String> added, List<String> removed, List<String> updated,
            boolean modListsKnown) {
    }

    public static volatile Result result;
    public static volatile boolean busy;
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Comfy's Monitor comparar");
        t.setDaemon(true);
        return t;
    });

    public static void compareAsync(SessionJson.Summary first, SessionJson.Summary second) {
        if (busy) {
            return;
        }
        busy = true;
        EXEC.execute(() -> {
            try {
                // (A = la más antigua, B = la más nueva)
                SessionJson.Summary older = first.startMs() <= second.startMs() ? first : second;
                SessionJson.Summary newer = older == first ? second : first;
                Snapshot a = SessionJson.readFull(older.json());
                Snapshot b = SessionJson.readFull(newer.json());
                result = a == null || b == null ? null : compute(a, b);
            } catch (Throwable t) {
                Monitor.LOG.warn("[Comfy's Monitor] No se pudieron comparar las sesiones: {}", t.toString());
                result = null;
            } finally {
                busy = false;
            }
        });
    }

    public static void clear() {
        result = null;
    }

    static Result compute(Snapshot a, Snapshot b) {
        List<Line> lines = new ArrayList<>();
        // (true = más es mejor)
        add(lines, "fps", a.fps, b.fps, true, 0, "");
        add(lines, "low1", a.low1, b.low1, true, 0, "");
        add(lines, "median", a.medianMs, b.medianMs, false, 1, " ms");
        add(lines, "worst_frame", a.worstMs, b.worstMs, false, 0, " ms");
        add(lines, "stutters_min", a.stuttersPerMin, b.stuttersPerMin, false, 1, "");
        add(lines, "worst_stutter", a.worstStutter, b.worstStutter, false, 0, " ms");
        add(lines, "gc_min", a.gcMsPerMin, b.gcMsPerMin, false, 0, " ms");
        add(lines, "gc_max", a.gcMax60, b.gcMax60, false, 0, " ms");
        if (a.tpsKnown || b.tpsKnown) {
            add(lines, "tps", a.tps, b.tps, true, 1, "");
        }
        if (a.server || b.server) {
            add(lines, "mspt", a.msptAvg, b.msptAvg, false, 1, " ms");
        }
        add(lines, "cpu", a.processCpu, b.processCpu, false, 0, " %");
        add(lines, "ram", a.heapUsed / 1048576.0f, b.heapUsed / 1048576.0f, false, 0, " MB");
        if (a.gpuOk && b.gpuOk) {
            add(lines, "gpu", a.gpuFrameMs, b.gpuFrameMs, false, 1, " ms");
        }
        // Los mods: lo que gastan (dibujo + servidor) y los tirones que causaron
        Map<String, float[]> mods = new LinkedHashMap<>();
        for (Snapshot.ModRow m : a.mods) {
            if (m.index >= ModResolver.FIRST_MOD || m.index >= 100_000) {
                mods.computeIfAbsent(m.name, k -> new float[4])[0] = m.render10 + m.server10;
                mods.get(m.name)[2] = m.stutterTop;
            }
        }
        for (Snapshot.ModRow m : b.mods) {
            if (m.index >= ModResolver.FIRST_MOD || m.index >= 100_000) {
                mods.computeIfAbsent(m.name, k -> new float[4])[1] = m.render10 + m.server10;
                mods.get(m.name)[3] = m.stutterTop;
            }
        }
        List<Map.Entry<String, float[]>> sorted = new ArrayList<>(mods.entrySet());
        sorted.sort((x, y) -> Float.compare(Math.max(y.getValue()[0], y.getValue()[1]), Math.max(x.getValue()[0], x.getValue()[1])));
        List<Line> modLines = new ArrayList<>();
        for (int i = 0; i < Math.min(12, sorted.size()); i++) {
            float[] v = sorted.get(i).getValue();
            float d = v[1] - v[0];
            int better = Math.abs(d) < 0.3f ? 0 : d < 0 ? 1 : -1;
            String stutters = (int) v[2] == (int) v[3] ? "" : "  (" + L.f("comfysmonitor.compare.stutters_change", (int) v[2], (int) v[3]) + ")";
            modLines.add(new Line(sorted.get(i).getKey(), Fmt.dec(v[0], 1) + " %", Fmt.dec(v[1], 1) + " %", signed(d, 1) + " %" + stutters, better));
        }
        // Mods añadidos, quitados o actualizados
        List<String> added = new ArrayList<>();
        List<String> removed = new ArrayList<>();
        List<String> updated = new ArrayList<>();
        boolean known = a.modList != null && b.modList != null;
        if (known) {
            Map<String, String> va = versions(a.modList);
            Map<String, String> vb = versions(b.modList);
            for (Map.Entry<String, String> e : vb.entrySet()) {
                String old = va.get(e.getKey());
                if (old == null) {
                    added.add(e.getKey() + " " + e.getValue());
                } else if (!old.equals(e.getValue())) {
                    updated.add(e.getKey() + " " + old + " → " + e.getValue());
                }
            }
            for (Map.Entry<String, String> e : va.entrySet()) {
                if (!vb.containsKey(e.getKey())) {
                    removed.add(e.getKey() + " " + e.getValue());
                }
            }
        }
        return new Result(a, b, lines, modLines, added, removed, updated, known);
    }

    private static Map<String, String> versions(String[] list) {
        Map<String, String> map = new HashMap<>();
        for (String entry : list) {
            int at = entry.lastIndexOf('@');
            map.put(at > 0 ? entry.substring(0, at) : entry, at > 0 ? entry.substring(at + 1) : "?");
        }
        return map;
    }

    private static void add(List<Line> lines, String key, float a, float b, boolean higherBetter, int decimals, String unit) {
        float d = b - a;
        float base = Math.max(Math.abs(a), 0.001f);
        float pct = d * 100.0f / base;
        // (menos de un 3 % de diferencia: igual)
        int better = Math.abs(pct) < 3.0f ? 0 : (d > 0) == higherBetter ? 1 : -1;
        String delta = signed(d, decimals) + unit + (Math.abs(a) > 0.001f ? "  (" + signed(pct, 0) + " %)" : "");
        lines.add(new Line(L.get("comfysmonitor.compare.metric." + key), Fmt.dec(a, decimals) + unit, Fmt.dec(b, decimals) + unit, delta, better));
    }

    private static String signed(float v, int decimals) {
        return (v > 0 ? "+" : "") + Fmt.dec(v, decimals);
    }
}
