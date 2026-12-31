package com.comfyghoster.comfysmonitor.core;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonWriter;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforgespi.language.IModFileInfo;
import net.neoforged.neoforgespi.language.IModInfo;
import net.neoforged.neoforgespi.language.ModFileScanData;

// ANÁLISIS DEL MODPACK: qué hace cada mod, sin inteligencia artificial: solo se juntan datos que el juego ya tiene y se describen con
// frases hechas.
// - lo que dice el propio mod (nombre, versión, descripción, autores, licencia, enlaces, de qué depende)
// - lo que AÑADE (se cuentan los bloques, objetos, criaturas, biomas... de los registros del juego, por espacio de nombres)
// - dónde ENGANCHA su código (los "@SubscribeEvent" que NeoForge ya leyó al cargar): cada tick, cada fotograma, entidades, interfaz...
// - qué partes de Minecraft PARCHEA (mixins), agrupadas por zonas (dibujo del mundo, entidades, interfaz, red, generación...)
// - teclas, archivos de configuración, comandos, canales de red que se han visto, si es solo de cliente y lo que ocupa
// - y lo que ha MEDIDO el monitor (procesador, tirones, partículas, registro): una etiqueta de "coste"
// Con todos juntos: el árbol de dependencias, las librerías que nadie necesita y un resumen del modpack por zonas.
// Se hace UNA vez, en un hilo aparte (con una barra de progreso), y lo caro (la huella SHA-1 de cada .jar) se guarda en
// comfysmonitor/analisis-cache.json: solo se recalcula para los .jar que cambian
public final class ModAnalysis {
    private ModAnalysis() {
    }

    public record Dep(String id, String name, boolean required, boolean installed) {
    }

    public record Perf(float cpuPct, int stutters, float particlesPerSec, float logPerMin, int level) {
    }

    public record Online(String projectId, String title, String description, List<String> categories, String latest, boolean update) {
    }

    public record Mod(String id, String name, String version, String description, String authors, String license, String url, String issues, String file,
            long jarBytes, String sha1, boolean clientOnly, boolean library, Map<String, Integer> content, Map<String, Integer> hooks, List<String> hookEvents,
            Map<String, Integer> areas, List<String> mixinTargets, int mixins, List<Dep> deps, List<String> dependents, List<String> keybinds,
            List<String> configs, List<String> commands, List<String> channels, String summary, Perf perf, Online online) {
    }

    public record Overview(int mods, int libraries, int clientOnly, Map<String, Integer> content, Map<String, List<String>> byArea, List<String> everyTick,
            List<String> everyFrame, List<String> unusedLibraries, List<String[]> topLibraries, List<String[]> missingOptional, long jarBytes) {
    }

    public record Result(long builtMs, long tookMs, List<Mod> mods, Overview overview, String onlineStatus) {
    }

    public static volatile Result result;
    public static volatile boolean busy;
    public static volatile int progress;
    public static volatile int total;
    // Lo que se ha traído de Modrinth (sha1 -> datos), si se pidió
    static final ConcurrentHashMap<String, Online> ONLINE = new ConcurrentHashMap<>();
    static volatile String onlineStatus;

    // Los tipos de contenido, en el orden en que se enseñan
    public static final String[] CONTENT = { "blocks", "items", "entities", "block_entities", "biomes", "dimensions", "structures", "features",
            "particles", "sounds", "enchantments", "effects", "menus", "tabs", "recipes", "loot" };
    // Las zonas de un mod (de sus eventos y sus parches)
    public static final String[] AREAS = { "world_render", "entity_render", "gui", "particles", "sound", "network", "worldgen", "ai", "entities", "blocks",
            "items", "server", "input", "other" };
    public static final String[] HOOKS = { "client_tick", "server_tick", "frame", "entities", "world", "input", "gui", "startup", "other" };

