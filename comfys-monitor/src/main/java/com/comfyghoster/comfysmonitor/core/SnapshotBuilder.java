package com.comfyghoster.comfysmonitor.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.comfyghoster.comfysmonitor.core.Snapshot.ModRow;
import com.comfyghoster.comfysmonitor.core.Snapshot.Stutter;
import com.comfyghoster.comfysmonitor.core.Snapshot.TypeRow;
import com.comfyghoster.comfysmonitor.core.Snapshot.Verdict;

// Prepara el resumen (Snapshot) a partir de todo lo medido. Se ejecuta en el hilo del muestreador, unas 4 veces por segundo y solo si
// hay algo a la vista. Aquí se cuenta, se ordena y se decide el veredicto; la pantalla ya no tiene que pensar
final class SnapshotBuilder {
    private static final long S10 = 10_000_000_000L;
    private static final long S60 = 60_000_000_000L;

    private final Sampler s;
    private final float[] frameScratch = new float[FrameTimer.CAP];
    private final int[] r10 = new int[ModResolver.MAX];
    private final int[] r60 = new int[ModResolver.MAX];
    private final int[] s10 = new int[ModResolver.MAX];
    private final int[] s60 = new int[ModResolver.MAX];
    private final int[] methodCounts = new int[Sampler.MAX_METHODS];
    private final int[] methodTouched = new int[Sampler.MAX_METHODS];
    private final int[] topId = new int[ModResolver.MAX * 5];
    private final int[] topCount = new int[ModResolver.MAX * 5];
    private final float[] allocRate = new float[ModResolver.MAX];
    private final long[] allocPrev = new long[ModResolver.MAX];
    private long allocPrevNs;
    private long prevFrames;
    private long prevTicks;
    private long prevClientTicks;
    private long lastBuildNs;

    SnapshotBuilder(Sampler sampler) {
        this.s = sampler;
    }

    // El resumen de una sesión entera (al acabarla): lo prepara SessionBuilder con los contadores de la sesión
    Snapshot buildSession(Session session, long now, String reason, boolean complete, boolean finalBuild) {
        return SessionBuilder.build(s, session, now, reason, complete, finalBuild);
    }

    void clear() {
        Arrays.fill(allocRate, 0.0f);
        Arrays.fill(allocPrev, 0L);
        allocPrevNs = 0;
        for (EntityStats.TypeStat stat : EntityStats.STATS.values()) {
            stat.renderMsPerFrame = 0;
            stat.renderPerFrame = 0;
            stat.tickMsPerTick = 0;
            stat.tickPerTick = 0;
            stat.clientTickMsPerTick = 0;
            stat.clientTickPerTick = 0;
        }
    }

    // La duración normal de un fotograma (mediana de los últimos 3 s): con ella se decide qué fotograma es un tirón
    private final float[] tickScratch = new float[256];

    void updateMedian(long now) {
        int n = collectFrames(now, 3_000_000_000L);
        if (n >= 10) {
            Arrays.sort(frameScratch, 0, n);
            Sampler.medianFrameMs = frameScratch[n / 2];
        }
        // Lo mismo con los ticks del servidor (los de los últimos 3 s)
        long t = FrameTimer.ticks;
        int m = 0;
        for (long k = t - 1; k >= 0 && k > t - FrameTimer.TICK_CAP + 8 && m < tickScratch.length; k--) {
            int i = (int) (k & (FrameTimer.TICK_CAP - 1));
            if (now - FrameTimer.TICK_END[i] > 3_000_000_000L) {
                break;
            }
            tickScratch[m++] = FrameTimer.TICK_MS[i];
        }
        if (m >= 10) {
            Arrays.sort(tickScratch, 0, m);
            Sampler.medianTickMs = tickScratch[m / 2];
        }
    }

    // Copia (de la más nueva a la más vieja) la duración de los fotogramas que acabaron en la ventana pedida
    private int collectFrames(long now, long window) {
        long f = FrameTimer.frames;
        int n = 0;
        for (long k = f - 1; k >= 0 && k > f - FrameTimer.CAP + 32; k--) {
            int i = (int) (k & (FrameTimer.CAP - 1));
            if (now - FrameTimer.FRAME_END[i] > window) {
                break;
            }
            frameScratch[n++] = FrameTimer.FRAME_MS[i];
        }
        return n;
    }

