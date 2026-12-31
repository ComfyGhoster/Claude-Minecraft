package com.comfyghoster.comfysmonitor.core;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import com.comfyghoster.comfysmonitor.core.Snapshot.ModRow;
import com.comfyghoster.comfysmonitor.core.Snapshot.Stutter;
import com.comfyghoster.comfysmonitor.core.Snapshot.TypeRow;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonWriter;

// El archivo .json de cada sesión: lo mismo que el informe, pero en un formato que el programa lee muy deprisa (JSON: texto con
// {llaves}, [listas] y "nombre": valor). Sirve para que el histórico liste y abra las sesiones sin volver a medir nada.
// Para que ocupen poco (habrá MUCHOS): las listas van recortadas (los 40 mods principales, los 50 últimos tirones...) y los números
// redondeados. En "meta" y "summary" está lo que necesita la lista del histórico (se lee solo eso)
public final class SessionJson {
    public static final int VERSION = 1;

    // Lo que la lista del histórico necesita de cada sesión
    public record Summary(String base, File json, File txt, long startMs, long endMs, int durationS, byte type, boolean complete,
            String reason, float fps, float low1, int stutters, float worstStutter, float stuttersPerMin, float gcMs, float gcMax,
            String culprit, int severity, long sizeBytes, boolean interrupted, String crashFile, float tps, boolean tpsKnown) {
    }

    private SessionJson() {
    }

    private static double r1(double v) {
        return Double.isFinite(v) ? Math.round(v * 10.0) / 10.0 : 0;
    }

    private static double r2(double v) {
        return Double.isFinite(v) ? Math.round(v * 100.0) / 100.0 : 0;
    }

