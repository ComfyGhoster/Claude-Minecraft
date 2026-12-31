package com.comfyghoster.comfysmonitor.core;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.management.MBeanServer;
import javax.management.ObjectName;

// MEMORIA POR MOD (botón en la pestaña Memoria). Java puede hacer un "histograma de clases": cuántos objetos hay de cada clase y cuánto
// ocupan. Cada clase es de un mod (por su paquete o su módulo), así que se puede sumar lo que ocupan los objetos de cada mod.
// Es APROXIMADO: cuenta solo el tamaño de los objetos de las clases del propio mod (no las listas o textos que esos objetos tienen
// dentro, que son de Java). Para contar, Java tiene que PARAR el juego un momento (suele ser menos de 1-2 segundos): por eso solo se
// hace cuando se pide, con aviso, y en un hilo aparte
public final class ClassHistogram {
    private ClassHistogram() {
    }

    public record ModMemory(String name, long bytes, long instances, String topClasses) {
    }

    public record Result(long whenMs, long tookMs, long totalBytes, List<ModMemory> mods, String error) {
    }

    public static volatile Result result;
    public static volatile boolean busy;

    // "   1:       1234567      123456789  [B (java.base@21.0.1)"
    private static final Pattern LINE = Pattern.compile("^\\s*\\d+:\\s+(\\d+)\\s+(\\d+)\\s+(\\S+)(?:\\s+\\(([^)]*)\\))?");

    public static void runAsync() {
        if (busy) {
            return;
        }
        busy = true;
        Thread t = new Thread(() -> {
            try {
                result = run();
            } catch (Throwable e) {
                result = new Result(System.currentTimeMillis(), 0, 0, List.of(), e.toString());
            } finally {
                busy = false;
            }
        }, "Comfy's Monitor memoria por mod");
        t.setDaemon(true);
        t.start();
    }

    private static Result run() throws Exception {
        long start = System.nanoTime();
        MBeanServer server = ManagementFactory.getPlatformMBeanServer();
        ObjectName name = new ObjectName("com.sun.management:type=DiagnosticCommand");
        String text = (String) server.invoke(name, "gcClassHistogram", new Object[] { new String[0] }, new String[] { String[].class.getName() });
        long took = (System.nanoTime() - start) / 1_000_000;
        Map<Integer, long[]> byMod = new HashMap<>();
        Map<Integer, List<String[]>> classes = new HashMap<>();
        long total = 0;
        for (String line : text.split("\n")) {
            Matcher m = LINE.matcher(line);
            if (!m.find()) {
                continue;
            }
            long instances = Long.parseLong(m.group(1));
            long bytes = Long.parseLong(m.group(2));
            String cls = m.group(3);
            String module = m.group(4);
            total += bytes;
            int mod = modOf(cls, module);
            long[] v = byMod.computeIfAbsent(mod, k -> new long[2]);
            v[0] += bytes;
            v[1] += instances;
            List<String[]> list = classes.computeIfAbsent(mod, k -> new ArrayList<>());
            if (list.size() < 3) {
                // (el histograma viene ordenado de más a menos: las 3 primeras son las que más ocupan)
                list.add(new String[] { cls.substring(cls.lastIndexOf('.') + 1), Fmt.dec(bytes / 1048576.0, 1) });
            }
        }
        List<ModMemory> mods = new ArrayList<>();
        for (Map.Entry<Integer, long[]> e : byMod.entrySet()) {
            int mod = e.getKey();
            StringBuilder top = new StringBuilder();
            for (String[] c : classes.getOrDefault(mod, List.of())) {
                if (top.length() > 0) {
                    top.append(" · ");
                }
                top.append(c[0]).append(' ').append(c[1]).append(" MB");
            }
            String label = mod == JAVA ? L.get("comfysmonitor.memory.permod_java") : ModResolver.name(mod);
            mods.add(new ModMemory(label, e.getValue()[0], e.getValue()[1], top.toString()));
        }
        mods.sort((a, b) -> Long.compare(b.bytes(), a.bytes()));
        Monitor.LOG.info("[Comfy's Monitor] Memoria por mod: {} MB en {} grupos ({} ms parado)", total / 1048576, mods.size(), took);
        return new Result(System.currentTimeMillis(), took, total, mods.subList(0, Math.min(25, mods.size())), null);
    }

    private static final int JAVA = -100;

    private static int modOf(String cls, String module) {
        // Arrays y clases de Java: "Java (textos, listas, arrays...)"
        if (cls.startsWith("[") || cls.startsWith("java.") || cls.startsWith("jdk.") || cls.startsWith("sun.")) {
            return JAVA;
        }
        if (module != null && !module.isEmpty()) {
            String mod = module.contains("@") ? module.substring(0, module.indexOf('@')) : module;
            if (mod.startsWith("java.") || mod.startsWith("jdk.")) {
                return JAVA;
            }
            int index = ModResolver.ofModule(mod);
            if (index >= 0) {
                return index;
            }
        }
        int index = ModResolver.ofClassName(cls);
        if (index >= 0) {
            return index;
        }
        return cls.startsWith("net.minecraft.") || cls.startsWith("com.mojang.") ? ModResolver.VANILLA : ModResolver.OTHER;
    }
}