    Snapshot build(long now) {
        Snapshot out = new Snapshot();
        out.ready = true;
        out.builtNs = now;
        out.wallMs = System.currentTimeMillis();
        out.intervalMs = Monitor.intervalMs;
        out.totalSamples = s.total;
        out.samplerCostPct = s.costPct;
        out.modsInstalled = ModResolver.installed();
        boolean gap = lastBuildNs == 0 || now - lastBuildNs > 1_500_000_000L;
        float dtSeconds = gap ? 0 : (now - lastBuildNs) / 1e9f;
        lastBuildNs = now;

        frames(out, now);
        int[] totals = samples(now);
        mods(out, totals);
        out.stutters = s.stutterList();
        out.stutterMsTotal = s.stutterMsTotal;
        entities(out, gap);
        memory(out, now);
        threads(out);
        server(out, now);
        gpu(out);
        alloc(out, now, dtSeconds);
        verdict(out, now);
        return out;
    }

    // ---- Fotogramas: FPS medios, 1 % bajo (el FPS de los fotogramas más lentos), mediana, el peor y los tirones
    private void frames(Snapshot out, long now) {
        int n = collectFrames(now, S10);
        out.fpsLimit = Monitor.fpsLimit;
        if (n == 0) {
            return;
        }
        double sum = 0;
        float worst = 0;
        for (int i = 0; i < n; i++) {
            sum += frameScratch[i];
            worst = Math.max(worst, frameScratch[i]);
        }
        out.avgMs = (float) (sum / n);
        out.fps = (float) (1000.0 * n / Math.max(1.0, sum));
        out.worstMs = worst;
        Arrays.sort(frameScratch, 0, n);
        out.medianMs = frameScratch[n / 2];
        float p99 = frameScratch[Math.min(n - 1, (int) Math.floor(n * 0.99))];
        out.low1 = 1000.0f / Math.max(0.1f, p99);
        long f = FrameTimer.frames;
        int stutters = 0;
        for (long k = f - 1; k >= 0 && k > f - FrameTimer.CAP + 32; k--) {
            int i = (int) (k & (FrameTimer.CAP - 1));
            if (now - FrameTimer.FRAME_END[i] > S10) {
                break;
            }
            if (FrameTimer.FRAME_STUTTER[i]) {
                stutters++;
            }
        }
        out.stutters10 = stutters;
    }

    // ---- Las fotos de los últimos 10 y 60 s, contadas por mod y por método. Devuelve {dibujo 10 s, servidor 10 s, dibujo 60 s, servidor 60 s}
    private int[] samples(long now) {
        Arrays.fill(r10, 0);
        Arrays.fill(r60, 0);
        Arrays.fill(s10, 0);
        Arrays.fill(s60, 0);
        int touchedMethods = 0;
        int tr10 = 0;
        int ts10 = 0;
        int tr60 = 0;
        int ts60 = 0;
        long available = Math.min(s.total, Sampler.CAP);
        for (long k = 0, i = (s.head - 1) & (Sampler.CAP - 1); k < available; k++, i = (i - 1) & (Sampler.CAP - 1)) {
            int idx = (int) i;
            long age = now - s.time[idx];
            if (age > S60) {
                break;
            }
            int m = s.mod[idx];
            boolean render = s.thread[idx] == FrameTimer.RENDER;
            if (age <= S10) {
                if (render) {
                    r10[m]++;
                    tr10++;
                } else {
                    s10[m]++;
                    ts10++;
                }
            }
            if (render) {
                r60[m]++;
                tr60++;
            } else {
                s60[m]++;
                ts60++;
            }
            int method = s.method[idx];
            if (method >= 0) {
                if (methodCounts[method]++ == 0) {
                    methodTouched[touchedMethods++] = method;
                }
            }
        }
        // Los 5 métodos que más salen de cada mod
        Arrays.fill(topId, -1);
        Arrays.fill(topCount, 0);
        for (int t = 0; t < touchedMethods; t++) {
            int method = methodTouched[t];
            int c = methodCounts[method];
            methodCounts[method] = 0;
            int base = s.methodMod[method] * 5;
            for (int slot = 0; slot < 5; slot++) {
                if (c > topCount[base + slot]) {
                    for (int move = 4; move > slot; move--) {
                        topCount[base + move] = topCount[base + move - 1];
                        topId[base + move] = topId[base + move - 1];
                    }
                    topCount[base + slot] = c;
                    topId[base + slot] = method;
                    break;
                }
            }
        }
        return new int[] { tr10, ts10, tr60, ts60 };
    }

