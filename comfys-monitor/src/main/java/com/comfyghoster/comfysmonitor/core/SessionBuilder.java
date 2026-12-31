package com.comfyghoster.comfysmonitor.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.comfyghoster.comfysmonitor.core.Snapshot.ModRow;
import com.comfyghoster.comfysmonitor.core.Snapshot.Stutter;
import com.comfyghoster.comfysmonitor.core.Snapshot.TypeRow;
import com.comfyghoster.comfysmonitor.core.Snapshot.Verdict;

// El resumen de una SESIÓN entera, cuando acaba. Igual que el resumen en directo, pero con los contadores de toda la sesión (no de los
// últimos 10 s). Se ejecuta una sola vez por sesión, en el hilo del muestreador
final class SessionBuilder {
    private SessionBuilder() {
    }

    // "finalBuild": false para los guardados de seguridad (cada 30 s): entonces no se toca nada de la sesión (solo se lee)
    static Snapshot build(Sampler sampler, Session s, long now, String reason, boolean complete, boolean finalBuild) {
        Snapshot out = new Snapshot();
        out.ready = true;
        out.session = true;
        out.sessionType = s.type;
        out.startMs = s.startWall;
        out.endMs = System.currentTimeMillis();
        out.durationS = (int) Math.max(0, (now - s.startNs) / 1_000_000_000L);
        out.complete = complete;
        out.endReason = reason == null ? "" : reason;
        out.gameInfo = s.gameInfo;
        out.fileBase = s.base;
        out.builtNs = now;
        out.wallMs = out.endMs;
        out.intervalMs = Monitor.intervalMs;
        out.totalSamples = s.renderTotal + s.serverTotal;
        out.samplerCostPct = sampler.costPct;
        out.modsInstalled = ModResolver.installed();
        out.fpsLimit = Monitor.fpsLimit;

        // ---- Fotogramas (con el histograma: media, mediana, 1 % bajo, el peor)
        if (s.frames > 0 && s.frameMsSum > 0) {
            out.avgMs = (float) (s.frameMsSum / s.frames);
            out.fps = (float) (1000.0 * s.frames / s.frameMsSum);
            out.medianMs = s.percentile(0.5);
            out.low1 = 1000.0f / Math.max(0.1f, s.percentile(0.99));
            out.worstMs = s.frameMax;
        }
        out.stutters10 = s.renderStutters;
        out.stutters = s.stutterList();
        out.stutterCount = s.stutterCount;
        out.worstStutter = s.worstStutter;
        out.stutterMsTotal = s.stutterMsTotal;

        mods(sampler, s, out);

        // ---- Servidor integrado
        out.server = s.ticks > 0;
        if (out.server) {
            out.msptAvg = (float) (s.tickMsSum / s.ticks);
            out.msptMax = s.tickMax;
            // (sin contar el rato en pausa)
            out.tps = Math.min(20.0f, s.ticks / Math.max(1.0f, (now - s.startNs - s.pausedNs) / 1e9f));
            out.tickSpikes60 = s.tickSpikes;
            out.tpsKnown = true;
        } else if (s.gameFirst >= 0 && s.gameLastNs - s.gameFirstNs > 3_000_000_000L) {
            // Servidor ajeno: estimado por lo que avanzó la hora del mundo
            out.tps = (float) Math.max(0.0, Math.min(20.0, (s.gameLast - s.gameFirst) / ((s.gameLastNs - s.gameFirstNs) / 1e9)));
            out.tpsKnown = true;
            out.tpsEstimated = true;
        }
        // El TPS de cada trocito: el peor y cuántos segundos fue por debajo de 15 (sin contar el último trocito, que está a medias)
        out.tpsTimeline = s.tpsTimeline(out.server, now);
        float tpsMin = out.tpsKnown ? out.tps : 0;
        int below = 0;
        for (int b = 0; b < out.tpsTimeline.length - 1; b++) {
            float v = out.tpsTimeline[b];
            if (v < 0) {
                continue;
            }
            tpsMin = Math.min(tpsMin, v);
            if (v < 15.0f) {
                below += s.tlBucketS;
            }
        }
        out.tpsMin = tpsMin;
        out.tpsBelow15S = below;
        out.waitPct10 = s.renderTotal == 0 ? 0 : s.render[ModResolver.WAIT] * 100.0f / s.renderTotal;
        out.serverIdlePct10 = s.serverTotal == 0 ? 0 : s.server[ModResolver.IDLE] * 100.0f / s.serverTotal;
        out.renderSamples10 = s.renderTotal;
        out.serverSamples10 = s.serverTotal;

        // ---- Procesador y memoria
        out.processCpu = s.cpuCount == 0 ? -1 : (float) (s.cpuSum / s.cpuCount);
        out.cores = ThreadCpu.CORES;
        out.javaInternalPct = ThreadCpu.javaInternalPct;
        out.heapUsed = GcWatcher.heapUsed;
        out.heapMax = GcWatcher.heapMax;
        out.heapCommitted = GcWatcher.heapCommitted;
        out.sysTotal = GcWatcher.sysTotal;
        out.sysFreeMin = s.sysFreeMinMb < 0 ? -1 : (long) (s.sysFreeMinMb * 1048576.0);
        out.sysFreeAvg = s.sysFreeN == 0 ? -1 : (long) (s.sysFreeSumMb / s.sysFreeN * 1048576.0);
        out.processMax = s.processMaxMb < 0 ? -1 : (long) (s.processMaxMb * 1048576.0);
        out.outsideJavaMax = s.outsideJavaMaxMb < 0 ? -1 : (long) (s.outsideJavaMaxMb * 1048576.0);
        out.liveMin = s.liveMinMb < 0 ? -1 : (long) (s.liveMinMb * 1048576.0);
        out.allocMBs = s.allocSeconds == 0 ? 0 : (float) (s.allocMbSum / s.allocSeconds);
        long[] gc = GcWatcher.totals();
        out.gcCount60 = (int) (gc[0] - s.gc0[0]);
        out.gcMs60 = (gc[1] - s.gc0[1]) / 1000.0f;
        out.gcMax60 = finalBuild ? GcWatcher.takeMax() : GcWatcher.peekMax();
        GcWatcher.Pause[] pauses = GcWatcher.since(s.startNs);
        int n = Math.min(20, pauses.length);
        out.gc = new Snapshot.GcRow[n];
        for (int i = 0; i < n; i++) {
            GcWatcher.Pause p = pauses[i];
            out.gc[i] = new Snapshot.GcRow(p.wallMs(), p.ms(), p.name(), p.cause(), p.pause());
        }

        // ---- Hilos (el último segundo: es una foto del final)
        ThreadCpu.Group[] groups = ThreadCpu.groups;
        int tn = Math.min(groups.length, 12);
        out.threads = new Snapshot.ThreadRow[tn];
        for (int i = 0; i < tn; i++) {
            ThreadCpu.Group g = groups[i];
            String modName = g.mod() == -2 ? "Java" : g.mod() >= 0 ? ModResolver.name(g.mod()) : "";
            out.threads[i] = new Snapshot.ThreadRow(g.label(), modName, g.threads(), g.cpuPct(), g.allocMBs());
        }

        // ---- Gráfica por fases: media de la sesión (lo que han subido las sumas entre el principio y el final)
        long gpuFrames = GpuTimer.gpuFrames - s.gpuFrames0;
        long cpuFrames = GpuTimer.cpuFrames - s.cpuFrames0;
        out.gpuOk = gpuFrames > 0;
        out.gpuStatus = GpuTimer.gpuStatus;
        for (int p = 0; p < GpuTimer.PHASES; p++) {
            out.gpuPhase[p] = gpuFrames > 0 ? (float) ((GpuTimer.GPU_SUM[p] - s.gpuSum0[p]) / gpuFrames) : 0;
            out.cpuPhase[p] = cpuFrames > 0 ? (float) ((GpuTimer.CPU_SUM[p] - s.cpuSum0[p]) / cpuFrames) : 0;
        }
        out.gpuFrameMs = gpuFrames > 0 ? (float) ((GpuTimer.gpuFrameSum - s.gpuFrameSum0) / gpuFrames) : 0;
        // ---- La gráfica efecto a efecto: lo que subió cada uno en la sesión, entre los fotogramas medidos (los de menos de 0,01 ms no)
        long spanFrames = GpuSpans.frames - s.spanFrames0;
        if (spanFrames > 0) {
            java.util.List<java.util.Map.Entry<String, Double>> rows = new java.util.ArrayList<>();
            for (java.util.Map.Entry<String, Double> e : GpuSpans.totals().entrySet()) {
                double perFrame = (e.getValue() - s.spans0.getOrDefault(e.getKey(), 0.0)) / spanFrames;
                if (perFrame >= 0.01) {
                    rows.add(java.util.Map.entry(e.getKey(), perFrame));
                }
            }
            rows.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
            out.spanNames = new String[rows.size()];
            out.spanMs = new float[rows.size()];
            for (int i = 0; i < rows.size(); i++) {
                out.spanNames[i] = rows.get(i).getKey();
                out.spanMs[i] = rows.get(i).getValue().floatValue();
            }
            out.spanZone = new int[rows.size()];
            for (int i = 0; i < rows.size(); i++) {
                out.spanZone[i] = GpuSpans.zoneOf(out.spanNames[i]);
            }
        }
        // ---- El desglose de "Mano y post-proceso" (mismos fotogramas que las fases: la suma de los trozos es la fase) y quién parchea
        // cada trozo (se leen los parches una vez por partida; aquí estamos en el hilo del muestreador, no en el de dibujo)
        for (int i = 0; i < GpuTimer.POST_SUBS; i++) {
            out.postGpu[i] = gpuFrames > 0 ? (float) ((GpuTimer.POST_GPU_SUM[i] - s.postGpuSum0[i]) / gpuFrames) : 0;
            out.postCpu[i] = cpuFrames > 0 ? (float) ((GpuTimer.POST_CPU_SUM[i] - s.postCpuSum0[i]) / cpuFrames) : 0;
        }
        out.postSeen = GpuTimer.postSeenMask;
        out.postSync = GpuTimer.syncDiagnostic;
        out.postSyncWaitMs = cpuFrames > 0 ? (float) ((GpuTimer.syncWaitSum - s.syncWait0) / cpuFrames) : 0;
        try {
            MixinOverlap.scan();
        } catch (Throwable ignored) {
            // (sin la lista de parches, el desglose sale igual)
        }
        out.postMods = MixinOverlap.POST_SITES.clone();
        out.postUnsorted = MixinOverlap.POST_UNSORTED;
        out.cpuFrameMs = cpuFrames > 0 ? (float) ((GpuTimer.cpuFrameSum - s.cpuFrameSum0) / cpuFrames) : 0;
        out.cpuTickMs = cpuFrames > 0 ? (float) ((GpuTimer.tickSum - s.tickSum0) / cpuFrames) : 0;

        entities(s, out);
        alloc(s, out);

        // ---- Línea de tiempo
        out.timelineBucketS = s.tlBucketS;
        out.timeline = java.util.Arrays.copyOf(s.tlMs, s.tlCount);
        out.timelineStutter = java.util.Arrays.copyOf(s.tlStutter, s.tlCount);
        out.heapTimeline = java.util.Arrays.copyOf(s.tlHeap, s.tlCount);
        out.freeTimeline = java.util.Arrays.copyOf(s.tlFree, s.tlCount);
        out.heapHistory = out.heapTimeline;

        verdict(s, out);
        out.culprit = out.culprits.length > 0 ? out.culprits[0].name : "";
        Severity.apply(out);
        return out;
    }