    // ---- Escribir
    static String write(Snapshot s) throws IOException {
        StringWriter text = new StringWriter(16_384);
        JsonWriter w = new JsonWriter(text);
        w.beginObject();
        w.name("v").value(VERSION);
        w.name("meta").beginObject();
        w.name("type").value(s.sessionType == Session.LIVE ? "live" : "auto");
        w.name("complete").value(s.complete);
        w.name("reason").value(s.endReason);
        w.name("start").value(s.startMs);
        w.name("end").value(s.endMs);
        w.name("dur").value(s.durationS);
        w.name("base").value(s.fileBase);
        w.name("severity").value(s.severity);
        // La lista de mods (id y versión) de esta sesión: para "Comparar" dos sesiones y ver qué mods cambiaron
        w.name("modlist").beginArray();
        for (String entry : s.modList != null ? s.modList : currentModList()) {
            w.value(entry);
        }
        w.endArray();
        w.name("interrupted").value(s.interrupted);
        if (s.crashFile != null) {
            w.name("crashFile").value(s.crashFile);
            w.name("crashPath").value(s.crashPath);
            w.name("crashDesc").value(s.crashDesc);
            w.name("crashLines").value(s.crashLines);
        }
        if (s.gameInfo != null) {
            w.name("game").value(s.gameInfo);
        }
        if (s.lastSeconds != null) {
            w.name("last").value(s.lastSeconds);
        }
        w.endObject();

        w.name("summary").beginObject();
        w.name("fps").value(r1(s.fps));
        w.name("low1").value(r1(s.low1));
        w.name("median").value(r2(s.medianMs));
        w.name("avgMs").value(r2(s.avgMs));
        w.name("worstFrame").value(r1(s.worstMs));
        w.name("renderStutters").value(s.stutters10);
        w.name("stutters").value(s.stutterCount);
        w.name("worstStutter").value(r1(s.worstStutter));
        w.name("spm").value(r2(s.stuttersPerMin));
        w.name("stutterMs").value(r1(s.stutterMsTotal));
        w.name("gcCount").value(s.gcCount60);
        w.name("gcMs").value(r1(s.gcMs60));
        w.name("gcMax").value(r1(s.gcMax60));
        w.name("gcMsMin").value(r1(s.gcMsPerMin));
        w.name("verdict").value(s.verdict.name());
        w.name("verdictMod").value(s.verdictMod);
        w.name("verdictValue").value(r2(s.verdictValue));
        w.name("culprit").value(s.culprit);
        w.name("cpu").value(r1(s.processCpu));
        w.name("cores").value(s.cores);
        w.name("javaInternal").value(r1(s.javaInternalPct));
        w.name("heapUsed").value(s.heapUsed / 1048576);
        w.name("heapMax").value(s.heapMax / 1048576);
        w.name("heapCommitted").value(s.heapCommitted / 1048576);
        if (s.sysTotal > 0) {
            w.name("sysTotal").value(s.sysTotal / 1048576);
            w.name("sysFreeMin").value(s.sysFreeMin / 1048576);
            w.name("sysFreeAvg").value(s.sysFreeAvg / 1048576);
        }
        if (s.processMax > 0) {
            w.name("processMax").value(s.processMax / 1048576);
            w.name("outsideJavaMax").value(s.outsideJavaMax / 1048576);
        }
        if (s.liveMin > 0) {
            w.name("liveMin").value(s.liveMin / 1048576);
        }
        w.name("alloc").value(r1(s.allocMBs));
        w.name("server").value(s.server);
        w.name("mspt").value(r2(s.msptAvg));
        w.name("msptMax").value(r1(s.msptMax));
        w.name("tps").value(r1(s.tps));
        w.name("tickSpikes").value(s.tickSpikes60);
        w.name("waitPct").value(r1(s.waitPct10));
        w.name("idlePct").value(r1(s.serverIdlePct10));
        w.name("gpuOk").value(s.gpuOk);
        w.name("gpuStatus").value(s.gpuStatus);
        w.name("gpuMs").value(r2(s.gpuFrameMs));
        w.name("cpuMs").value(r2(s.cpuFrameMs));
        w.name("tickMs").value(r2(s.cpuTickMs));
        w.name("modsActive").value(s.modsActive);
        w.name("modsInstalled").value(s.modsInstalled);
        w.name("samples").value(s.totalSamples);
        w.name("cost").value(r2(s.samplerCostPct));
        w.name("intervalMs").value(s.intervalMs);
        w.name("fpsLimit").value(s.fpsLimit);
        w.name("entityTypes").value(s.entityTypes);
        w.name("entitiesRendered").value(r1(s.entitiesRendered));
        w.name("jfr").value(s.jfrStatus);
        w.name("tpsKnown").value(s.tpsKnown);
        w.name("tpsEst").value(s.tpsEstimated);
        w.name("tpsMin").value(r1(s.tpsMin));
        w.name("tpsBelow15").value(s.tpsBelow15S);
        w.endObject();

        w.name("gpu").beginArray();
        for (float v : s.gpuPhase) {
            w.value(r2(v));
        }
        w.endArray();
        w.name("cpu").beginArray();
        for (float v : s.cpuPhase) {
            w.value(r2(v));
        }
        w.endArray();
        // La gráfica efecto a efecto (ver GpuSpans)
        w.name("gpuSpans").beginArray();
        for (int i = 0; i < s.spanNames.length; i++) {
            w.beginObject().name("n").value(s.spanNames[i]).name("ms").value(r2(s.spanMs[i]));
            if (i < s.spanZone.length) {
                // (en qué fase o trozo del post-proceso se dibujó: GpuTimer.zone)
                w.name("z").value(s.spanZone[i]);
            }
            w.endObject();
        }
        w.endArray();
        // El desglose de "Mano y post-proceso" (ver GpuTimer): un objeto por trozo, con los mods que lo parchean
        w.name("gpuPost").beginObject();
        w.name("seen").value(s.postSeen);
        w.name("sync").value(s.postSync);
        w.name("syncWaitMs").value(r2(s.postSyncWaitMs));
        w.name("unsorted").value(s.postUnsorted == null ? "" : s.postUnsorted);
        w.name("parts").beginArray();
        for (int i = 0; i < GpuTimer.POST_SUBS; i++) {
            w.beginObject().name("id").value(GpuTimer.POST_SUB_IDS[i]).name("gpu").value(r2(s.postGpu[i])).name("cpu").value(r2(s.postCpu[i]))
                    .name("mods").value(s.postMods[i] == null ? "" : s.postMods[i]).endObject();
        }
        w.endArray();
        w.endObject();

        // Los 40 mods con más puntuación, con sus 3 métodos principales
        w.name("mods").beginArray();
        int shown = 0;
        for (int i : s.sortScore) {
            if (shown++ >= 40) {
                break;
            }
            ModRow m = s.mods[i];
            w.beginObject();
            w.name("n").value(m.name);
            w.name("i").value(m.id);
            w.name("k").value(m.kind);
            if (m.parent != null) {
                w.name("p").value(m.parent);
            }
            w.name("r").value(r1(m.render10));
            w.name("s").value(r1(m.server10));
            w.name("st").value(m.stutterTop);
            w.name("sa").value(m.stutterAny);
            w.name("sm").value(r1(m.stutterMs));
            w.name("a").value(r1(m.allocMBs));
            w.name("sc").value(r1(m.score));
            w.name("m").beginArray();
            for (int k = 0; k < Math.min(3, m.methods.length); k++) {
                w.beginArray().value(m.methods[k].name()).value(r1(m.methods[k].pct())).endArray();
            }
            w.endArray();
            w.endObject();
        }
        w.endArray();

        // Los 50 últimos tirones
        w.name("stutters").beginArray();
        for (Stutter st : s.stutters) {
            w.beginObject();
            w.name("t").value(st.wallMs());
            w.name("ms").value(r1(st.ms()));
            w.name("th").value(st.thread());
            w.name("c").value(st.cause());
            w.name("gc").value(r1(st.gcMs()));
            if (st.gcName() != null) {
                w.name("gn").value(st.gcName());
            }
            w.name("s").value(st.samples());
            if (st.topMethod() != null) {
                w.name("mt").value(st.topMethod());
            }
            w.name("m").beginArray();
            for (int k = 0; k < Math.min(3, st.mods().length); k++) {
                int idx = st.mods()[k];
                w.beginArray().value(idx >= 0 ? ModResolver.id(idx) : "?").value(st.name(k)).value(r1(st.pct()[k])).endArray();
            }
            w.endArray();
            w.endObject();
        }
        w.endArray();

        writeTypes(w, "entities", s.entities);
        writeTypes(w, "blocks", s.blockEntities);
        w.name("entityMods").beginArray();
        for (int i = 0; i < Math.min(10, s.entityMods.length); i++) {
            Snapshot.NamespaceRow r = s.entityMods[i];
            w.beginArray().value(r.namespace()).value(r.modName()).value(r2(r.renderMs())).value(r2(r.tickMs())).value(r1(r.count())).endArray();
        }
        w.endArray();
        w.name("gcList").beginArray();
        for (Snapshot.GcRow g : s.gc) {
            w.beginArray().value(g.wallMs()).value(r1(g.ms())).value(g.name()).value(g.cause()).value(g.pause()).endArray();
        }
        w.endArray();
        w.name("threads").beginArray();
        for (Snapshot.ThreadRow t : s.threads) {
            w.beginArray().value(t.label()).value(t.modName()).value(t.threads()).value(r1(t.cpuPct())).value(r1(t.allocMBs())).endArray();
        }
        w.endArray();
        w.name("alloc").beginArray();
        for (int i = 0; i < Math.min(15, s.alloc.length); i++) {
            Snapshot.AllocRow a = s.alloc[i];
            w.beginArray().value(ModResolver.id(a.index())).value(a.name()).value(r1(a.mbs())).endArray();
        }
        w.endArray();

        // Línea de tiempo (gráficas de la sesión guardada)
        w.name("timeline").beginObject();
        w.name("b").value(s.timelineBucketS);
        w.name("ms").beginArray();
        for (float v : s.timeline) {
            w.value(r1(v));
        }
        w.endArray();
        StringBuilder bits = new StringBuilder(s.timelineStutter.length);
        for (boolean b : s.timelineStutter) {
            bits.append(b ? '1' : '0');
        }
        w.name("st").value(bits.toString());
        w.name("heap").beginArray();
        for (float v : s.heapTimeline) {
            w.value(Math.round(v));
        }
        w.endArray();
        if (s.freeTimeline.length > 0) {
            w.name("free").beginArray();
            for (float v : s.freeTimeline) {
                w.value(Math.round(v));
            }
            w.endArray();
        }
        w.name("tps").beginArray();
        for (float v : s.tpsTimeline) {
            w.value(r1(v));
        }
        w.endArray();
        w.endObject();
        w.endObject();
        w.flush();
        return text.toString();
    }