    private void mods(Snapshot out, int[] totals) {
        int tr10 = totals[0];
        int ts10 = totals[1];
        int tr60 = totals[2];
        int ts60 = totals[3];
        out.renderSamples10 = tr10;
        out.serverSamples10 = ts10;
        out.waitPct10 = tr10 == 0 ? 0 : r10[ModResolver.WAIT] * 100.0f / tr10;
        out.serverIdlePct10 = ts10 == 0 ? 0 : s10[ModResolver.IDLE] * 100.0f / ts10;
        float stutterTotal = s.stutterMsTotal;
        List<ModRow> rows = new ArrayList<>();
        int count = ModResolver.count();
        int active = 0;
        for (int m = 0; m < count; m++) {
            int samples = r60[m] + s60[m];
            if (samples == 0 && s.stutterAny[m] == 0 && allocRate[m] < 0.05f) {
                continue;
            }
            ModRow row = new ModRow();
            row.index = m;
            row.name = ModResolver.name(m);
            row.id = ModResolver.id(m);
            row.kind = ModResolver.kind(m);
            row.parent = ModResolver.parent(m);
            row.render10 = tr10 == 0 ? 0 : r10[m] * 100.0f / tr10;
            row.render60 = tr60 == 0 ? 0 : r60[m] * 100.0f / tr60;
            row.server10 = ts10 == 0 ? 0 : s10[m] * 100.0f / ts10;
            row.server60 = ts60 == 0 ? 0 : s60[m] * 100.0f / ts60;
            row.stutterTop = s.stutterTop[m];
            row.stutterAny = s.stutterAny[m];
            row.stutterMs = s.stutterMs[m];
            row.allocMBs = allocRate[m];
            row.samples60 = samples;
            float cpu = row.render10 + 0.5f * row.server10;
            row.score = stutterTotal > 0 ? 0.4f * cpu + 0.6f * (row.stutterMs * 100.0f / stutterTotal) : cpu;
            List<Snapshot.MethodRow> methods = new ArrayList<>(5);
            for (int slot = 0; slot < 5; slot++) {
                int id = topId[m * 5 + slot];
                if (id < 0) {
                    break;
                }
                int c = topCount[m * 5 + slot];
                methods.add(new Snapshot.MethodRow(s.methodName[id], samples == 0 ? 0 : c * 100.0f / samples, c));
            }
            row.methods = methods.toArray(new Snapshot.MethodRow[0]);
            rows.add(row);
            if (m >= ModResolver.FIRST_MOD && samples > 0) {
                active++;
            }
        }
        out.modsActive = active;
        ModRow[] array = rows.toArray(new ModRow[0]);
        out.mods = array;
        out.sortScore = order(array, r -> r.score);
        out.sortRender = order(array, r -> r.render10 + r.render60 * 0.001f);
        out.sortServer = order(array, r -> r.server10 + r.server60 * 0.001f);
        out.sortStutter = order(array, r -> r.stutterMs + r.stutterTop * 0.001f);
        out.sortAlloc = order(array, r -> r.allocMBs);
        // Los 5 más sospechosos: sin contar el propio Minecraft ni las esperas
        List<ModRow> culprits = new ArrayList<>();
        for (int i : out.sortScore) {
            ModRow row = array[i];
            if (row.index == ModResolver.VANILLA || row.index == ModResolver.WAIT || row.index == ModResolver.IDLE
                    || row.index == ModResolver.OTHER || row.score < 0.05f) {
                continue;
            }
            culprits.add(row);
            if (culprits.size() == 5) {
                break;
            }
        }
        out.culprits = culprits.toArray(new ModRow[0]);
    }