    public static void analyzeAsync(boolean force) {
        if (busy || (!force && result != null)) {
            return;
        }
        busy = true;
        progress = 0;
        Thread t = new Thread(() -> {
            try {
                result = analyze();
            } catch (Throwable e) {
                Monitor.LOG.warn("[Comfy's Monitor] No se pudo analizar el modpack", e);
            } finally {
                busy = false;
            }
        }, "Comfy's Monitor análisis");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    // =====================================================================================================================
    static Result analyze() throws Exception {
        long start = System.nanoTime();
        ModResolver.init();
        MixinOverlap.scan();
        Map<String, String[]> cache = loadCache();
        Map<String, int[]> content = countContent();
        Map<String, List<String>> keys = keybinds();
        List<String> configFiles = configFiles();
        List<String> commandNames = commands();
        Map<String, List<String>> channels = channels();
        Snapshot live = Monitor.snapshot;
        WorldStats.View world = WorldStats.view;
        LogSpam.View log = LogSpam.view;
        // Todos los mods (menos Minecraft y NeoForge)
        List<IModInfo> infos = new ArrayList<>();
        for (IModInfo info : ModList.get().getMods()) {
            if (!info.getModId().equals("minecraft") && !info.getModId().equals("neoforge")) {
                infos.add(info);
            }
        }
        total = infos.size();
        Map<String, String> names = new HashMap<>();
        for (IModInfo info : infos) {
            names.put(info.getModId(), info.getDisplayName());
        }
        // Quién depende de quién
        Map<String, List<String>> dependents = new HashMap<>();
        for (IModInfo info : infos) {
            for (IModInfo.ModVersion dep : info.getDependencies()) {
                if (names.containsKey(dep.getModId()) && dep.getType() != IModInfo.DependencyType.INCOMPATIBLE
                        && dep.getType() != IModInfo.DependencyType.DISCOURAGED) {
                    dependents.computeIfAbsent(dep.getModId(), k -> new ArrayList<>()).add(info.getDisplayName());
                }
            }
        }
        Map<IModFileInfo, Scan> scans = new HashMap<>();
        List<Mod> mods = new ArrayList<>();
        for (IModInfo info : infos) {
            try {
                IModFileInfo file = info.getOwningFile();
                Scan scan = scans.computeIfAbsent(file, ModAnalysis::scan);
                // (en un .jar con varios mods, los eventos y el peso del archivo se le apuntan al primero)
                boolean firstInFile = file.getMods().isEmpty() || file.getMods().get(0) == info;
                String sha1 = firstInFile ? sha1(file.getFile().getFilePath(), cache) : "";
                mods.add(build(info, file, scan, firstInFile, sha1, content, keys, configFiles, commandNames, channels, names,
                        dependents.getOrDefault(info.getModId(), List.of()), live, world, log));
            } catch (Throwable t) {
                Monitor.LOG.debug("[Comfy's Monitor] No se pudo analizar {}: {}", info.getModId(), t.toString());
            }
            progress++;
        }
        mods.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
        Overview overview = overview(mods, content);
        // (los .jar que ya no están en el modpack se olvidan: si no, el caché crecería con cada actualización)
        java.util.Set<String> hashes = new java.util.HashSet<>();
        for (Mod m : mods) {
            hashes.add(m.sha1());
        }
        cache.values().removeIf(v -> !hashes.contains(v[2]));
        ONLINE.keySet().removeIf(k -> !hashes.contains(k));
        saveCache(cache);
        long took = (System.nanoTime() - start) / 1_000_000;
        Monitor.LOG.info("[Comfy's Monitor] Análisis del modpack: {} mods en {} ms ({} librerías, {} que nadie usa)", mods.size(), took,
                overview.libraries(), overview.unusedLibraries().size());
        return new Result(System.currentTimeMillis(), took, List.copyOf(mods), overview, onlineStatus);
    }

    // ---- Lo que hay en el .jar (ya leído por NeoForge al cargar): sus eventos y si es solo de cliente
    static final class Scan {
        final Map<String, Integer> hooks = new LinkedHashMap<>();
        final List<String> events = new ArrayList<>();
        boolean clientOnly;
        int subscribers;
    }

    private static Scan scan(IModFileInfo file) {
        Scan s = new Scan();
        try {
            ModFileScanData data = file.getFile().getScanResult();
            if (data == null) {
                return s;
            }
            Set<String> seen = new LinkedHashSet<>();
            boolean anyDist = false;
            boolean server = false;
            for (ModFileScanData.AnnotationData a : data.getAnnotations()) {
                String type = a.annotationType().getClassName();
                if (type.equals("net.neoforged.bus.api.SubscribeEvent") && a.memberName() != null && a.memberName().contains("(")) {
                    String desc = a.memberName().substring(a.memberName().indexOf('('));
                    org.objectweb.asm.Type[] args = org.objectweb.asm.Type.getArgumentTypes(desc);
                    if (args.length > 0) {
                        String event = args[0].getClassName();
                        String hook = hookOf(event);
                        s.hooks.merge(hook, 1, Integer::sum);
                        seen.add(event.substring(event.lastIndexOf('.') + 1).replace('$', '.'));
                    }
                } else if (type.equals("net.neoforged.fml.common.EventBusSubscriber")) {
                    s.subscribers++;
                } else if (type.equals("net.neoforged.fml.common.Mod")) {
                    Object dist = a.annotationData().get("dist");
                    if (dist != null) {
                        anyDist = true;
                        String text = String.valueOf(dist);
                        if (text.contains("DEDICATED_SERVER") || !text.contains("CLIENT")) {
                            server = true;
                        }
                    } else {
                        server = true;
                    }
                }
            }
            s.clientOnly = anyDist && !server;
            s.events.addAll(seen);
        } catch (Throwable ignored) {
            // (sin datos del .jar)
        }
        return s;
    }

    // ¿A qué categoría va un evento? Lo que importa para el rendimiento: cada tick y cada fotograma
    static String hookOf(String event) {
        String e = event.substring(event.lastIndexOf('.') + 1);
        // Primero lo que solo pasa al arrancar o al recargar (registros, modelos, configuración...): no cuesta mientras se juega
        if (e.contains("Register") || e.startsWith("FML") || e.contains("Config") || e.contains("Reload") || e.startsWith("Model")
                || e.contains("TextureAtlas") || e.startsWith("Gather") || e.startsWith("Build") || e.contains("Attribute") || e.startsWith("Add")
                || e.startsWith("Modify") || e.startsWith("Server") || e.startsWith("TagsUpdated") || e.startsWith("Command")) {
            return "startup";
        }
        if (e.startsWith("ClientTickEvent")) {
            return "client_tick";
        }
        if (e.startsWith("ServerTickEvent") || e.startsWith("LevelTickEvent") || e.startsWith("PlayerTickEvent") || e.startsWith("EntityTickEvent")) {
            return "server_tick";
        }
        if (e.startsWith("Render") || e.startsWith("ViewportEvent") || e.startsWith("ComputeFov") || e.startsWith("CalculatePlayerTurn")) {
            return "frame";
        }
        if (e.startsWith("Screen") || e.contains("Gui") || e.contains("Tooltip") || e.contains("Hud") || e.startsWith("Container")) {
            return "gui";
        }
        if (e.startsWith("Input") || e.contains("Key") || e.contains("Mouse") || e.startsWith("Movement")) {
            return "input";
        }
        if (e.startsWith("Living") || e.startsWith("Entity") || e.startsWith("Player") || e.startsWith("Mob") || e.contains("Entity")) {
            return "entities";
        }
        if (e.startsWith("Level") || e.startsWith("Chunk") || e.startsWith("Block") || e.startsWith("Explosion") || e.contains("Level")) {
            return "world";
        }
        return "other";
    }

    // ¿A qué zona va una clase de Minecraft parcheada?
    // (solo cuentan las clases de Minecraft: si un mod parchea a otro mod o a NeoForge, devuelve null)
    static String areaOf(String cls) {
        String c = cls.replace('/', '.');
        if (!c.startsWith("net.minecraft.") && !c.startsWith("com.mojang.")) {
            return null;
        }
        String simple = c.substring(c.lastIndexOf('.') + 1);
        if (simple.contains("Keyboard") || simple.contains("Mouse") || simple.equals("KeyMapping") || simple.contains("Input")) {
            return "input";
        }
        if (c.startsWith("net.minecraft.client.renderer.entity") || c.startsWith("net.minecraft.client.model") || c.startsWith(
                "net.minecraft.client.renderer.blockentity") || simple.contains("EntityRender") || simple.equals("ItemInHandRenderer")) {
            return "entity_render";
        }
        if (c.startsWith("net.minecraft.client.particle")) {
            return "particles";
        }
        if (c.startsWith("net.minecraft.client.renderer") || c.startsWith("com.mojang.blaze3d") || simple.equals("Camera")) {
            return "world_render";
        }
        if (c.startsWith("net.minecraft.client.gui")) {
            return "gui";
        }
        if (c.startsWith("net.minecraft.client.sounds") || c.startsWith("net.minecraft.sounds") || c.startsWith("net.minecraft.client.resources.sounds")) {
            return "sound";
        }
        if (c.startsWith("net.minecraft.network") || simple.endsWith("PacketListener") || simple.endsWith("PacketListenerImpl")) {
            return "network";
        }
        if (c.startsWith("net.minecraft.world.level.levelgen") || c.startsWith("net.minecraft.world.level.biome") || simple.endsWith("ChunkGenerator")) {
            return "worldgen";
        }
        if (c.startsWith("net.minecraft.world.entity.ai") || simple.endsWith("Goal")) {
            return "ai";
        }
        if (c.startsWith("net.minecraft.world.entity") || c.startsWith("net.minecraft.client.player")) {
            return "entities";
        }
        if (c.startsWith("net.minecraft.world.level.block") || c.startsWith("net.minecraft.world.level.chunk") || c.startsWith(
                "net.minecraft.world.level.material")) {
            return "blocks";
        }
        if (c.startsWith("net.minecraft.world.item") || c.startsWith("net.minecraft.world.inventory") || c.startsWith("net.minecraft.world.food")) {
            return "items";
        }
        if (c.startsWith("net.minecraft.server")) {
            return "server";
        }
        return "other";
    }

    // ---- Un mod
    private static Mod build(IModInfo info, IModFileInfo file, Scan scan, boolean first, String sha1, Map<String, int[]> content,
            Map<String, List<String>> keys, List<String> configFiles, List<String> commandNames, Map<String, List<String>> channels, Map<String, String> names,
            List<String> dependents, Snapshot live, WorldStats.View world, LogSpam.View log) {
        String id = info.getModId();
        String ns = info.getNamespace() == null ? id : info.getNamespace();
        // Lo que añade
        Map<String, Integer> added = new LinkedHashMap<>();
        int[] counts = content.get(ns);
        if (counts != null) {
            for (int i = 0; i < CONTENT.length; i++) {
                if (counts[i] > 0) {
                    added.put(CONTENT[i], counts[i]);
                }
            }
        }
        // Sus parches, por zonas
        Map<String, Integer> targets = MixinOverlap.BY_MOD.getOrDefault(id, Map.of());
        Map<String, Integer> areas = new LinkedHashMap<>();
        int mixins = 0;
        List<Map.Entry<String, Integer>> sortedTargets = new ArrayList<>(targets.entrySet());
        sortedTargets.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        List<String> targetNames = new ArrayList<>();
        for (Map.Entry<String, Integer> e : sortedTargets) {
            mixins += e.getValue();
            String area = areaOf(e.getKey());
            if (area != null) {
                areas.merge(area, e.getValue(), Integer::sum);
            }
            if (targetNames.size() < 10) {
                String c = e.getKey();
                targetNames.add(c.substring(c.lastIndexOf('.') + 1) + (e.getValue() > 1 ? " ×" + e.getValue() : ""));
            }
        }
        // (las zonas de sus eventos también cuentan)
        Map<String, Integer> hooks = first ? scan.hooks : Map.of();
        if (hooks.containsKey("frame")) {
            areas.merge("world_render", 0, Integer::sum);
        }
        if (hooks.containsKey("gui")) {
            areas.merge("gui", 0, Integer::sum);
        }
        // Dependencias
        List<Dep> deps = new ArrayList<>();
        for (IModInfo.ModVersion dep : info.getDependencies()) {
            String depId = dep.getModId();
            if (depId.equals("minecraft") || depId.equals("neoforge") || depId.equals("java") || dep.getType() == IModInfo.DependencyType.INCOMPATIBLE
                    || dep.getType() == IModInfo.DependencyType.DISCOURAGED) {
                continue;
            }
            deps.add(new Dep(depId, names.getOrDefault(depId, depId), dep.getType() == IModInfo.DependencyType.REQUIRED, names.containsKey(depId)));
        }
        // Otros: teclas, configuración, comandos, canales
        List<String> myKeys = keys.getOrDefault(ns, List.of());
        List<String> myConfigs = new ArrayList<>();
        for (String f : configFiles) {
            String lower = f.toLowerCase(Locale.ROOT);
            if (lower.startsWith(id.toLowerCase(Locale.ROOT)) && myConfigs.size() < 8) {
                myConfigs.add(f);
            }
        }
        List<String> myCommands = new ArrayList<>();
        for (String c : commandNames) {
            if (c.equalsIgnoreCase(id) || (c.length() >= 4 && id.startsWith(c.toLowerCase(Locale.ROOT))) || (id.length() >= 4 && c.startsWith(id))) {
                myCommands.add("/" + c);
            }
        }
        long jarBytes = 0;
        String fileName = "";
        try {
            Path path = file.getFile().getFilePath();
            fileName = path.getFileName().toString();
            jarBytes = first && Files.isRegularFile(path) ? Files.size(path) : 0;
        } catch (Throwable ignored) {
            // (sin tamaño)
        }
        int index = ModResolver.byModId(id);
        boolean library = (index >= 0 && ModResolver.kind(index) == ModResolver.KIND_LIBRARY_MOD)
                || (added.isEmpty() && !dependents.isEmpty() && (id.endsWith("lib") || id.endsWith("api") || id.contains("library") || id.endsWith("core")));
        Perf perf = perf(index, live, world, log);
        String authors = config(info, "authors");
        String url = info.getModURL().map(Object::toString).orElse(config(info, "displayURL"));
        String issues = file.getConfig() == null ? "" : file.getConfig().getConfigElement("issueTrackerURL").map(String::valueOf).orElse("");
        String description = info.getDescription() == null ? "" : info.getDescription().trim().replaceAll("\\s+", " ");
        if (description.length() > 400) {
            description = description.substring(0, 400) + "…";
        }
        Mod mod = new Mod(id, info.getDisplayName(), String.valueOf(info.getVersion()), description, authors, file.getLicense(), url, issues, fileName, jarBytes,
                sha1, first && scan.clientOnly, library, added, hooks, first ? scan.events : List.of(), areas, targetNames, mixins, deps, dependents, myKeys,
                myConfigs, myCommands, channels.getOrDefault(ns, List.of()), "", perf, ONLINE.get(sha1));
        return withSummary(mod);
    }

    private static String config(IModInfo info, String key) {
        try {
            return info.getConfig().getConfigElement(key).map(String::valueOf).orElse("");
        } catch (Throwable t) {
            return "";
        }
    }

    // El "coste" del mod con lo que ha medido el monitor: 0 bajo, 1 medio, 2 alto, -1 sin datos
    private static Perf perf(int index, Snapshot live, WorldStats.View world, LogSpam.View log) {
        float cpu = 0;
        int stutters = 0;
        boolean measured = live != null && live.ready;
        if (measured && index >= 0) {
            for (Snapshot.ModRow row : live.mods) {
                if (row.index == index) {
                    cpu = row.render10 + row.server10;
                    stutters = row.stutterTop;
                }
            }
        }
        float particles = 0;
        for (WorldStats.KeyRow row : world.particleMods()) {
            if (row.index() == index) {
                particles = row.perSec();
            }
        }
        float lines = 0;
        for (LogSpam.ModRow row : log.mods()) {
            if (row.index() == index) {
                lines = row.linesPerMin();
            }
        }
        int level = !measured ? -1 : cpu >= 5 || stutters >= 3 || particles >= 500 || lines >= 600 ? 2
                : cpu >= 1 || stutters >= 1 || particles >= 100 || lines >= 60 ? 1 : 0;
        return new Perf(cpu, stutters, particles, lines, level);
    }

    // ---- El resumen en palabras ("Añade 120 bloques y 45 objetos. Cambia cómo se dibujan las entidades. Necesita: ...")
    private static Mod withSummary(Mod m) {
        StringBuilder b = new StringBuilder();
        if (m.library()) {
            b.append(L.f("comfysmonitor.analysis.sum.library", m.dependents().size())).append(' ');
        }
        if (!m.content().isEmpty()) {
            List<String> parts = new ArrayList<>();
            for (Map.Entry<String, Integer> e : m.content().entrySet()) {
                if (parts.size() < 4 && !e.getKey().equals("recipes") && !e.getKey().equals("loot")) {
                    parts.add(e.getValue() + " " + L.get("comfysmonitor.analysis.content." + e.getKey()).toLowerCase(Locale.ROOT));
                }
            }
            if (!parts.isEmpty()) {
                b.append(L.f("comfysmonitor.analysis.sum.adds", join(parts))).append(' ');
            }
        } else if (!m.library()) {
            b.append(L.get("comfysmonitor.analysis.sum.no_content")).append(' ');
        }
        List<String> areas = new ArrayList<>();
        for (String area : m.areas().keySet()) {
            if (areas.size() < 4 && !area.equals("other")) {
                areas.add(L.get("comfysmonitor.analysis.area_phrase." + area));
            }
        }
        if (!areas.isEmpty()) {
            b.append(L.f("comfysmonitor.analysis.sum.changes", join(areas))).append(' ');
        }
        List<String> work = new ArrayList<>();
        for (String hook : new String[] { "server_tick", "client_tick", "frame" }) {
            if (m.hooks().containsKey(hook)) {
                work.add(L.get("comfysmonitor.analysis.hook_phrase." + hook));
            }
        }
        if (!work.isEmpty()) {
            b.append(L.f("comfysmonitor.analysis.sum.works", join(work))).append(' ');
        }
        List<String> needs = new ArrayList<>();
        for (Dep d : m.deps()) {
            if (d.required()) {
                needs.add(d.name());
            }
        }
        if (!needs.isEmpty()) {
            b.append(L.f("comfysmonitor.analysis.sum.needs", String.join(", ", needs))).append(' ');
        }
        if (m.clientOnly()) {
            b.append(L.get("comfysmonitor.analysis.sum.client_only"));
        }
        return new Mod(m.id(), m.name(), m.version(), m.description(), m.authors(), m.license(), m.url(), m.issues(), m.file(), m.jarBytes(), m.sha1(),
                m.clientOnly(), m.library(), m.content(), m.hooks(), m.hookEvents(), m.areas(), m.mixinTargets(), m.mixins(), m.deps(), m.dependents(), m.keybinds(),
                m.configs(), m.commands(), m.channels(), b.toString().trim(), m.perf(), m.online());
    }

    private static String join(List<String> parts) {
        if (parts.size() == 1) {
            return parts.get(0);
        }
        return String.join(", ", parts.subList(0, parts.size() - 1)) + " " + L.get("comfysmonitor.analysis.and") + " " + parts.get(parts.size() - 1);
    }

    // ---- El modpack entero
    private static Overview overview(List<Mod> mods, Map<String, int[]> content) {
        Map<String, Integer> totals = new LinkedHashMap<>();
        for (int i = 0; i < CONTENT.length; i++) {
            int sum = 0;
            for (Map.Entry<String, int[]> e : content.entrySet()) {
                if (!e.getKey().equals("minecraft")) {
                    sum += e.getValue()[i];
                }
            }
            if (sum > 0) {
                totals.put(CONTENT[i], sum);
            }
        }
        Map<String, List<String>> byArea = new LinkedHashMap<>();
        for (String area : AREAS) {
            byArea.put(area, new ArrayList<>());
        }
        List<String> everyTick = new ArrayList<>();
        List<String> everyFrame = new ArrayList<>();
        List<String> unused = new ArrayList<>();
        List<String[]> libraries = new ArrayList<>();
        List<String[]> missing = new ArrayList<>();
        int libs = 0;
        int client = 0;
        long bytes = 0;
        for (Mod m : mods) {
            bytes += m.jarBytes();
            if (m.clientOnly()) {
                client++;
            }
            for (String area : m.areas().keySet()) {
                byArea.get(area).add(m.name());
            }
            if (m.hooks().containsKey("server_tick") || m.hooks().containsKey("client_tick")) {
                everyTick.add(m.name());
            }
            if (m.hooks().containsKey("frame")) {
                everyFrame.add(m.name());
            }
            if (m.library()) {
                libs++;
                libraries.add(new String[] { m.name(), String.valueOf(m.dependents().size()) });
            }
            // Una librería que no usa nadie (ni obligatoria ni opcional): se puede probar a quitar
            if (m.dependents().isEmpty() && (m.library() || (m.content().isEmpty() && m.areas().isEmpty() && m.hooks().isEmpty() && looksLikeLibrary(m.id())))) {
                unused.add(m.name());
            }
            List<String> wants = new ArrayList<>();
            for (Dep d : m.deps()) {
                if (!d.required() && !d.installed()) {
                    wants.add(d.name());
                }
            }
            if (!wants.isEmpty()) {
                missing.add(new String[] { m.name(), String.join(", ", wants) });
            }
        }
        libraries.sort((a, b) -> Integer.compare(Integer.parseInt(b[1]), Integer.parseInt(a[1])));
        byArea.values().removeIf(List::isEmpty);
        return new Overview(mods.size(), libs, client, totals, byArea, everyTick, everyFrame, unused, libraries.subList(0, Math.min(20, libraries.size())),
                missing, bytes);
    }

    private static boolean looksLikeLibrary(String id) {
        return id.endsWith("lib") || id.endsWith("api") || id.contains("library") || id.endsWith("core") || id.contains("_lib") || id.contains("config");
    }

    // ---- Contenido de los registros, por espacio de nombres
    private static Map<String, int[]> countContent() {
        Map<String, int[]> map = new HashMap<>();
        count(map, BuiltInRegistries.BLOCK, 0);
        count(map, BuiltInRegistries.ITEM, 1);
        count(map, BuiltInRegistries.ENTITY_TYPE, 2);
        count(map, BuiltInRegistries.BLOCK_ENTITY_TYPE, 3);
        count(map, BuiltInRegistries.PARTICLE_TYPE, 8);
        count(map, BuiltInRegistries.SOUND_EVENT, 9);
        count(map, BuiltInRegistries.MOB_EFFECT, 11);
        count(map, BuiltInRegistries.MENU, 12);
        count(map, BuiltInRegistries.CREATIVE_MODE_TAB, 13);
        // Los registros "del mundo" (biomas, dimensiones, estructuras...): del servidor de dentro si lo hay; si no, los del cliente
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        RegistryAccess access = server != null ? server.registryAccess() : mc.level != null ? mc.level.registryAccess() : null;
        if (access != null) {
            dynamic(map, access, Registries.BIOME, 4);
            dynamic(map, access, Registries.DIMENSION_TYPE, 5);
            dynamic(map, access, Registries.STRUCTURE, 6);
            dynamic(map, access, Registries.PLACED_FEATURE, 7);
            dynamic(map, access, Registries.ENCHANTMENT, 10);
        }
        if (server != null) {
            try {
                for (var holder : server.getRecipeManager().getRecipes()) {
                    map.computeIfAbsent(holder.id().getNamespace(), k -> new int[CONTENT.length])[14]++;
                }
            } catch (Throwable ignored) {
                // (sin recetas)
            }
            try {
                for (ResourceLocation id : server.reloadableRegistries().getKeys(Registries.LOOT_TABLE)) {
                    map.computeIfAbsent(id.getNamespace(), k -> new int[CONTENT.length])[15]++;
                }
            } catch (Throwable ignored) {
                // (sin tablas de botín)
            }
        }
        return map;
    }

    private static void count(Map<String, int[]> map, Registry<?> registry, int slot) {
        try {
            for (ResourceLocation id : registry.keySet()) {
                map.computeIfAbsent(id.getNamespace(), k -> new int[CONTENT.length])[slot]++;
            }
        } catch (Throwable ignored) {
            // (un registro que no se puede leer)
        }
    }

    private static <T> void dynamic(Map<String, int[]> map, RegistryAccess access, ResourceKey<? extends Registry<T>> key, int slot) {
        try {
            access.registry(key).ifPresent(registry -> count(map, registry, slot));
        } catch (Throwable ignored) {
            // (no está en este mundo)
        }
    }

    // ---- Teclas (por el espacio de nombres de su nombre: "key.mimod.algo" o su categoría "key.categories.mimod")
    private static Map<String, List<String>> keybinds() {
        Map<String, List<String>> map = new HashMap<>();
        try {
            for (KeyMapping key : Minecraft.getInstance().options.keyMappings) {
                String ns = namespaceOf(key.getName());
                if (ns == null) {
                    ns = namespaceOf(key.getCategory().replace("key.categories.", "key."));
                }
                if (ns != null && !ns.equals("minecraft")) {
                    map.computeIfAbsent(ns, k -> new ArrayList<>()).add(L.get(key.getName()) + " (" + key.getTranslatedKeyMessage().getString() + ")");
                }
            }
        } catch (Throwable ignored) {
            // (sin teclas)
        }
        return map;
    }

    private static String namespaceOf(String name) {
        String[] parts = name.split("\\.");
        return parts.length >= 3 && parts[0].equals("key") ? parts[1].toLowerCase(Locale.ROOT) : null;
    }

    private static List<String> configFiles() {
        List<String> out = new ArrayList<>();
        File[] files = FMLPaths.CONFIGDIR.get().toFile().listFiles();
        if (files != null) {
            for (File f : files) {
                out.add(f.getName());
            }
        }
        return out;
    }

    // Los comandos (en un mundo de un jugador): solo sus nombres; el mod se adivina por el nombre
    private static List<String> commands() {
        List<String> out = new ArrayList<>();
        try {
            MinecraftServer server = Minecraft.getInstance().getSingleplayerServer();
            if (server != null) {
                for (var node : server.getCommands().getDispatcher().getRoot().getChildren()) {
                    out.add(node.getName());
                }
            }
        } catch (Throwable ignored) {
            // (sin comandos)
        }
        return out;
    }

    // Los canales de red que se han VISTO pasar (de la pestaña Mundo)
    private static Map<String, List<String>> channels() {
        Map<String, List<String>> map = new HashMap<>();
        for (NetStats.NetRow row : NetStats.view.rows()) {
            if (row.payload()) {
                int colon = row.name().indexOf(':');
                if (colon > 0) {
                    map.computeIfAbsent(row.name().substring(0, colon), k -> new ArrayList<>()).add(row.name());
                }
            }
        }
        return map;
    }

    // ---- La huella SHA-1 de cada .jar (para el caché y para Modrinth): solo se calcula si el archivo cambió
    private static String sha1(Path path, Map<String, String[]> cache) {
        try {
            if (path == null || !Files.isRegularFile(path)) {
                return "";
            }
            String key = path.getFileName().toString();
            long size = Files.size(path);
            long modified = Files.getLastModifiedTime(path).toMillis();
            String[] cached = cache.get(key);
            if (cached != null && cached[0].equals(String.valueOf(size)) && cached[1].equals(String.valueOf(modified))) {
                return cached[2];
            }
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            try (InputStream in = Files.newInputStream(path)) {
                byte[] buffer = new byte[65536];
                int n;
                while ((n = in.read(buffer)) > 0) {
                    digest.update(buffer, 0, n);
                }
            }
            StringBuilder hex = new StringBuilder();
            for (byte b : digest.digest()) {
                hex.append(String.format("%02x", b));
            }
            cache.put(key, new String[] { String.valueOf(size), String.valueOf(modified), hex.toString() });
            return hex.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    private static File cacheFile() {
        return new File(ReportWriter.folder(FMLPaths.GAMEDIR.get().toFile()), "analisis-cache.json");
    }

    private static Map<String, String[]> loadCache() {
        Map<String, String[]> map = new HashMap<>();
        try {
            File f = cacheFile();
            if (!f.exists()) {
                return map;
            }
            JsonObject o = JsonParser.parseString(Files.readString(f.toPath(), StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject jars = o.getAsJsonObject("jars");
            if (jars != null) {
                for (var e : jars.entrySet()) {
                    var a = e.getValue().getAsJsonArray();
                    map.put(e.getKey(), new String[] { a.get(0).getAsString(), a.get(1).getAsString(), a.get(2).getAsString() });
                }
            }
            JsonObject online = o.getAsJsonObject("modrinth");
            if (online != null) {
                for (var e : online.entrySet()) {
                    JsonObject v = e.getValue().getAsJsonObject();
                    List<String> cats = new ArrayList<>();
                    for (var c : v.getAsJsonArray("categories")) {
                        cats.add(c.getAsString());
                    }
                    ONLINE.put(e.getKey(), new Online(v.get("project").getAsString(), v.get("title").getAsString(), v.get("description").getAsString(), cats,
                            v.get("latest").getAsString(), v.get("update").getAsBoolean()));
                }
                if (o.has("modrinthWhen") && o.get("modrinthWhen").getAsLong() > 0) {
                    onlineStatus = L.f("comfysmonitor.analysis.online_cached", new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.ROOT)
                            .format(new Date(o.get("modrinthWhen").getAsLong())));
                }
            }
        } catch (Throwable t) {
            Monitor.LOG.debug("[Comfy's Monitor] Caché del análisis ilegible: {}", t.toString());
        }
        return map;
    }

    static synchronized void saveCache(Map<String, String[]> jars) {
        try {
            File f = cacheFile();
            // (lo de Modrinth que ya hubiera se conserva)
            long when = 0;
            if (f.exists()) {
                try {
                    JsonObject old = JsonParser.parseString(Files.readString(f.toPath(), StandardCharsets.UTF_8)).getAsJsonObject();
                    if (jars == null && old.has("jars")) {
                        jars = new TreeMap<>();
                        for (var e : old.getAsJsonObject("jars").entrySet()) {
                            var a = e.getValue().getAsJsonArray();
                            jars.put(e.getKey(), new String[] { a.get(0).getAsString(), a.get(1).getAsString(), a.get(2).getAsString() });
                        }
                    }
                    when = old.has("modrinthWhen") ? old.get("modrinthWhen").getAsLong() : 0;
                } catch (Throwable ignored) {
                    // (se rehace)
                }
            }
            if (ModrinthLookup.lastWhen > 0) {
                when = ModrinthLookup.lastWhen;
            }
            java.io.StringWriter text = new java.io.StringWriter();
            JsonWriter w = new JsonWriter(text);
            w.setIndent(" ");
            w.beginObject();
            w.name("jars").beginObject();
            if (jars != null) {
                for (var e : new TreeMap<>(jars).entrySet()) {
                    w.name(e.getKey()).beginArray().value(e.getValue()[0]).value(e.getValue()[1]).value(e.getValue()[2]).endArray();
                }
            }
            w.endObject();
            w.name("modrinthWhen").value(when);
            w.name("modrinth").beginObject();
            for (var e : ONLINE.entrySet()) {
                Online on = e.getValue();
                w.name(e.getKey()).beginObject();
                w.name("project").value(on.projectId());
                w.name("title").value(on.title());
                w.name("description").value(on.description());
                w.name("categories").beginArray();
                for (String c : on.categories()) {
                    w.value(c);
                }
                w.endArray();
                w.name("latest").value(on.latest());
                w.name("update").value(on.update());
                w.endObject();
            }
            w.endObject();
            w.endObject();
            w.close();
            SafeFiles.write(f, text.toString());
        } catch (Throwable t) {
            Monitor.LOG.debug("[Comfy's Monitor] No se pudo guardar el caché del análisis: {}", t.toString());
        }
    }

    // ---- Cuando llega lo de Modrinth: se pega a cada mod (sin volver a analizar)
    static void attachOnline() {
        Result r = result;
        if (r == null) {
            return;
        }
        List<Mod> mods = new ArrayList<>();
        for (Mod m : r.mods()) {
            Online on = ONLINE.get(m.sha1());
            mods.add(on == m.online() ? m : new Mod(m.id(), m.name(), m.version(), m.description(), m.authors(), m.license(), m.url(), m.issues(), m.file(),
                    m.jarBytes(), m.sha1(), m.clientOnly(), m.library(), m.content(), m.hooks(), m.hookEvents(), m.areas(), m.mixinTargets(), m.mixins(), m.deps(),
                    m.dependents(), m.keybinds(), m.configs(), m.commands(), m.channels(), m.summary(), m.perf(), on));
        }
        result = new Result(r.builtMs(), r.tookMs(), List.copyOf(mods), r.overview(), onlineStatus);
        saveCache(null);
    }

    // =====================================================================================================================
    // EXPORTAR EL MAPA DEL MODPACK (.txt para leer y .json para programas)
    public static volatile String lastExport;

    public static void exportAsync() {
        Result r = result;
        if (r == null) {
            return;
        }
        Thread t = new Thread(() -> {
            try {
                File dir = ReportWriter.folder(FMLPaths.GAMEDIR.get().toFile());
                String stamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(new Date());
                File txt = new File(dir, "mapa-modpack-" + stamp + ".txt");
                SafeFiles.write(txt, ModAnalysisExport.text(r));
                SafeFiles.write(new File(dir, "mapa-modpack-" + stamp + ".json"), ModAnalysisExport.json(r));
                lastExport = txt.toPath().toAbsolutePath().normalize().toString();
                Monitor.LOG.info("[Comfy's Monitor] Mapa del modpack guardado: {}", txt.getName());
            } catch (Throwable e) {
                lastExport = "!" + e;
            }
        }, "Comfy's Monitor exportar mapa");
        t.setDaemon(true);
        t.start();
    }
}