    private static void writeTypes(JsonWriter w, String name, TypeRow[] rows) throws IOException {
        w.name(name).beginArray();
        for (int i = 0; i < Math.min(25, rows.length); i++) {
            TypeRow r = rows[i];
            w.beginObject();
            w.name("id").value(r.id);
            w.name("mod").value(r.modName);
            w.name("rc").value(r1(r.renderCount));
            w.name("tc").value(r1(r.tickCount));
            w.name("r").value(Math.round(r.renderMs * 1000.0) / 1000.0);
            w.name("t").value(Math.round(r.tickMs * 1000.0) / 1000.0);
            w.name("c").value(r.clientTick);
            w.endObject();
        }
        w.endArray();
    }

    // ---- Leer solo el resumen (para la lista del histórico)
    static Summary readSummary(File json) {
        try (Reader reader = Files.newBufferedReader(json.toPath(), StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            JsonObject meta = root.getAsJsonObject("meta");
            JsonObject sum = root.getAsJsonObject("summary");
            String base = str(meta, "base", json.getName().replace(".json", ""));
            File txt = new File(json.getParentFile(), base + ".txt");
            long size = json.length() + (txt.exists() ? txt.length() : 0);
            return new Summary(base, json, txt, lng(meta, "start"), lng(meta, "end"), (int) lng(meta, "dur"),
                    "live".equals(str(meta, "type", "auto")) ? Session.LIVE : Session.AUTO, bool(meta, "complete", true), str(meta, "reason", ""),
                    flt(sum, "fps"), flt(sum, "low1"), (int) lng(sum, "stutters"), flt(sum, "worstStutter"), flt(sum, "spm"), flt(sum, "gcMs"),
                    flt(sum, "gcMax"), str(sum, "culprit", ""), (int) lng(meta, "severity"), size, bool(meta, "interrupted", false),
                    str(meta, "crashFile", null), flt(sum, "tps"), bool(sum, "tpsKnown", false));
        } catch (Throwable t) {
            return null;
        }
    }

    // ---- Leer la sesión entera (al abrirla desde el histórico) y montarla como un resumen normal, marcado como "pasado"
    // "id@versión" de cada mod instalado ahora mismo
    static String[] currentModList() {
        try {
            var mods = net.neoforged.fml.ModList.get().getMods();
            String[] out = new String[mods.size()];
            for (int i = 0; i < out.length; i++) {
                out[i] = mods.get(i).getModId() + "@" + mods.get(i).getVersion();
            }
            return out;
        } catch (Throwable t) {
            return new String[0];
        }
    }

    public static Snapshot readFull(File json) {
        try (Reader reader = Files.newBufferedReader(json.toPath(), StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            JsonObject meta = root.getAsJsonObject("meta");
            JsonObject sum = root.getAsJsonObject("summary");
            Snapshot s = new Snapshot();
            s.ready = true;
            s.session = true;
            s.past = true;
            s.sessionType = "live".equals(str(meta, "type", "auto")) ? Session.LIVE : Session.AUTO;
            s.complete = bool(meta, "complete", true);
            s.endReason = str(meta, "reason", "");
            s.startMs = lng(meta, "start");
            s.endMs = lng(meta, "end");
            s.wallMs = s.endMs;
            s.durationS = (int) lng(meta, "dur");
            s.fileBase = str(meta, "base", "");
            s.severity = (int) lng(meta, "severity");
            s.interrupted = bool(meta, "interrupted", false);
            s.crashFile = str(meta, "crashFile", null);
            s.crashPath = str(meta, "crashPath", null);
            s.crashDesc = str(meta, "crashDesc", null);
            s.crashLines = str(meta, "crashLines", null);
            s.gameInfo = str(meta, "game", null);
            s.lastSeconds = str(meta, "last", null);
            if (meta.has("modlist") && meta.get("modlist").isJsonArray()) {
                JsonArray list = meta.getAsJsonArray("modlist");
                s.modList = new String[list.size()];
                for (int i = 0; i < list.size(); i++) {
                    s.modList[i] = list.get(i).getAsString();
                }
            }

            s.fps = flt(sum, "fps");
            s.low1 = flt(sum, "low1");
            s.medianMs = flt(sum, "median");
            s.avgMs = flt(sum, "avgMs");
            s.worstMs = flt(sum, "worstFrame");
            s.stutters10 = (int) lng(sum, "renderStutters");
            s.stutterCount = (int) lng(sum, "stutters");
            s.worstStutter = flt(sum, "worstStutter");
            s.stuttersPerMin = flt(sum, "spm");
            s.stutterMsTotal = flt(sum, "stutterMs");
            s.gcCount60 = (int) lng(sum, "gcCount");
            s.gcMs60 = flt(sum, "gcMs");
            s.gcMax60 = flt(sum, "gcMax");
            s.gcMsPerMin = flt(sum, "gcMsMin");
            try {
                s.verdict = Snapshot.Verdict.valueOf(str(sum, "verdict", "WAITING"));
            } catch (IllegalArgumentException e) {
                s.verdict = Snapshot.Verdict.WAITING;
            }
            s.verdictMod = str(sum, "verdictMod", "");
            s.verdictValue = flt(sum, "verdictValue");
            s.culprit = str(sum, "culprit", "");
            s.processCpu = flt(sum, "cpu");
            s.cores = (int) lng(sum, "cores");
            s.javaInternalPct = flt(sum, "javaInternal");
            s.heapUsed = lng(sum, "heapUsed") * 1048576L;
            s.heapMax = lng(sum, "heapMax") * 1048576L;
            s.heapCommitted = lng(sum, "heapCommitted") * 1048576L;
            if (sum != null && sum.has("sysTotal")) {
                s.sysTotal = lng(sum, "sysTotal") * 1048576L;
                s.sysFreeMin = lng(sum, "sysFreeMin") * 1048576L;
                s.sysFreeAvg = lng(sum, "sysFreeAvg") * 1048576L;
            }
            if (sum != null && sum.has("processMax")) {
                s.processMax = lng(sum, "processMax") * 1048576L;
                s.outsideJavaMax = lng(sum, "outsideJavaMax") * 1048576L;
            }
            if (sum != null && sum.has("liveMin")) {
                s.liveMin = lng(sum, "liveMin") * 1048576L;
            }
            s.allocMBs = flt(sum, "alloc");
            s.server = bool(sum, "server", false);
            s.msptAvg = flt(sum, "mspt");
            s.msptMax = flt(sum, "msptMax");
            s.tps = flt(sum, "tps");
            s.tickSpikes60 = (int) lng(sum, "tickSpikes");
            s.waitPct10 = flt(sum, "waitPct");
            s.serverIdlePct10 = flt(sum, "idlePct");
            s.gpuOk = bool(sum, "gpuOk", false);
            s.gpuStatus = str(sum, "gpuStatus", "off");
            s.gpuFrameMs = flt(sum, "gpuMs");
            s.cpuFrameMs = flt(sum, "cpuMs");
            s.cpuTickMs = flt(sum, "tickMs");
            s.modsActive = (int) lng(sum, "modsActive");
            s.modsInstalled = (int) lng(sum, "modsInstalled");
            s.totalSamples = lng(sum, "samples");
            s.samplerCostPct = flt(sum, "cost");
            s.intervalMs = (int) lng(sum, "intervalMs");
            s.fpsLimit = (int) lng(sum, "fpsLimit");
            s.entityTypes = (int) lng(sum, "entityTypes");
            s.entitiesRendered = flt(sum, "entitiesRendered");
            s.jfrStatus = str(sum, "jfr", "off");
            s.tpsKnown = bool(sum, "tpsKnown", false);
            s.tpsEstimated = bool(sum, "tpsEst", false);
            s.tpsMin = flt(sum, "tpsMin");
            s.tpsBelow15S = (int) lng(sum, "tpsBelow15");
            floats(root.getAsJsonArray("gpu"), s.gpuPhase);
            floats(root.getAsJsonArray("cpu"), s.cpuPhase);
            JsonArray spans = root.getAsJsonArray("gpuSpans");
            if (spans != null) {
                s.spanNames = new String[spans.size()];
                s.spanMs = new float[spans.size()];
                for (int i = 0; i < spans.size(); i++) {
                    JsonObject span = spans.get(i).getAsJsonObject();
                    s.spanNames[i] = span.get("n").getAsString();
                    s.spanMs[i] = span.get("ms").getAsFloat();
                }
                s.spanZone = new int[spans.size()];
                for (int i = 0; i < spans.size(); i++) {
                    JsonObject span = spans.get(i).getAsJsonObject();
                    s.spanZone[i] = span.has("z") ? span.get("z").getAsInt() : -1;
                }
            }
            // (los informes viejos no tienen el desglose: se queda vacío)
            JsonObject post = root.has("gpuPost") && root.get("gpuPost").isJsonObject() ? root.getAsJsonObject("gpuPost") : null;
            if (post != null) {
                s.postSeen = (int) lng(post, "seen");
                s.postSync = bool(post, "sync", false);
                s.postSyncWaitMs = flt(post, "syncWaitMs");
                s.postUnsorted = str(post, "unsorted", "");
                JsonArray parts = post.getAsJsonArray("parts");
                for (int i = 0; parts != null && i < parts.size(); i++) {
                    JsonObject part = parts.get(i).getAsJsonObject();
                    String id = str(part, "id", "");
                    for (int k = 0; k < GpuTimer.POST_SUBS; k++) {
                        if (GpuTimer.POST_SUB_IDS[k].equals(id)) {
                            s.postGpu[k] = flt(part, "gpu");
                            s.postCpu[k] = flt(part, "cpu");
                            s.postMods[k] = str(part, "mods", "");
                        }
                    }
                }
            }

            // Mods (con un número para cada uno: el de este juego si sigue instalado; si no, uno inventado a partir de 100000)
            List<ModRow> mods = new ArrayList<>();
            int synthetic = 100_000;
            for (JsonElement e : arr(root, "mods")) {
                JsonObject o = e.getAsJsonObject();
                ModRow m = new ModRow();
                m.name = str(o, "n", "?");
                m.id = str(o, "i", "?");
                m.kind = (byte) lng(o, "k");
                m.parent = o.has("p") ? str(o, "p", null) : null;
                int idx = resolve(m.id);
                m.index = idx >= 0 ? idx : synthetic++;
                m.render10 = flt(o, "r");
                m.render60 = m.render10;
                m.server10 = flt(o, "s");
                m.server60 = m.server10;
                m.stutterTop = (int) lng(o, "st");
                m.stutterAny = (int) lng(o, "sa");
                m.stutterMs = flt(o, "sm");
                m.allocMBs = flt(o, "a");
                m.score = flt(o, "sc");
                List<Snapshot.MethodRow> methods = new ArrayList<>();
                for (JsonElement me : arr(o, "m")) {
                    JsonArray a = me.getAsJsonArray();
                    methods.add(new Snapshot.MethodRow(a.get(0).getAsString(), a.get(1).getAsFloat(), 0));
                }
                m.methods = methods.toArray(new Snapshot.MethodRow[0]);
                mods.add(m);
            }
            s.mods = mods.toArray(new ModRow[0]);
            s.sortScore = SnapshotBuilder.order(s.mods, r -> r.score);
            s.sortRender = SnapshotBuilder.order(s.mods, r -> r.render10);
            s.sortServer = SnapshotBuilder.order(s.mods, r -> r.server10);
            s.sortStutter = SnapshotBuilder.order(s.mods, r -> r.stutterMs + r.stutterTop * 0.001f);
            s.sortAlloc = SnapshotBuilder.order(s.mods, r -> r.allocMBs);
            List<ModRow> culprits = new ArrayList<>();
            for (int i : s.sortScore) {
                ModRow row = s.mods[i];
                if (row.index == ModResolver.VANILLA || row.index == ModResolver.WAIT || row.index == ModResolver.IDLE
                        || row.index == ModResolver.OTHER || row.score < 0.05f) {
                    continue;
                }
                culprits.add(row);
                if (culprits.size() == 5) {
                    break;
                }
            }
            s.culprits = culprits.toArray(new ModRow[0]);

            // Tirones
            List<Stutter> stutters = new ArrayList<>();
            for (JsonElement e : arr(root, "stutters")) {
                JsonObject o = e.getAsJsonObject();
                JsonArray m = o.has("m") ? o.getAsJsonArray("m") : new JsonArray();
                int[] idx = new int[m.size()];
                String[] names = new String[m.size()];
                float[] pct = new float[m.size()];
                for (int k = 0; k < m.size(); k++) {
                    JsonArray a = m.get(k).getAsJsonArray();
                    idx[k] = resolve(a.get(0).getAsString());
                    names[k] = a.get(1).getAsString();
                    pct[k] = a.get(2).getAsFloat();
                }
                stutters.add(new Stutter(lng(o, "t"), 0, flt(o, "ms"), (byte) lng(o, "th"), flt(o, "gc"), o.has("gn") ? str(o, "gn", null) : null, idx,
                        pct, (int) lng(o, "s"), o.has("mt") ? str(o, "mt", null) : null, (byte) lng(o, "c"), names));
            }
            s.stutters = stutters.toArray(new Stutter[0]);

            s.entities = readTypes(root, "entities", false);
            s.blockEntities = readTypes(root, "blocks", true);
            List<Snapshot.NamespaceRow> ns = new ArrayList<>();
            for (JsonElement e : arr(root, "entityMods")) {
                JsonArray a = e.getAsJsonArray();
                ns.add(new Snapshot.NamespaceRow(a.get(0).getAsString(), a.get(1).getAsString(), a.get(2).getAsFloat(), a.get(3).getAsFloat(),
                        a.get(4).getAsFloat()));
            }
            s.entityMods = ns.toArray(new Snapshot.NamespaceRow[0]);
            List<Snapshot.GcRow> gc = new ArrayList<>();
            for (JsonElement e : arr(root, "gcList")) {
                JsonArray a = e.getAsJsonArray();
                gc.add(new Snapshot.GcRow(a.get(0).getAsLong(), a.get(1).getAsFloat(), a.get(2).getAsString(), a.get(3).getAsString(),
                        a.get(4).getAsBoolean()));
            }
            s.gc = gc.toArray(new Snapshot.GcRow[0]);
            List<Snapshot.ThreadRow> threads = new ArrayList<>();
            for (JsonElement e : arr(root, "threads")) {
                JsonArray a = e.getAsJsonArray();
                threads.add(new Snapshot.ThreadRow(a.get(0).getAsString(), a.get(1).getAsString(), a.get(2).getAsInt(), a.get(3).getAsFloat(),
                        a.get(4).getAsFloat()));
            }
            s.threads = threads.toArray(new Snapshot.ThreadRow[0]);
            List<Snapshot.AllocRow> alloc = new ArrayList<>();
            int syntheticAlloc = 200_000;
            for (JsonElement e : arr(root, "alloc")) {
                JsonArray a = e.getAsJsonArray();
                int idx = resolve(a.get(0).getAsString());
                alloc.add(new Snapshot.AllocRow(idx >= 0 ? idx : syntheticAlloc++, a.get(1).getAsString(), a.get(2).getAsFloat()));
            }
            s.alloc = alloc.toArray(new Snapshot.AllocRow[0]);

            JsonObject tl = root.getAsJsonObject("timeline");
            if (tl != null) {
                s.timelineBucketS = (int) Math.max(1, lng(tl, "b"));
                JsonArray ms = tl.getAsJsonArray("ms");
                s.timeline = new float[ms.size()];
                for (int i = 0; i < ms.size(); i++) {
                    s.timeline[i] = ms.get(i).getAsFloat();
                }
                String bits = str(tl, "st", "");
                s.timelineStutter = new boolean[s.timeline.length];
                for (int i = 0; i < Math.min(bits.length(), s.timeline.length); i++) {
                    s.timelineStutter[i] = bits.charAt(i) == '1';
                }
                JsonArray heap = tl.getAsJsonArray("heap");
                s.heapTimeline = new float[heap.size()];
                for (int i = 0; i < heap.size(); i++) {
                    s.heapTimeline[i] = heap.get(i).getAsFloat();
                }
                s.heapHistory = s.heapTimeline;
                JsonArray free = tl.getAsJsonArray("free");
                if (free != null) {
                    s.freeTimeline = new float[free.size()];
                    for (int i = 0; i < free.size(); i++) {
                        s.freeTimeline[i] = free.get(i).getAsFloat();
                    }
                }
                JsonArray tps = tl.getAsJsonArray("tps");
                if (tps != null) {
                    s.tpsTimeline = new float[tps.size()];
                    for (int i = 0; i < tps.size(); i++) {
                        s.tpsTimeline[i] = tps.get(i).getAsFloat();
                    }
                }
            }
            return s;
        } catch (Throwable t) {
            Monitor.LOG.warn("[Comfy's Monitor] No se pudo leer la sesión {}: {}", json.getName(), t.toString());
            return null;
        }
    }

    private static TypeRow[] readTypes(JsonObject root, String name, boolean block) {
        List<TypeRow> rows = new ArrayList<>();
        for (JsonElement e : arr(root, name)) {
            JsonObject o = e.getAsJsonObject();
            TypeRow r = new TypeRow();
            r.id = str(o, "id", "?");
            r.namespace = r.id.contains(":") ? r.id.substring(0, r.id.indexOf(':')) : "minecraft";
            r.modName = str(o, "mod", r.namespace);
            r.block = block;
            r.renderCount = flt(o, "rc");
            r.tickCount = flt(o, "tc");
            r.renderMs = flt(o, "r");
            r.tickMs = flt(o, "t");
            r.clientTick = bool(o, "c", false);
            // (el tipo de entidad de este juego, si existe, para enseñar su nombre traducido)
            try {
                var key = net.minecraft.resources.ResourceLocation.tryParse(r.id);
                if (!block && key != null) {
                    r.type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(key).orElse(null);
                }
            } catch (Throwable ignored) {
                // (sin nombre traducido)
            }
            rows.add(r);
        }
        return rows.toArray(new TypeRow[0]);
    }

    // El número de un mod de este juego a partir de su id (o -1 si ya no está)
    private static int resolve(String id) {
        if (id == null) {
            return -1;
        }
        return switch (id) {
            case "minecraft" -> ModResolver.VANILLA;
            case "#wait" -> ModResolver.WAIT;
            case "#idle" -> ModResolver.IDLE;
            case "#gc" -> ModResolver.GC;
            case "#other" -> ModResolver.OTHER;
            default -> ModResolver.byModId(id);
        };
    }

    // ---- Ayudas para leer sin romperse si falta algo
    private static Iterable<JsonElement> arr(JsonObject o, String name) {
        return o != null && o.has(name) && o.get(name).isJsonArray() ? o.getAsJsonArray(name) : new JsonArray();
    }

    private static void floats(JsonArray a, float[] out) {
        if (a == null) {
            return;
        }
        for (int i = 0; i < Math.min(a.size(), out.length); i++) {
            out[i] = a.get(i).getAsFloat();
        }
    }

    private static String str(JsonObject o, String name, String def) {
        return o != null && o.has(name) && !o.get(name).isJsonNull() ? o.get(name).getAsString() : def;
    }

    private static long lng(JsonObject o, String name) {
        return o != null && o.has(name) && !o.get(name).isJsonNull() ? o.get(name).getAsLong() : 0L;
    }

    private static float flt(JsonObject o, String name) {
        return o != null && o.has(name) && !o.get(name).isJsonNull() ? o.get(name).getAsFloat() : 0.0f;
    }

    private static boolean bool(JsonObject o, String name, boolean def) {
        return o != null && o.has(name) && !o.get(name).isJsonNull() ? o.get(name).getAsBoolean() : def;
    }
}