    interface Key {
        float of(ModRow row);
    }

    static int[] order(ModRow[] rows, Key key) {
        Integer[] idx = new Integer[rows.length];
        float[] keys = new float[rows.length];
        for (int i = 0; i < rows.length; i++) {
            idx[i] = i;
            keys[i] = key.of(rows[i]);
        }
        Arrays.sort(idx, (a, b) -> Float.compare(keys[b], keys[a]));
        int[] out = new int[rows.length];
        for (int i = 0; i < rows.length; i++) {
            out[i] = idx[i];
        }
        return out;
    }

    // ---- Entidades y bloques con datos: cuánto ha subido cada ficha desde la vez anterior
    private void entities(Snapshot out, boolean gap) {
        long frames = FrameTimer.frames;
        long ticks = FrameTimer.ticks;
        long clientTicks = FrameTimer.clientTicks;
        long dFrames = frames - prevFrames;
        long dTicks = ticks - prevTicks;
        long dClient = clientTicks - prevClientTicks;
        prevFrames = frames;
        prevTicks = ticks;
        prevClientTicks = clientTicks;
        boolean server = Monitor.serverThread != null;
        List<TypeRow> entities = new ArrayList<>();
        List<TypeRow> blocks = new ArrayList<>();
        Map<String, float[]> byNamespace = new HashMap<>();
        float rendered = 0;
        int types = 0;
        for (EntityStats.TypeStat st : EntityStats.STATS.values()) {
            long rNs = st.renderNs;
            long rCalls = st.renderCalls;
            long tNs = st.tickNs;
            long tCalls = st.tickCalls;
            long cNs = st.clientTickNs;
            long cCalls = st.clientTickCalls;
            if (!gap && dFrames > 0 && dFrames < 100_000) {
                ema(st, rNs - st.prevRenderNs, rCalls - st.prevRenderCalls, dFrames, 0);
            }
            if (!gap && dTicks > 0 && dTicks < 10_000) {
                ema(st, tNs - st.prevTickNs, tCalls - st.prevTickCalls, dTicks, 1);
            }
            if (!gap && dClient > 0 && dClient < 10_000) {
                ema(st, cNs - st.prevClientTickNs, cCalls - st.prevClientTickCalls, dClient, 2);
            }
            st.prevRenderNs = rNs;
            st.prevRenderCalls = rCalls;
            st.prevTickNs = tNs;
            st.prevTickCalls = tCalls;
            st.prevClientTickNs = cNs;
            st.prevClientTickCalls = cCalls;
            boolean useClient = !server;
            float tickMs = useClient ? st.clientTickMsPerTick : st.tickMsPerTick;
            float tickCount = useClient ? st.clientTickPerTick : st.tickPerTick;
            if (st.renderMsPerFrame < 0.0005f && tickMs < 0.0005f && st.renderPerFrame < 0.05f && tickCount < 0.05f) {
                continue;
            }
            types++;
            TypeRow row = new TypeRow();
            row.type = st.type;
            row.id = st.id;
            row.namespace = st.namespace;
            int modIndex = ModResolver.byModId(st.namespace);
            row.modName = modIndex >= 0 ? ModResolver.name(modIndex) : st.namespace;
            row.block = st.block;
            row.renderCount = st.renderPerFrame;
            row.tickCount = tickCount;
            row.renderMs = st.renderMsPerFrame;
            row.tickMs = tickMs;
            row.clientTick = useClient;
            (st.block ? blocks : entities).add(row);
            if (!st.block) {
                rendered += st.renderPerFrame;
            }
            float[] sum = byNamespace.computeIfAbsent(st.namespace, k -> new float[3]);
            sum[0] += row.renderMs;
            sum[1] += row.tickMs;
            sum[2] += Math.max(row.renderCount, row.tickCount);
        }
        entities.sort((a, b) -> Float.compare(b.renderMs + b.tickMs, a.renderMs + a.tickMs));
        blocks.sort((a, b) -> Float.compare(b.renderMs + b.tickMs, a.renderMs + a.tickMs));
        out.entities = entities.subList(0, Math.min(40, entities.size())).toArray(new TypeRow[0]);
        out.blockEntities = blocks.subList(0, Math.min(40, blocks.size())).toArray(new TypeRow[0]);
        out.entityTypes = types;
        out.entitiesRendered = rendered;
        List<Snapshot.NamespaceRow> ns = new ArrayList<>();
        for (Map.Entry<String, float[]> e : byNamespace.entrySet()) {
            int modIndex = ModResolver.byModId(e.getKey());
            ns.add(new Snapshot.NamespaceRow(e.getKey(), modIndex >= 0 ? ModResolver.name(modIndex) : e.getKey(), e.getValue()[0],
                    e.getValue()[1], e.getValue()[2]));
        }
        ns.sort((a, b) -> Float.compare(b.renderMs() + b.tickMs(), a.renderMs() + a.tickMs()));
        out.entityMods = ns.toArray(new Snapshot.NamespaceRow[0]);
    }