    // ---- Mods: % de las fotos de toda la sesión (va en los campos "10 s" y "60 s" a la vez) y sus 5 métodos que más salen
    private static void mods(Sampler sampler, Session s, Snapshot out) {
        int count = ModResolver.count();
        int[] topId = new int[count * 5];
        int[] topCount = new int[count * 5];
        java.util.Arrays.fill(topId, -1);
        int methods = Math.min(sampler.methodCount, Sampler.MAX_METHODS);
        for (int id = 0; id < methods; id++) {
            int c = s.methods[id];
            if (c == 0) {
                continue;
            }
            int base = sampler.methodMod[id] * 5;
            if (base < 0 || base + 5 > topId.length) {
                continue;
            }
            for (int slot = 0; slot < 5; slot++) {
                if (c > topCount[base + slot]) {
                    for (int move = 4; move > slot; move--) {
                        topCount[base + move] = topCount[base + move - 1];
                        topId[base + move] = topId[base + move - 1];
                    }
                    topCount[base + slot] = c;
                    topId[base + slot] = id;
                    break;
                }
            }
        }
        float stutterTotal = s.stutterMsTotal;
        List<ModRow> rows = new ArrayList<>();
        int active = 0;
        for (int m = 0; m < count; m++) {
            int samples = s.render[m] + s.server[m];
            if (samples == 0 && s.stutterAny[m] == 0) {
                continue;
            }
            ModRow row = new ModRow();
            row.index = m;
            row.name = ModResolver.name(m);
            row.id = ModResolver.id(m);
            row.kind = ModResolver.kind(m);
            row.parent = ModResolver.parent(m);
            row.render10 = s.renderTotal == 0 ? 0 : s.render[m] * 100.0f / s.renderTotal;
            row.render60 = row.render10;
            row.server10 = s.serverTotal == 0 ? 0 : s.server[m] * 100.0f / s.serverTotal;
            row.server60 = row.server10;
            row.stutterTop = s.stutterTop[m];
            row.stutterAny = s.stutterAny[m];
            row.stutterMs = s.stutterMs[m];
            row.samples60 = samples;
            float cpu = row.render10 + 0.5f * row.server10;
            row.score = stutterTotal > 0 ? 0.4f * cpu + 0.6f * (row.stutterMs * 100.0f / stutterTotal) : cpu;
            List<Snapshot.MethodRow> list = new ArrayList<>(5);
            for (int slot = 0; slot < 5; slot++) {
                int id = topId[m * 5 + slot];
                if (id < 0) {
                    break;
                }
                list.add(new Snapshot.MethodRow(sampler.methodName[id], samples == 0 ? 0 : topCount[m * 5 + slot] * 100.0f / samples,
                        topCount[m * 5 + slot]));
            }
            row.methods = list.toArray(new Snapshot.MethodRow[0]);
            rows.add(row);
            if (m >= ModResolver.FIRST_MOD && samples > 0) {
                active++;
            }
        }
        out.modsActive = active;
        ModRow[] array = rows.toArray(new ModRow[0]);
        out.mods = array;
        out.sortScore = SnapshotBuilder.order(array, r -> r.score);
        out.sortRender = SnapshotBuilder.order(array, r -> r.render10);
        out.sortServer = SnapshotBuilder.order(array, r -> r.server10);
        out.sortStutter = SnapshotBuilder.order(array, r -> r.stutterMs + r.stutterTop * 0.001f);
        out.sortAlloc = SnapshotBuilder.order(array, r -> r.allocMBs);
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

    // ---- Entidades: lo que han subido las fichas desde el principio de la sesión, por fotograma y por tick
    private static void entities(Session s, Snapshot out) {
        long dFrames = Math.max(1, FrameTimer.frames - s.frames0);
        long dTicks = Math.max(1, FrameTimer.ticks - s.ticks0);
        long dClient = Math.max(1, FrameTimer.clientTicks - s.clientTicks0);
        boolean server = s.ticks > 0;
        List<TypeRow> entities = new ArrayList<>();
        List<TypeRow> blocks = new ArrayList<>();
        Map<String, float[]> byNamespace = new HashMap<>();
        float rendered = 0;
        int types = 0;
        for (EntityStats.TypeStat st : EntityStats.STATS.values()) {
            long[] b = s.entity0.getOrDefault(st, new long[6]);
            float renderMs = Math.max(0, st.renderNs - b[0]) / 1_000_000.0f / dFrames;
            float renderCount = Math.max(0, st.renderCalls - b[1]) / (float) dFrames;
            float tickMs = server ? Math.max(0, st.tickNs - b[2]) / 1_000_000.0f / dTicks : Math.max(0, st.clientTickNs - b[4]) / 1_000_000.0f / dClient;
            float tickCount = server ? Math.max(0, st.tickCalls - b[3]) / (float) dTicks : Math.max(0, st.clientTickCalls - b[5]) / (float) dClient;
            if (renderMs < 0.0005f && tickMs < 0.0005f && renderCount < 0.05f && tickCount < 0.05f) {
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
            row.renderCount = renderCount;
            row.tickCount = tickCount;
            row.renderMs = renderMs;
            row.tickMs = tickMs;
            row.clientTick = !server;
            (st.block ? blocks : entities).add(row);
            if (!st.block) {
                rendered += renderCount;
            }
            float[] sum = byNamespace.computeIfAbsent(st.namespace, k -> new float[3]);
            sum[0] += renderMs;
            sum[1] += tickMs;
            sum[2] += Math.max(renderCount, tickCount);
        }
        entities.sort((a, c) -> Float.compare(c.renderMs + c.tickMs, a.renderMs + a.tickMs));
        blocks.sort((a, c) -> Float.compare(c.renderMs + c.tickMs, a.renderMs + a.tickMs));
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
        ns.sort((a, c) -> Float.compare(c.renderMs() + c.tickMs(), a.renderMs() + a.tickMs()));
        out.entityMods = ns.toArray(new Snapshot.NamespaceRow[0]);
    }

    // ---- Basura por mod (JFR), media de la sesión
    private static void alloc(Session s, Snapshot out) {
        out.jfrStatus = AllocTracker.status;
        out.jfrError = AllocTracker.error;
        if (!"on".equals(AllocTracker.status) || out.durationS <= 0) {
            return;
        }
        List<Snapshot.AllocRow> rows = new ArrayList<>();
        int count = ModResolver.count();
        for (int m = 0; m < count; m++) {
            float mbs = Math.max(0, AllocTracker.BYTES[m] - s.alloc0[m]) / 1048576.0f / out.durationS;
            if (mbs >= 0.05f) {
                rows.add(new Snapshot.AllocRow(m, ModResolver.name(m), mbs));
            }
        }
        rows.sort((a, b) -> Float.compare(b.mbs(), a.mbs()));
        out.alloc = rows.subList(0, Math.min(20, rows.size())).toArray(new Snapshot.AllocRow[0]);
        for (ModRow row : out.mods) {
            for (Snapshot.AllocRow a : out.alloc) {
                if (a.index() == row.index) {
                    row.allocMBs = a.mbs();
                }
            }
        }
    }

    // ---- Veredicto de la sesión entera
    private static void verdict(Session s, Snapshot out) {
        if (out.fps <= 0) {
            out.verdict = Verdict.WAITING;
            return;
        }
        float minutes = Math.max(0.1f, out.durationS / 60.0f);
        float perMin = s.stutterCount / minutes;
        int gcStutters = 0;
        for (Stutter st : out.stutters) {
            if (st.cause() == Stutter.CAUSE_GC) {
                gcStutters++;
            }
        }
        // El mundo fue MUY lento (menos de 15 TPS de media, o la mitad del tiempo por debajo de 15): eso es lo más importante
        if (out.tpsKnown && (out.tps < 15.0f || out.tpsBelow15S * 2 >= Math.max(1, out.durationS))) {
            out.verdict = Verdict.SERVER;
            out.verdictValue = out.tps;
            out.verdictMod = SnapshotBuilder.topServerMods(out);
            return;
        }
        if (perMin >= 1.0f && out.stutters.length > 0 && gcStutters * 2 >= out.stutters.length) {
            out.verdict = Verdict.MEMORY;
            out.verdictValue = out.gcMs60;
            out.verdictMod = out.alloc.length > 0 && out.alloc[0].index() >= ModResolver.FIRST_MOD ? out.alloc[0].name() : "";
            return;
        }
        if (perMin >= 1.0f) {
            int best = -1;
            for (int m = 0; m < ModResolver.count(); m++) {
                if (s.stutterTop[m] > 0 && (best < 0 || s.stutterTop[m] > s.stutterTop[best])) {
                    best = m;
                }
            }
            if (best >= 0) {
                out.verdict = Verdict.STUTTERS;
                out.verdictMod = ModResolver.name(best);
                out.verdictValue = s.stutterCount;
                return;
            }
        }
        // El servidor (la simulación del mundo) va lento: ticks de más de 45 ms o menos de 18 TPS
        if ((out.server && out.msptAvg > 45.0f) || (out.tpsKnown && out.tps < 18.0f)) {
            out.verdict = Verdict.SERVER;
            out.verdictValue = out.tps;
            out.verdictMod = SnapshotBuilder.topServerMods(out);
            return;
        }
        if (out.fpsLimit < 260 && out.fps >= out.fpsLimit * 0.9f) {
            out.verdict = Verdict.LIMIT;
            out.verdictValue = out.fpsLimit;
            return;
        }
        if (out.waitPct10 >= 35.0f || (out.gpuOk && out.gpuFrameMs >= out.avgMs * 0.85f)) {
            out.verdict = Verdict.GPU;
            out.verdictValue = out.gpuFrameMs;
            return;
        }
        if (out.fps >= 60.0f) {
            out.verdict = Verdict.SMOOTH;
            return;
        }
        out.verdict = Verdict.CPU;
        out.verdictMod = topMod(out, true);
        out.verdictValue = out.avgMs;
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
}
