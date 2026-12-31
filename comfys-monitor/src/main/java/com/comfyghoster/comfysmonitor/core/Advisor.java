package com.comfyghoster.comfysmonitor.core;

import java.io.File;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.ParticleStatus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforgespi.language.IModInfo;

// Los CONSEJOS: una lista de cosas concretas que se pueden hacer para que el juego vaya mejor, cada una con su gravedad (Crítico,
// Importante, Sugerencia), el porqué, los pasos y los datos que lo demuestran. Se miran:
// - la memoria (la que tiene Java, la del PC y cuántos mods hay) y los argumentos de Java (qué recolector de basura se usa)
// - los mods: los de rendimiento que faltan, los que hacen LO MISMO y las combinaciones que se llevan mal (de los JSON de "consejos")
// - los parches (mixins): las partes de Minecraft que tocan 3 mods o más
// - los ajustes del juego, SOLO si el monitor ve que importan (p. ej. la gráfica va al límite)
// - lo que ha medido el monitor: quién causa los tirones en las últimas sesiones, las partículas, el registro, el TPS...
// Todo se calcula en un hilo aparte (nunca en el de dibujo) y el panel solo lee el resultado
public final class Advisor {
    private Advisor() {
    }

    public static final int SUGGESTION = 0;
    public static final int IMPORTANT = 1;
    public static final int CRITICAL = 2;

    // Un consejo. "copy": un texto para el botón "Copiar" (p. ej. los argumentos de Java), o null
    public record Advice(String id, int severity, String category, String title, String why, List<String> steps, String evidence, String copy) {
    }

    public record Result(long builtMs, List<Advice> items, String source, int mods, int critical, int important, int suggestions,
            boolean mixinsRead) {
    }

    public static volatile Result result;
    public static volatile boolean busy;
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Comfy's Monitor consejos");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });

    // Pide los consejos (en su hilo). Si ya hay unos de hace menos de 20 s, no se repite (salvo "force")
    public static void refreshAsync(boolean force) {
        Result r = result;
        if (busy || (!force && r != null && System.currentTimeMillis() - r.builtMs() < 20_000L)) {
            return;
        }
        busy = true;
        EXEC.execute(() -> {
            try {
                result = build();
            } catch (Throwable t) {
                Monitor.LOG.warn("[Comfy's Monitor] No se pudieron preparar los consejos", t);
            } finally {
                busy = false;
            }
        });
    }

    private static final double GB = 1024.0 * 1024.0 * 1024.0;

    static Result build() {
        long start = System.nanoTime();
        List<Advice> out = new ArrayList<>();
        Knowledge k = Knowledge.load();
        String[] source = new String[1];
        Map<String, String> mods = installedMods(source);
        Facts facts = Facts.gather();
        safe(() -> memory(k, mods.size(), facts, out));
        safe(() -> java(k, facts, out));
        safe(() -> performance(k, mods, out));
        safe(() -> duplicates(k, mods, out));
        safe(() -> combos(k, mods, out));
        if (source[0] == null) {
            safe(MixinOverlap::scan);
            safe(() -> mixins(out));
        }
        safe(() -> settings(facts, out));
        safe(() -> data(facts, out));
        safe(() -> libraries(out));
        // Primero lo más grave (dentro de cada gravedad, en el orden en que se encontró)
        out.sort((a, b) -> Integer.compare(b.severity(), a.severity()));
        int crit = 0;
        int imp = 0;
        int sug = 0;
        for (Advice a : out) {
            if (a.severity() == CRITICAL) {
                crit++;
            } else if (a.severity() == IMPORTANT) {
                imp++;
            } else {
                sug++;
            }
        }
        Monitor.LOG.info("[Comfy's Monitor] Consejos preparados: {} ({} críticos, {} importantes, {} sugerencias) en {} ms", out.size(), crit, imp,
                sug, (System.nanoTime() - start) / 1_000_000);
        return new Result(System.currentTimeMillis(), List.copyOf(out), source[0], mods.size(), crit, imp, sug,
                source[0] == null && MixinOverlap.result != null && MixinOverlap.error == null);
    }

    private static void safe(Runnable r) {
        try {
            r.run();
        } catch (Throwable t) {
            Monitor.LOG.warn("[Comfy's Monitor] Un grupo de consejos falló: {}", t.toString());
        }
    }

    // ---- Datos que se usan en varios consejos
    static final class Facts {
        double maxGb;
        double pcGb;
        String gcName = "?";
        String gcKind = "?";
        List<String> args = List.of();
        boolean tuned;
        long xms = -1;
        // El recolector en las últimas sesiones (o, si no hay, en el último minuto)
        float gcMaxMs;
        float gcMsPerMin;
        String gcWhere = "";
        Snapshot live;
        List<Snapshot> sessions = new ArrayList<>();