    // Media suavizada (EMA): cada vez se acerca un 30 % al valor nuevo; así los números no bailan
    private static void ema(EntityStats.TypeStat st, long ns, long calls, long per, int which) {
        float ms = Math.max(0, ns) / 1_000_000.0f / per;
        float count = Math.max(0, calls) / (float) per;
        float a = 0.3f;
        switch (which) {
            case 0 -> {
                st.renderMsPerFrame += (ms - st.renderMsPerFrame) * a;
                st.renderPerFrame += (count - st.renderPerFrame) * a;
            }
            case 1 -> {
                st.tickMsPerTick += (ms - st.tickMsPerTick) * a;
                st.tickPerTick += (count - st.tickPerTick) * a;
            }
            default -> {
                st.clientTickMsPerTick += (ms - st.clientTickMsPerTick) * a;
                st.clientTickPerTick += (count - st.clientTickPerTick) * a;
            }
        }
    }

    // ---- Memoria y recolector de basura
    private void memory(Snapshot out, long now) {
        out.heapUsed = GcWatcher.heapUsed;
        out.heapMax = GcWatcher.heapMax;
        out.heapCommitted = GcWatcher.heapCommitted;
        out.sysTotal = GcWatcher.sysTotal;
        out.sysFreeMin = GcWatcher.sysFree;
        out.sysFreeAvg = GcWatcher.sysFree;
        out.processMax = GcWatcher.processMem;
        out.outsideJavaMax = GcWatcher.processMem > GcWatcher.heapCommitted && GcWatcher.heapCommitted > 0
                ? GcWatcher.processMem - GcWatcher.heapCommitted : -1;
        out.liveMin = GcWatcher.afterGc;
        out.allocMBs = ThreadCpu.allocMBs;
        int n = (int) Math.min(GcWatcher.heapWritten, GcWatcher.HEAP_CAP);
        float[] history = new float[n];
        for (int k = 0; k < n; k++) {
            long index = GcWatcher.heapWritten - n + k;
            history[k] = GcWatcher.HEAP_MB[(int) (index % GcWatcher.HEAP_CAP)];
        }
        out.heapHistory = history;
        GcWatcher.Pause[] pauses = GcWatcher.since(now - S60);
        Snapshot.GcRow[] rows = new Snapshot.GcRow[pauses.length];
        int count = 0;
        float total = 0;
        float max = 0;
        for (int i = 0; i < pauses.length; i++) {
            GcWatcher.Pause p = pauses[i];
            rows[i] = new Snapshot.GcRow(p.wallMs(), p.ms(), p.name(), p.cause(), p.pause());
            if (p.pause()) {
                count++;
                total += p.ms();
                max = Math.max(max, p.ms());
            }
        }
        out.gc = rows;
        out.gcCount60 = count;
        out.gcMs60 = total;
        out.gcMax60 = max;
    }