        static Facts gather() {
            Facts f = new Facts();
            f.maxGb = Runtime.getRuntime().maxMemory() / GB;
            try {
                if (ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os) {
                    f.pcGb = os.getTotalMemorySize() / GB;
                }
            } catch (Throwable ignored) {
                // (sin el dato de la memoria del PC)
            }
            StringBuilder names = new StringBuilder();
            for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans()) {
                if (names.length() > 0) {
                    names.append(", ");
                }
                names.append(bean.getName());
            }
            f.gcName = names.toString();
            String lower = f.gcName.toLowerCase(Locale.ROOT);
            f.gcKind = lower.contains("zgc") ? (lower.contains("minor") || lower.contains("major") ? "zgc-gen" : "zgc") : lower.contains("g1") ? "g1"
                    : lower.contains("shenandoah") ? "shenandoah" : lower.contains("ps ") || lower.contains("parallel") ? "parallel" : "serial";
            try {
                f.args = ManagementFactory.getRuntimeMXBean().getInputArguments();
            } catch (Throwable ignored) {
                // (sin argumentos)
            }
            for (String a : f.args) {
                if (a.contains("MaxGCPauseMillis") || a.contains("G1NewSizePercent") || a.contains("G1HeapRegionSize")) {
                    f.tuned = true;
                }
                if (a.startsWith("-Xms")) {
                    f.xms = parseSize(a.substring(4));
                }
            }
            // Las últimas sesiones guardadas (como mucho 6, las más nuevas): se leen enteras (pocos KB cada una)
            List<SessionJson.Summary> entries = History.entries;
            for (int i = 0; i < entries.size() && f.sessions.size() < 6; i++) {
                Snapshot s = SessionJson.readFull(entries.get(i).json());
                if (s != null) {
                    f.sessions.add(s);
                }
            }
            for (Snapshot s : f.sessions) {
                f.gcMaxMs = Math.max(f.gcMaxMs, s.gcMax60);
                f.gcMsPerMin += s.gcMsPerMin / f.sessions.size();
            }
            if (!f.sessions.isEmpty()) {
                f.gcWhere = L.f("comfysmonitor.advice.where_sessions", f.sessions.size());
            } else {
                long now = System.nanoTime();
                float sum = 0;
                for (GcWatcher.Pause p : GcWatcher.since(now - 60_000_000_000L)) {
                    if (p.pause()) {
                        sum += p.ms();
                        f.gcMaxMs = Math.max(f.gcMaxMs, p.ms());
                    }
                }
                f.gcMsPerMin = sum;
                f.gcWhere = L.get("comfysmonitor.advice.where_minute");
            }
            Snapshot live = Monitor.snapshot;
            f.live = live != null && live.ready && !live.session ? live : null;
            return f;
        }

        boolean gcHeavy() {
            return gcMaxMs >= 100.0f || gcMsPerMin >= 1000.0f;
        }