    private void threads(Snapshot out) {
        out.processCpu = ThreadCpu.processCpuPct;
        out.cores = ThreadCpu.CORES;
        out.javaInternalPct = ThreadCpu.javaInternalPct;
        ThreadCpu.Group[] groups = ThreadCpu.groups;
        int n = Math.min(groups.length, 24);
        Snapshot.ThreadRow[] rows = new Snapshot.ThreadRow[n];
        for (int i = 0; i < n; i++) {
            ThreadCpu.Group g = groups[i];
            String modName = g.mod() == -2 ? "Java" : g.mod() >= 0 ? ModResolver.name(g.mod()) : "";
            rows[i] = new Snapshot.ThreadRow(g.label(), modName, g.threads(), g.cpuPct(), g.allocMBs());
        }
        out.threads = rows;
    }

    // ---- Servidor integrado: cuánto tarda cada tick (MSPT: milisegundos por tick; lo sano es menos de 50)
    private void server(Snapshot out, long now) {
        out.server = Monitor.serverThread != null;
        if (!out.server) {
            estimateTps(out, now);
            return;
        }
        long t = FrameTimer.ticks;
        int n = 0;
        double sum = 0;
        float max = 0;
        long first = 0;
        long last = 0;
        int[] perSecond = new int[10];
        // (desde la última pausa como mucho: en pausa el servidor no hace ticks y no es que vaya lento)
        long since = Math.max(now - S10, Monitor.lastPausedNs);
        for (long k = t - 1; k >= 0 && k > t - FrameTimer.TICK_CAP + 8; k--) {
            int i = (int) (k & (FrameTimer.TICK_CAP - 1));
            long age = now - FrameTimer.TICK_END[i];
            if (FrameTimer.TICK_END[i] < since) {
                break;
            }
            sum += FrameTimer.TICK_MS[i];
            max = Math.max(max, FrameTimer.TICK_MS[i]);
            if (n == 0) {
                last = FrameTimer.TICK_END[i];
            }
            first = FrameTimer.TICK_END[i];
            perSecond[(int) Math.min(9, age / 1_000_000_000L)]++;
            n++;
        }
        out.msptAvg = n == 0 ? 0 : (float) (sum / n);
        out.msptMax = max;
        // TPS de verdad: cuántos ticks caben en el tiempo real que pasó entre el primero y el último (máximo 20)
        out.tps = n < 2 ? 0 : (float) Math.min(20.0, (n - 1) / ((last - first) / 1e9));
        out.tpsKnown = n >= 2;
        out.tpsEstimated = false;
        // El peor segundo y cuántos segundos fueron por debajo de 15 (sin contar el segundo que está pasando ahora)
        float min = 20.0f;
        int below = 0;
        int fullSeconds = n < 2 ? 0 : (int) Math.min(10, (now - since) / 1_000_000_000L);
        for (int sec = 1; sec < fullSeconds; sec++) {
            min = Math.min(min, perSecond[sec]);
            if (perSecond[sec] < 15) {
                below++;
            }
        }
        out.tpsMin = n >= 2 ? Math.min(min, 20.0f) : 0;
        out.tpsBelow15S = below;
        int spikes = 0;
        out.tpsPaused = Monitor.gamePaused;
        for (Stutter st : out.stutters) {
            if (now - st.endNs() > S60) {
                break;
            }
            if (st.thread() == FrameTimer.SERVER) {
                spikes++;
            }
        }
        out.tickSpikes60 = spikes;
    }