        boolean gcModerate() {
            return gcMaxMs >= 50.0f || gcMsPerMin >= 300.0f;
        }
    }

    private static long parseSize(String s) {
        try {
            String lower = s.trim().toLowerCase(Locale.ROOT);
            long mult = 1;
            if (lower.endsWith("g")) {
                mult = 1024L * 1024 * 1024;
            } else if (lower.endsWith("m")) {
                mult = 1024L * 1024;
            } else if (lower.endsWith("k")) {
                mult = 1024L;
            }
            String digits = lower.replaceAll("[^0-9]", "");
            return Long.parseLong(digits) * mult;
        } catch (Throwable t) {
            return -1;
        }
    }

    private static String gb(double v) {
        return Fmt.dec(v, v < 10 ? 1 : 0);
    }

    // ---- Los mods instalados (id -> nombre). En las pruebas se puede analizar la lista de otra carpeta de mods (archivo
    // "comfysmonitor-modpack.txt" con la ruta): así se prueba con un modpack real sin cargarlo entero
    static Map<String, String> installedMods(String[] source) {
        Map<String, String> map = new LinkedHashMap<>();
        if (!FMLEnvironment.production) {
            try {
                File marker = new File(Minecraft.getInstance().gameDirectory, "comfysmonitor-modpack.txt");
                if (marker.exists()) {
                    File folder = new File(new String(java.nio.file.Files.readAllBytes(marker.toPath()), StandardCharsets.UTF_8).trim());
                    File[] jars = folder.listFiles((d, n) -> n.endsWith(".jar"));
                    if (jars != null && jars.length > 0) {
                        for (File jar : jars) {
                            readModsToml(jar, map);
                        }
                        source[0] = folder.getName();
                        return map;
                    }
                }
            } catch (Throwable t) {
                Monitor.LOG.warn("[Comfy's Monitor] No se pudo leer la carpeta de mods de prueba: {}", t.toString());
            }
        }
        for (IModInfo info : ModList.get().getMods()) {
            map.put(info.getModId(), info.getDisplayName());
        }
        return map;
    }

    private static final Pattern MOD_ID = Pattern.compile("^\\s*modId\\s*=\\s*\"([^\"]+)\"", Pattern.MULTILINE);
    private static final Pattern DISPLAY = Pattern.compile("^\\s*displayName\\s*=\\s*\"([^\"]+)\"", Pattern.MULTILINE);

    private static void readModsToml(File jar, Map<String, String> map) {
        try (ZipFile zip = new ZipFile(jar)) {
            var entry = zip.getEntry("META-INF/neoforge.mods.toml");
            if (entry == null) {
                return;
            }
            String toml = new String(zip.getInputStream(entry).readAllBytes(), StandardCharsets.UTF_8);
            int mods = toml.indexOf("[[mods]]");
            if (mods < 0) {
                return;
            }
            String block = toml.substring(mods);
            int next = block.indexOf("[[", 8);
            if (next > 0) {
                block = block.substring(0, next);
            }
            Matcher id = MOD_ID.matcher(block);
            if (id.find()) {
                Matcher name = DISPLAY.matcher(block);
                map.put(id.group(1), name.find() ? name.group(1) : id.group(1));
            }
        } catch (Throwable ignored) {
            // (un jar raro: se salta)
        }
    }

    // =====================================================================================================================
    // MEMORIA
    private static void memory(Knowledge k, int modCount, Facts f, List<Advice> out) {
        JsonObject m = k.memory;
        int rec = (int) (modCount < 100 ? k.number(m, "gb_menos_de_100_mods", 4) : modCount <= 250 ? k.number(m, "gb_de_100_a_250_mods", 6)
                : k.number(m, "gb_mas_de_250_mods", 8));
        double maxReasonable = k.number(m, "gb_maximo_razonable", 16);
        double fraction = k.number(m, "fraccion_maxima_del_pc", 0.7);
        double cap = f.pcGb > 0 ? Math.floor(f.pcGb * fraction) : 64;
        String evidence = L.f("comfysmonitor.advice.mem.evidence", gb(f.maxGb), f.pcGb > 0 ? gb(f.pcGb) : "?", modCount, rec);
        if (f.gcModerate()) {
            evidence += " · " + L.f("comfysmonitor.advice.gc.evidence", f.gcWhere, Fmt.dec(f.gcMaxMs, 0), Fmt.dec(f.gcMsPerMin, 0));
        }
        if (f.maxGb < rec - 0.3) {
            if (rec <= cap) {
                int sev = f.maxGb < rec - 2 || f.gcHeavy() ? CRITICAL : IMPORTANT;
                out.add(new Advice("mem_low", sev, "memory", L.f("comfysmonitor.advice.mem_low.title", gb(f.maxGb), modCount),
                        L.f("comfysmonitor.advice.mem_low.why", modCount), memorySteps(rec), evidence, null));
            } else {
                out.add(new Advice("mem_pc_small", IMPORTANT, "memory", L.get("comfysmonitor.advice.mem_pc_small.title"),
                        L.f("comfysmonitor.advice.mem_pc_small.why", rec, gb(f.pcGb)), memorySteps((int) Math.max(2, cap)), evidence, null));
            }
        }
        if (f.pcGb > 0 && f.maxGb > cap + 0.3) {
            out.add(new Advice("mem_high_pc", IMPORTANT, "memory", L.f("comfysmonitor.advice.mem_high_pc.title", gb(f.maxGb), gb(f.pcGb)),
                    L.f("comfysmonitor.advice.mem_high_pc.why"), memorySteps((int) Math.max(Math.min(rec, cap), 2)), evidence, null));
        } else if (f.maxGb > maxReasonable + 0.3) {
            out.add(new Advice("mem_huge", f.gcMaxMs >= 100 ? IMPORTANT : SUGGESTION, "memory",
                    L.f("comfysmonitor.advice.mem_huge.title", Fmt.dec(maxReasonable, 0)),
                    L.f("comfysmonitor.advice.mem_huge.why", Math.max(rec, 8)), memorySteps(Math.max(rec, 8)), evidence, null));
        }
    }

    private static List<String> memorySteps(int targetGb) {
        List<String> steps = new ArrayList<>();
        steps.add(L.get("comfysmonitor.advice.mem.step1"));
        steps.add(L.get("comfysmonitor.advice.mem.step2"));
        steps.add(L.f("comfysmonitor.advice.mem.step3", targetGb, targetGb * 1024));
        steps.add(L.get("comfysmonitor.advice.mem.step4"));
        return steps;
    }

    // =====================================================================================================================
    // JAVA (recolector de basura y argumentos)
    private static void java(Knowledge k, Facts f, List<Advice> out) {
        String g1 = k.text(k.java, "g1", "-XX:+UseG1GC -XX:MaxGCPauseMillis=40");
        String zgc = k.text(k.java, "zgc", "-XX:+UseZGC -XX:+ZGenerational");
        double zgcMin = k.number(k.java, "zgc_gb_minimo", 8);
        boolean zgcFits = f.maxGb >= zgcMin - 0.3 && f.pcGb >= 16;
        // (solo los argumentos de memoria y del recolector: -X...; el resto son rutas y datos del lanzador que no importan aquí)
        StringBuilder relevant = new StringBuilder();
        for (String a : f.args) {
            if (Privacy.plainJavaArg(a)) {
                relevant.append(relevant.length() == 0 ? "" : " ").append(a);
            }
        }
        String argsText = relevant.toString();
        if (argsText.length() > 220) {
            argsText = argsText.substring(0, 220) + "…";
        }
        String evidence = L.f("comfysmonitor.advice.java.evidence", f.gcName, System.getProperty("java.version"), argsText.isEmpty() ? "-" : argsText);
        if (f.gcModerate()) {
            evidence += " · " + L.f("comfysmonitor.advice.gc.evidence", f.gcWhere, Fmt.dec(f.gcMaxMs, 0), Fmt.dec(f.gcMsPerMin, 0));
        }
        if (f.gcKind.equals("serial") || f.gcKind.equals("parallel")) {
            String flags = zgcFits ? zgc : g1;
            out.add(new Advice("java_gc_old", IMPORTANT, "java", L.f("comfysmonitor.advice.java_gc_old.title", f.gcName),
                    L.get("comfysmonitor.advice.java_gc_old.why"), javaSteps(flags), evidence, flags));
        } else if (f.gcKind.equals("g1") && !f.tuned) {
            int sev = f.gcHeavy() ? IMPORTANT : SUGGESTION;
            if (zgcFits && f.gcHeavy()) {
                out.add(new Advice("java_flags", sev, "java", L.f("comfysmonitor.advice.java_flags.title", "ZGC"),
                        L.f("comfysmonitor.advice.java_flags_zgc.why", gb(f.maxGb), gb(f.pcGb)), javaSteps(zgc), evidence, zgc));
            } else {
                List<String> steps = javaSteps(g1);
                if (zgcFits) {
                    steps.add(L.f("comfysmonitor.advice.java_zgc_alt", zgc));
                }
                out.add(new Advice("java_flags", sev, "java", L.f("comfysmonitor.advice.java_flags.title", "G1"),
                        L.get("comfysmonitor.advice.java_flags_g1.why"), steps, evidence, g1));
            }
        } else if (f.gcKind.equals("zgc")) {
            out.add(new Advice("java_zgc_gen", SUGGESTION, "java", L.get("comfysmonitor.advice.java_zgc_gen.title"),
                    L.get("comfysmonitor.advice.java_zgc_gen.why"), javaSteps("-XX:+ZGenerational"), evidence, "-XX:+ZGenerational"));
        }
        long max = Runtime.getRuntime().maxMemory();
        if (f.gcKind.equals("g1") && (f.xms < 0 || f.xms < max / 2)) {
            long mb = max / (1024 * 1024);
            String flag = "-Xms" + mb + "M";
            List<String> steps = new ArrayList<>();
            steps.add(L.get("comfysmonitor.advice.java.step1"));
            steps.add(L.f("comfysmonitor.advice.java_xms.step", flag));
            steps.add(L.get("comfysmonitor.advice.java.step4"));
            out.add(new Advice("java_xms", SUGGESTION, "java", L.get("comfysmonitor.advice.java_xms.title"),
                    L.f("comfysmonitor.advice.java_xms.why", f.xms < 0 ? "-" : (f.xms / (1024 * 1024)) + " MB", mb + " MB"), steps, evidence, flag));
        }
    }

    private static List<String> javaSteps(String flags) {
        List<String> steps = new ArrayList<>();
        steps.add(L.get("comfysmonitor.advice.java.step1"));
        steps.add(L.f("comfysmonitor.advice.java.step2", flags));
        steps.add(L.get("comfysmonitor.advice.java.step3"));
        steps.add(L.get("comfysmonitor.advice.java.step4"));
        return steps;
    }

    // =====================================================================================================================
    // MODS DE RENDIMIENTO QUE FALTAN
    private static void performance(Knowledge k, Map<String, String> mods, List<Advice> out) {
        List<String> steps = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (JsonElement e : k.performance) {
            JsonObject o = e.getAsJsonObject();
            if (anyInstalled(o.getAsJsonArray("ids"), mods) != null) {
                continue;
            }
            // (nunca se recomienda algo que choca con lo que ya está instalado)
            if (o.has("incompatible") && anyInstalled(o.getAsJsonArray("incompatible"), mods) != null) {
                continue;
            }
            String name = k.text(o, "nombre", "?");
            String side = L.get("comfysmonitor.advice.side." + k.text(o, "lado", "ambos"));
            String why = L.pick(o.get("por_que"));
            String slug = k.text(o, "slug", "");
            if ((int) k.number(o, "gravedad", 0) >= IMPORTANT) {
                List<String> one = new ArrayList<>();
                one.add(L.f("comfysmonitor.advice.perf.step", name, side, why, slug));
                one.add(L.get("comfysmonitor.advice.perf.check"));
                out.add(new Advice("perf_" + slug, IMPORTANT, "mods", L.f("comfysmonitor.advice.perf_one.title", name), why, one,
                        L.f("comfysmonitor.advice.perf.evidence", mods.size()), null));
            } else {
                steps.add(L.f("comfysmonitor.advice.perf.step", name, side, why, slug));
                names.add(name);
            }
        }
        if (!steps.isEmpty()) {
            steps.add(L.get("comfysmonitor.advice.perf.check"));
            out.add(new Advice("perf_missing", SUGGESTION, "mods", L.f("comfysmonitor.advice.perf_missing.title", String.join(", ", names)),
                    L.get("comfysmonitor.advice.perf_missing.why"), steps, L.f("comfysmonitor.advice.perf.evidence", mods.size()), null));
        }
    }

    private static String anyInstalled(JsonArray ids, Map<String, String> mods) {
        if (ids == null) {
            return null;
        }
        for (JsonElement id : ids) {
            if (mods.containsKey(id.getAsString())) {
                return id.getAsString();
            }
        }
        return null;
    }

    // =====================================================================================================================
    // MODS QUE HACEN LO MISMO
    private static void duplicates(Knowledge k, Map<String, String> mods, List<Advice> out) {
        for (JsonElement e : k.categories) {
            JsonObject cat = e.getAsJsonObject();
            JsonArray list = cat.getAsJsonArray("mods");
            if (list == null) {
                continue;
            }
            // Los instalados, juntando las "familias" (mods pensados para ir juntos cuentan como uno)
            Map<String, List<String>> units = new LinkedHashMap<>();
            Map<String, String> familyOf = new HashMap<>();
            JsonArray families = cat.getAsJsonArray("familias");
            if (families != null) {
                for (JsonElement fam : families) {
                    JsonArray members = fam.getAsJsonArray();
                    String head = members.get(0).getAsString();
                    for (JsonElement member : members) {
                        familyOf.put(member.getAsString(), head);
                    }
                }
            }
            for (JsonElement id : list) {
                String modId = id.getAsString();
                if (mods.containsKey(modId)) {
                    units.computeIfAbsent(familyOf.getOrDefault(modId, modId), x -> new ArrayList<>()).add(mods.get(modId));
                }
            }
            int minimum = (int) k.number(cat, "minimo", 2);
            if (units.size() < minimum) {
                continue;
            }
            List<String> shown = new ArrayList<>();
            for (List<String> unit : units.values()) {
                shown.add(String.join(" + ", unit));
            }
            String names = String.join(", ", shown);
            int sev = (int) k.number(cat, "gravedad", SUGGESTION);
            List<String> steps = new ArrayList<>();
            if (cat.has("quedarse")) {
                JsonObject keep = cat.getAsJsonObject("quedarse");
                if (mods.containsKey(k.text(keep, "mod", ""))) {
                    steps.add(L.pick(keep));
                }
            }
            if (cat.has("pasos")) {
                steps.add(L.pick(cat.get("pasos")));
            } else {
                steps.add(L.get("comfysmonitor.advice.dup.step_choose"));
            }
            out.add(new Advice("dup_" + k.text(cat, "id", "?"), sev, "dup",
                    L.f("comfysmonitor.advice.dup.title", L.pick(cat.get("nombre")), units.size()), L.pick(cat.get("por_que")), steps,
                    L.f("comfysmonitor.advice.dup.evidence", names), null));
        }
    }

    // =====================================================================================================================
    // COMBINACIONES QUE SE LLEVAN MAL
    private static void combos(Knowledge k, Map<String, String> mods, List<Advice> out) {
        for (JsonElement e : k.combos) {
            JsonObject combo = e.getAsJsonObject();
            JsonArray groups = combo.getAsJsonArray("grupos");
            if (groups == null || groups.isEmpty()) {
                continue;
            }
            List<String> present = new ArrayList<>();
            boolean all = true;
            for (JsonElement g : groups) {
                String found = anyInstalled(g.getAsJsonArray(), mods);
                if (found == null) {
                    all = false;
                    break;
                }
                present.add(mods.get(found));
            }
            if (!all) {
                continue;
            }
            List<String> steps = new ArrayList<>();
            steps.add(L.pick(combo.get("pasos")));
            out.add(new Advice("combo_" + k.text(combo, "id", "?"), (int) k.number(combo, "gravedad", IMPORTANT), "combo",
                    L.pick(combo.get("titulo")), L.pick(combo.get("por_que")), steps,
                    L.f("comfysmonitor.advice.dup.evidence", String.join(", ", present)), null));
        }
    }

    // =====================================================================================================================
    // PARCHES (MIXINS) QUE SE SOLAPAN
    private static void mixins(List<Advice> out) {
        List<MixinOverlap.Target> hot = MixinOverlap.hotOverlaps();
        int shown = 0;
        for (MixinOverlap.Target t : hot) {
            if (shown++ >= 4) {
                break;
            }
            List<String> steps = new ArrayList<>();
            steps.add(L.get("comfysmonitor.advice.mixins.step"));
            steps.add(L.get("comfysmonitor.advice.mixins.step2"));
            out.add(new Advice("mixins_" + t.simpleName(), t.mods().length >= 5 ? IMPORTANT : SUGGESTION, "mixins",
                    L.f("comfysmonitor.advice.mixins.title", t.mods().length, t.simpleName()), L.f("comfysmonitor.advice.mixins.why", t.mods().length),
                    steps, L.f("comfysmonitor.advice.mixins.evidence", String.join(", ", t.mods()), t.patches()), null));
        }
    }

    // =====================================================================================================================
    // AJUSTES DEL JUEGO (solo si el monitor ve que importan)
    private static void settings(Facts f, List<Advice> out) {
        Options o = Minecraft.getInstance().options;
        Snapshot s = f.live;
        int render = o.renderDistance().get();
        int simulation = o.simulationDistance().get();
        int fpsLimit = o.framerateLimit().get();
        boolean vsync = o.enableVsync().get();
        WorldStats.View w = WorldStats.view;
        if (s != null) {
            boolean atLimit = fpsLimit < 260 && s.fps >= fpsLimit * 0.9f;
            boolean gpuBound = !atLimit && (s.verdict == Snapshot.Verdict.GPU || s.waitPct10 >= 35.0f);
            String gpuText = L.f("comfysmonitor.advice.set.gpu_evidence", Fmt.dec(s.fps, 0), Fmt.dec(s.waitPct10, 0),
                    s.gpuOk ? Fmt.dec(s.gpuFrameMs, 1) : "?");
            if (gpuBound && render > 12) {
                int target = Math.max(8, Math.min(render - 4, 12));
                out.add(new Advice("set_render", s.fps < 40 ? IMPORTANT : SUGGESTION, "settings", L.f("comfysmonitor.advice.set_render.title", render),
                        L.get("comfysmonitor.advice.set_render.why"), List.of(L.f("comfysmonitor.advice.set_render.step", target)), gpuText, null));
            }
            if (gpuBound && o.graphicsMode().get() == GraphicsStatus.FABULOUS) {
                out.add(new Advice("set_fabulous", SUGGESTION, "settings", L.get("comfysmonitor.advice.set_fabulous.title"),
                        L.get("comfysmonitor.advice.set_fabulous.why"), List.of(L.get("comfysmonitor.advice.set_fabulous.step")), gpuText, null));
            }
            if (s.server && s.tpsKnown && !s.tpsPaused && s.tps < 18.0f && simulation > 8) {
                out.add(new Advice("set_sim", IMPORTANT, "settings", L.f("comfysmonitor.advice.set_sim.title", simulation),
                        L.f("comfysmonitor.advice.set_sim.why", Fmt.dec(s.tps, 1), simulation),
                        List.of(L.f("comfysmonitor.advice.set_sim.step", 8)), L.f("comfysmonitor.advice.set_sim.evidence", Fmt.dec(s.tps, 1),
                                Fmt.dec(s.msptAvg, 1), simulation), null));
            }
            if (s.entitiesRendered > 250 && o.entityDistanceScaling().get() > 1.0) {
                out.add(new Advice("set_entities", SUGGESTION, "settings",
                        L.f("comfysmonitor.advice.set_entities.title", Fmt.dec(o.entityDistanceScaling().get() * 100, 0)),
                        L.f("comfysmonitor.advice.set_entities.why", Fmt.dec(s.entitiesRendered, 0)), List.of(L.f("comfysmonitor.advice.set_entities.step")),
                        L.f("comfysmonitor.advice.set_entities.evidence", Fmt.dec(s.entitiesRendered, 0)), null));
            }
            if (!vsync && fpsLimit >= 260 && s.fps > 200) {
                out.add(new Advice("set_fps", SUGGESTION, "settings", L.f("comfysmonitor.advice.set_fps.title", Fmt.dec(s.fps, 0)),
                        L.get("comfysmonitor.advice.set_fps.why"), List.of(L.get("comfysmonitor.advice.set_fps.step")),
                        L.f("comfysmonitor.advice.set_fps.evidence", Fmt.dec(s.fps, 0)), null));
            }
            int blend = o.biomeBlendRadius().get();
            if (blend >= 4 && (s.fps < 60 || s.stutters10 >= 2)) {
                String size = (2 * blend + 1) + "x" + (2 * blend + 1);
                out.add(new Advice("set_biome", SUGGESTION, "settings", L.f("comfysmonitor.advice.set_biome.title", size),
                        L.get("comfysmonitor.advice.set_biome.why"), List.of(L.get("comfysmonitor.advice.set_biome.step")),
                        L.f("comfysmonitor.advice.set_biome.evidence", Fmt.dec(s.fps, 0), s.stutters10), null));
            }
        }
        if (o.particles().get() == ParticleStatus.ALL && w.particlesActive() > 2000) {
            out.add(new Advice("set_particles", w.particlesActive() >= 4000 ? IMPORTANT : SUGGESTION, "settings",
                    L.get("comfysmonitor.advice.set_particles.title"), L.f("comfysmonitor.advice.set_particles.why", w.particlesActive()),
                    List.of(L.get("comfysmonitor.advice.set_particles.step")), L.f("comfysmonitor.advice.particles.evidence", w.particlesActive(),
                            Fmt.dec(w.particlesPerSec(), 0)), null));
        }
    }

    // ---- Librerías que no usa ningún mod (si ya se hizo el Análisis del modpack)
    private static void libraries(List<Advice> out) {
        ModAnalysis.Result r = ModAnalysis.result;
        if (r == null || r.overview().unusedLibraries().isEmpty()) {
            return;
        }
        List<String> unused = r.overview().unusedLibraries();
        out.add(new Advice("libs_unused", SUGGESTION, "mods", L.f("comfysmonitor.advice.libs_unused.title", unused.size()),
                L.get("comfysmonitor.analysis.unused_note"), List.of(L.get("comfysmonitor.advice.libs_unused.step")),
                L.f("comfysmonitor.advice.dup.evidence", String.join(", ", unused)), null));
    }

    private static WorldStats.KeyRow firstMod(WorldStats.KeyRow[] rows) {
        for (WorldStats.KeyRow row : rows) {
            if (row.index() >= ModResolver.FIRST_MOD) {
                return row;
            }
        }
        return null;
    }

    // =====================================================================================================================
    // LO QUE HA MEDIDO EL MONITOR
    private static void data(Facts f, List<Advice> out) {
        // ---- Quién causó los tirones en las últimas sesiones
        if (!f.sessions.isEmpty()) {
            Map<String, float[]> byMod = new HashMap<>();
            float total = 0;
            int count = 0;
            for (Snapshot s : f.sessions) {
                for (Snapshot.Stutter st : s.stutters) {
                    total += st.ms();
                    count++;
                    int c = st.culprit();
                    if (c == ModResolver.GC || c == ModResolver.VANILLA || c == ModResolver.WAIT || c == ModResolver.IDLE || c == ModResolver.OTHER) {
                        continue;
                    }
                    float[] v = byMod.computeIfAbsent(st.name(0), x -> new float[2]);
                    v[0] += st.ms();
                    v[1]++;
                }
            }
            String best = null;
            float bestMs = 0;
            for (Map.Entry<String, float[]> e : byMod.entrySet()) {
                if (e.getValue()[0] > bestMs) {
                    bestMs = e.getValue()[0];
                    best = e.getKey();
                }
            }
            if (best != null && total > 0 && count >= 5) {
                float pct = bestMs * 100.0f / total;
                int n = (int) byMod.get(best)[1];
                if (pct >= 25.0f && n >= 3) {
                    List<String> steps = new ArrayList<>();
                    steps.add(L.get("comfysmonitor.advice.data_stutters.step1"));
                    steps.add(L.get("comfysmonitor.advice.data_stutters.step2"));
                    steps.add(L.get("comfysmonitor.advice.data_stutters.step3"));
                    out.add(new Advice("data_stutters", pct >= 40 ? IMPORTANT : SUGGESTION, "data",
                            L.f("comfysmonitor.advice.data_stutters.title", best, Fmt.dec(pct, 0)),
                            L.f("comfysmonitor.advice.data_stutters.why", f.sessions.size(), count, Fmt.dec(pct, 0), best), steps,
                            L.f("comfysmonitor.advice.data_stutters.evidence", n, Fmt.dec(bestMs, 0), Fmt.dec(total, 0)), null));
                }
            }
            // ---- El TPS de las últimas sesiones
            float tpsSum = 0;
            int tpsN = 0;
            Map<String, Float> serverMods = new HashMap<>();
            for (Snapshot s : f.sessions) {
                if (s.tpsKnown && s.tps > 0) {
                    tpsSum += s.tps;
                    tpsN++;
                    for (Snapshot.ModRow row : s.mods) {
                        if (row.index >= ModResolver.FIRST_MOD && row.server10 > 1.0f) {
                            serverMods.merge(row.name, row.server10, Float::sum);
                        }
                    }
                }
            }
            if (tpsN >= 2 && tpsSum / tpsN < 17.0f) {
                List<Map.Entry<String, Float>> top = new ArrayList<>(serverMods.entrySet());
                top.sort((a, b) -> Float.compare(b.getValue(), a.getValue()));
                List<String> names = new ArrayList<>();
                for (int i = 0; i < Math.min(3, top.size()); i++) {
                    names.add(top.get(i).getKey());
                }
                String modsText = names.isEmpty() ? "" : L.f("comfysmonitor.advice.data_tps.mods", String.join(", ", names));
                out.add(new Advice("data_tps", tpsSum / tpsN < 12 ? CRITICAL : IMPORTANT, "data",
                        L.f("comfysmonitor.advice.data_tps.title", Fmt.dec(tpsSum / tpsN, 1)), L.f("comfysmonitor.advice.data_tps.why", modsText),
                        List.of(L.get("comfysmonitor.advice.data_tps.step")), L.f("comfysmonitor.advice.data_tps.evidence", tpsN), null));
            }
        }
        // ---- Partículas
        WorldStats.View w = WorldStats.view;
        // (el primer MOD de verdad: Minecraft por sí mismo no es un consejo que se pueda seguir)
        WorldStats.KeyRow topParticleMod = firstMod(w.particleMods());
        WorldStats.KeyRow topSoundMod = firstMod(w.soundMods());
        if (w.particlesActive() >= 4000) {
            String who = topParticleMod == null ? "" : L.f("comfysmonitor.advice.data_particles.top", topParticleMod.name(), Fmt.dec(topParticleMod.pct(), 0));
            out.add(new Advice("data_particles", w.particlesActive() >= 8000 ? CRITICAL : IMPORTANT, "data",
                    L.f("comfysmonitor.advice.data_particles.title", w.particlesActive()), L.f("comfysmonitor.advice.data_particles.why", who),
                    List.of(L.get("comfysmonitor.advice.data_particles.step"), L.get("comfysmonitor.advice.set_particles.step")),
                    L.f("comfysmonitor.advice.particles.evidence", w.particlesActive(), Fmt.dec(w.particlesPerSec(), 0)), null));
        } else if (topParticleMod != null && topParticleMod.pct() >= 50.0f && topParticleMod.perSec() >= 300.0f) {
            out.add(new Advice("data_particles_mod", SUGGESTION, "data",
                    L.f("comfysmonitor.advice.data_particles_mod.title", topParticleMod.name(), Fmt.dec(topParticleMod.pct(), 0)),
                    L.f("comfysmonitor.advice.data_particles_mod.why", topParticleMod.name(), Fmt.dec(topParticleMod.perSec(), 0)),
                    List.of(L.get("comfysmonitor.advice.data_particles.step")),
                    L.f("comfysmonitor.advice.particles.evidence", w.particlesActive(), Fmt.dec(w.particlesPerSec(), 0)), null));
        }
        // ---- Sonidos
        if (topSoundMod != null && topSoundMod.perSec() >= 25.0f) {
            WorldStats.KeyRow top = topSoundMod;
            out.add(new Advice("data_sounds", SUGGESTION, "data", L.f("comfysmonitor.advice.data_sounds.title", top.name(), Fmt.dec(top.perSec(), 0)),
                    L.get("comfysmonitor.advice.data_sounds.why"), List.of(L.get("comfysmonitor.advice.data_particles.step")),
                    L.f("comfysmonitor.advice.data_sounds.evidence", Fmt.dec(w.soundsPerSec(), 0)), null));
        }
        // ---- El registro (spam)
        LogSpam.View log = LogSpam.view;
        LogSpam.ModRow worst = null;
        float worstRate = 0;
        for (LogSpam.ModRow row : log.mods()) {
            if (row.index() == ModResolver.VANILLA || row.index() == ModResolver.OTHER) {
                continue;
            }
            // (la media desde que se mide, o la del último medio minuto si es mayor: así se ve también un chorro reciente)
            float rate = Math.max(LogSpam.averagePerMinute(row.lines()), row.linesPerMin());
            float problems = Math.max(LogSpam.averagePerMinute(row.warns() + row.errors()), row.warnPerMin() + row.errorPerMin());
            if ((rate >= 600 || problems >= 60) && rate > worstRate) {
                worst = row;
                worstRate = rate;
            }
        }
        if (worst != null) {
            String message = "";
            for (LogSpam.MsgRow msg : log.messages()) {
                if (msg.mod().equals(worst.mod())) {
                    message = "«" + msg.text() + "» (×" + msg.count() + ")";
                    break;
                }
            }
            List<String> steps = new ArrayList<>();
            steps.add(L.get("comfysmonitor.advice.data_log.step1"));
            steps.add(L.get("comfysmonitor.advice.data_log.step2"));
            out.add(new Advice("data_log", worstRate >= 6000 ? CRITICAL : IMPORTANT, "data",
                    L.f("comfysmonitor.advice.data_log.title", worst.mod(), Fmt.dec(worstRate, 0)),
                    L.f("comfysmonitor.advice.data_log.why", message.isEmpty() ? "-" : message), steps,
                    L.f("comfysmonitor.advice.data_log.evidence", worst.lines(), worst.warns(), worst.errors(), Fmt.dec(log.minutes(), 1)), null));
        }
    }
}