    // Servidor ajeno (multijugador): el TPS se ESTIMA con la hora del mundo que manda el servidor (cada 20 ticks suyos), en los últimos
    // 10 s: lo que avanzó la hora del mundo / el tiempo real que pasó. También el peor rato (entre dos avisos) y cuánto fue por debajo de 15
    static void estimateTps(Snapshot out, long now) {
        long g = FrameTimer.gtCount;
        long newestTime = -1;
        long newestNs = 0;
        long oldestTime = -1;
        long oldestNs = 0;
        long laterTime = -1;
        long laterNs = 0;
        float min = 20.0f;
        double below = 0;
        for (long k = g - 1; k >= 0 && k > g - FrameTimer.GT_CAP + 8; k--) {
            int i = (int) (k & (FrameTimer.GT_CAP - 1));
            long time = FrameTimer.GT_TIME[i];
            long ns = FrameTimer.GT_NS[i];
            if (now - ns > S10) {
                break;
            }
            if (newestTime < 0) {
                newestTime = time;
                newestNs = ns;
            }
            if (laterTime >= 0 && laterNs - ns > 500_000_000L) {
                double seconds = (laterNs - ns) / 1e9;
                float tps = (float) Math.max(0.0, Math.min(20.0, (laterTime - time) / seconds));
                min = Math.min(min, tps);
                if (tps < 15.0f) {
                    below += seconds;
                }
            }
            laterTime = time;
            laterNs = ns;
            oldestTime = time;
            oldestNs = ns;
        }
        double seconds = (newestNs - oldestNs) / 1e9;
        if (newestTime < 0 || seconds < 3.0) {
            return;
        }
        out.tps = (float) Math.max(0.0, Math.min(20.0, (newestTime - oldestTime) / seconds));
        out.tpsMin = Math.min(min, out.tps);
        out.tpsBelow15S = (int) Math.round(below);
        out.tpsKnown = true;
        out.tpsEstimated = true;
    }

    private void gpu(Snapshot out) {
        out.gpuOk = GpuTimer.gpuWorking;
        out.gpuStatus = GpuTimer.gpuStatus;
        out.gpuFrameMs = GpuTimer.gpuFrameMs;
        out.cpuFrameMs = GpuTimer.cpuFrameMs;
        out.cpuTickMs = GpuTimer.cpuTickMs;
        out.gpuPhase = GpuTimer.GPU_MS.clone();
        out.cpuPhase = GpuTimer.CPU_MS.clone();
        out.postGpu = GpuTimer.POST_GPU_MS.clone();
        out.postCpu = GpuTimer.POST_CPU_MS.clone();
        out.postSeen = GpuTimer.postSeenMask;
        out.postSync = GpuTimer.syncDiagnostic;
    }

    // ---- Memoria por mod (JFR): bytes nuevos desde la vez anterior, en MB por segundo
    private void alloc(Snapshot out, long now, float dt) {
        out.jfrStatus = AllocTracker.status;
        out.jfrError = AllocTracker.error;
        boolean on = "on".equals(AllocTracker.status);
        int count = ModResolver.count();
        if (on && allocPrevNs != 0) {
            float seconds = (now - allocPrevNs) / 1e9f;
            if (seconds > 0.05f) {
                for (int m = 0; m < count; m++) {
                    long b = AllocTracker.BYTES[m];
                    float rate = Math.max(0, b - allocPrev[m]) / 1048576.0f / seconds;
                    allocRate[m] += (rate - allocRate[m]) * 0.25f;
                    allocPrev[m] = b;
                }
            }
        } else if (!on) {
            Arrays.fill(allocRate, 0.0f);
        }
        if (on) {
            if (allocPrevNs == 0) {
                for (int m = 0; m < count; m++) {
                    allocPrev[m] = AllocTracker.BYTES[m];
                }
            }
            allocPrevNs = now;
        } else {
            allocPrevNs = 0;
        }
        List<Snapshot.AllocRow> rows = new ArrayList<>();
        for (int m = 0; m < count; m++) {
            if (allocRate[m] >= 0.05f) {
                rows.add(new Snapshot.AllocRow(m, ModResolver.name(m), allocRate[m]));
            }
        }
        rows.sort((a, b) -> Float.compare(b.mbs(), a.mbs()));
        out.alloc = rows.subList(0, Math.min(20, rows.size())).toArray(new Snapshot.AllocRow[0]);
    }

    // ---- El veredicto: lo que más frena el juego AHORA (últimos 10 s)
    private void verdict(Snapshot out, long now) {
        if (out.fps <= 0) {
            out.verdict = Verdict.WAITING;
            return;
        }
        int recent = 0;
        int recentGc = 0;
        int[] culpritCount = new int[ModResolver.MAX];
        int bestCulprit = -1;
        float gcMs = 0;
        for (Stutter st : out.stutters) {
            if (now - st.endNs() > S10) {
                break;
            }
            recent++;
            if (st.cause() == Stutter.CAUSE_GC) {
                recentGc++;
                gcMs += st.gcMs();
            }
            int c = st.culprit();
            if (c >= 0 && ++culpritCount[c] > (bestCulprit < 0 ? 0 : culpritCount[bestCulprit])) {
                bestCulprit = c;
            }
        }
        // El mundo va MUY lento (menos de 15 TPS): eso es lo más importante (y sus ticks lentos no son "tirones" del dibujo)
        if (out.tpsKnown && !out.tpsPaused && out.tps < 15.0f) {
            out.verdict = Verdict.SERVER;
            out.verdictValue = out.tps;
            out.verdictMod = topServerMods(out);
            return;
        }
        if (recent >= 2 && recentGc * 2 >= recent) {
            out.verdict = Verdict.MEMORY;
            out.verdictValue = gcMs;
            out.verdictMod = topAlloc(out);
            return;
        }
        if (recent >= 2 && bestCulprit >= 0) {
            out.verdict = Verdict.STUTTERS;
            out.verdictMod = ModResolver.name(bestCulprit);
            out.verdictValue = recent;
            return;
        }
        // El servidor (la simulación del mundo) va lento: ticks de más de 45 ms o menos de 18 TPS
        if ((out.server && out.msptAvg > 45.0f) || (out.tpsKnown && out.tps < 18.0f)) {
            out.verdict = Verdict.SERVER;
            out.verdictValue = out.tps;
            out.verdictMod = SnapshotBuilder.topServerMods(out);
            return;
        }
        boolean gpuBound = out.waitPct10 >= 35.0f || (out.gpuOk && out.gpuFrameMs >= out.avgMs * 0.85f);
        if ((out.fpsLimit < 260 && out.fps >= out.fpsLimit * 0.9f) || (Monitor.vsync && out.waitPct10 >= 35.0f)) {
            out.verdict = Verdict.LIMIT;
            out.verdictValue = out.fpsLimit < 260 ? out.fpsLimit : out.fps;
            return;
        }
        if (gpuBound) {
            out.verdict = Verdict.GPU;
            out.verdictValue = out.gpuOk ? out.gpuFrameMs : out.waitPct10;
            return;
        }
        if (out.fps >= 60.0f && out.stutters10 == 0) {
            out.verdict = Verdict.SMOOTH;
            return;
        }
        out.verdict = Verdict.CPU;
        out.verdictMod = topMod(out, true);
        out.verdictValue = out.avgMs;
    }

    // El mod que más trabaja en un hilo (sin contar Minecraft ni las esperas)
    // Los 2 mods que más trabajan en el hilo del servidor ("A, B"), para el veredicto del servidor
    static String topServerMods(Snapshot out) {
        ModRow best = null;
        ModRow second = null;
        for (ModRow row : out.mods) {
            if (row.index < ModResolver.FIRST_MOD || row.server10 < 0.5f) {
                continue;
            }
            if (best == null || row.server10 > best.server10) {
                second = best;
                best = row;
            } else if (second == null || row.server10 > second.server10) {
                second = row;
            }
        }
        if (best == null) {
            return "";
        }
        return second == null ? best.name : best.name + ", " + second.name;
    }

    private static String topMod(Snapshot out, boolean render) {
        ModRow best = null;
        for (ModRow row : out.mods) {
            if (row.index < ModResolver.FIRST_MOD) {
                continue;
            }
            float v = render ? row.render10 : row.server10;
            if (v > 1.0f && (best == null || v > (render ? best.render10 : best.server10))) {
                best = row;
            }
        }
        return best == null ? "" : best.name;
    }

    private static String topAlloc(Snapshot out) {
        return out.alloc.length > 0 && out.alloc[0].index() >= ModResolver.FIRST_MOD ? out.alloc[0].name() : "";
    }
}
