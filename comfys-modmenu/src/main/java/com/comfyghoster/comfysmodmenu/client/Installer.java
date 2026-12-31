package com.comfyghoster.comfysmodmenu.client;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipFile;

import org.apache.maven.artifact.versioning.ArtifactVersion;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.apache.maven.artifact.versioning.InvalidVersionSpecificationException;
import org.apache.maven.artifact.versioning.VersionRange;

import com.comfyghoster.comfysmodmenu.ComfysModMenu;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModInfo;

// INSTALAR UN MOD DE LA TIENDA, paso a paso y solo cuando el jugador lo pide:
//  1) PLANNING     se busca su versión más reciente para NeoForge y este Minecraft, y los mods obligatorios que faltan
//  2) CONFIRM      la pantalla enseña los archivos y su tamaño; no se descarga nada hasta que el jugador acepta
//  3) DOWNLOADING  se descargan (solo de cdn.modrinth.com) a una carpeta aparte y se comprueba su tamaño y su huella SHA-512
//  4) CHECKING     se lee qué necesita cada .jar: si al juego le faltaría algo para arrancar, NO se instala y se explica
//  5) DONE         solo entonces pasan TODOS a la carpeta de mods (si uno falla, no pasa ninguno). Se cargan al reiniciar
// Los paquetes (de recursos, de datos y shaders) van igual, pero son un .zip suelto que se guarda en su carpeta y no piden reiniciar.
// Hasta reiniciar se puede deshacer. Nunca se pisa ni se borra un archivo que no haya puesto esta tienda en esta misma partida
final class Installer {
    enum Phase {
        IDLE, PLANNING, CONFIRM, DOWNLOADING, CHECKING, DONE, ERROR
    }

    enum State {
        AVAILABLE, INSTALLED, DISABLED, NEXT_START
    }

    record Item(String projectId, String title, String version, String type, String fileName, String url, long size, String sha512, boolean main) {
    }

    // "kind" = qué es, "world" = el mundo de un paquete de datos, "also" = lo que un paquete pide tener además
    record Job(Phase phase, String title, List<Item> items, Component error, Filters.Kind kind, String world, List<String> also) {
        Job to(Phase next, List<Item> newItems, Component newError, List<String> newAlso) {
            return new Job(next, title, newItems, newError, kind, world, newAlso);
        }

        Job to(Phase next) {
            return to(next, items, error, also);
        }

        long totalSize() {
            return items.stream().mapToLong(Item::size).sum();
        }
    }

    // Un archivo puesto en esta partida
    private static final class Added {
        final Item item;
        final Path file;
        final JarInfo info;
        boolean main;

        Added(Item item, Path file, JarInfo info) {
            this.item = item;
            this.file = file;
            this.info = info;
            this.main = item.main();
        }
    }

    // Algo que impide instalar, con el texto para el jugador
    private static final class Problem extends Exception {
        final transient Component text;

        Problem(String key, Object... args) {
            super(key);
            this.text = Component.translatable("comfysmodmenu.shop.error." + key, args);
        }
    }

    private static final Job IDLE = new Job(Phase.IDLE, "", List.of(), null, Filters.Kind.MOD, "", List.of());
    private static final int MAX_FILES = 40;
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "Comfy's Mod Menu: shop install");
        thread.setDaemon(true);
        return thread;
    });

    private static volatile Job job = IDLE;
    private static volatile long downloaded;
    // La carpeta donde irá el paquete de este trabajo
    private static volatile Path target;
    // El freno del trabajo en marcha: cada uno tiene el suyo, así cancelar uno y empezar otro no los mezcla
    private static volatile AtomicBoolean stop = new AtomicBoolean();
    // Los proyectos de Modrinth que ya están en la carpeta de mods (encendidos y desactivados) al abrir el juego
    private static volatile Set<String> present = Set.of();
    private static volatile Set<String> disabled = Set.of();
    private static final Map<String, Added> ADDED = new ConcurrentHashMap<>();

    private Installer() {
    }

    static Job job() {
        return job;
    }

    static float progress() {
        long total = job.totalSize();
        return total <= 0 ? 0.0f : Math.min(1.0f, downloaded / (float) total);
    }

    static boolean busy() {
        Phase p = job.phase();
        return p == Phase.PLANNING || p == Phase.DOWNLOADING || p == Phase.CHECKING;
    }

    // Cuántos mods de la tienda se cargarán al reiniciar
    static int count() {
        return (int) ADDED.values().stream().filter(a -> a.main).count();
    }

    // (un paquete de datos va por mundos: siempre se puede poner en otro)
    static State state(Shop.Entry entry) {
        return entry.kind() == Filters.Kind.DATAPACK ? State.AVAILABLE : state(entry.id());
    }

    static State state(String projectId) {
        return ADDED.containsKey(projectId) ? State.NEXT_START : present.contains(projectId) ? State.INSTALLED
                : disabled.contains(projectId) ? State.DISABLED : State.AVAILABLE;
    }

    // ---- Qué hay ya en la carpeta de mods (por la huella de cada archivo)

    static Set<String> present() {
        return present;
    }

    // after = qué hacer después, haya ido bien o no
    static void scan(Runnable after) {
        WORKER.execute(() -> {
            try {
                Set<String> on = installed();
                Set<String> off = projectsOf(ModToggle.modsDir(), "*.jar.disabled");
                present = on;
                disabled = off;
            } catch (Exception e) {
                // (sin conexión: se vuelve a mirar antes de instalar)
                ComfysModMenu.LOGGER.debug("Comfy's Mod Menu: could not match the installed mods with Modrinth", e);
            }
            after.run();
        });
    }

    // Los mods encendidos, los paquetes de recursos y los shaders
    private static Set<String> installed() throws Exception {
        Set<String> out = new HashSet<>(projectsOf(ModToggle.modsDir(), "*.jar"));
        out.addAll(projectsOf(folder(Filters.Kind.RESOURCEPACK), "*.zip"));
        out.addAll(projectsOf(folder(Filters.Kind.SHADER), "*.zip"));
        return out;
    }

    // Dónde se guarda cada cosa (los paquetes de datos, dentro de su mundo)
    private static Path folder(Filters.Kind kind) {
        Path game = Minecraft.getInstance().gameDirectory.toPath().toAbsolutePath().normalize();
        return switch (kind) {
            case RESOURCEPACK -> game.resolve("resourcepacks");
            case SHADER -> game.resolve("shaderpacks");
            default -> ModToggle.modsDir();
        };
    }

    private static Set<String> projectsOf(Path folder, String glob) throws Exception {
        JsonArray hashes = new JsonArray();
        if (!Files.isDirectory(folder)) {
            return Set.of();
        }
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, glob)) {
            for (Path file : files) {
                String hash = Modrinth.hash(file);
                if (hash != null) {
                    hashes.add(hash);
                }
            }
        }
        Set<String> out = new HashSet<>();
        if (!hashes.isEmpty()) {
            JsonObject body = new JsonObject();
            body.add("hashes", hashes);
            body.addProperty("algorithm", "sha1");
            for (Map.Entry<String, JsonElement> e : Modrinth.postJson(Modrinth.API + "/version_files", body.toString()).getAsJsonObject().entrySet()) {
                out.add(Modrinth.str(e.getValue().getAsJsonObject(), "project_id"));
            }
        }
        return out;
    }

    // ---- 1) Preparar

    // world = la carpeta del mundo, solo para los paquetes de datos
    static void plan(Shop.Entry entry, Path world) {
        if (busy()) {
            return;
        }
        AtomicBoolean cancelled = new AtomicBoolean();
        stop = cancelled;
        Job start = new Job(Phase.PLANNING, entry.title(), List.of(), null, entry.kind(), world == null ? "" : world.getFileName().toString(),
                List.of());
        target = world == null ? folder(entry.kind()) : world.resolve("datapacks");
        job = start;
        WORKER.execute(() -> {
            try {
                present = installed();
                disabled = projectsOf(ModToggle.modsDir(), "*.jar.disabled");
                List<String> also = new ArrayList<>();
                List<Item> items = entry.kind() == Filters.Kind.MOD ? resolve(entry) : pack(entry, also);
                finish(cancelled, start.to(Phase.CONFIRM, items, null, List.copyOf(also)));
            } catch (Exception e) {
                fail(cancelled, start, e);
            }
        });
    }

    // Un paquete: solo su archivo. Lo que pide además se enseña en el aviso
    private static List<Item> pack(Shop.Entry entry, List<String> also) throws Exception {
        if (state(entry) != State.AVAILABLE) {
            throw new Problem("already", entry.title());
        }
        JsonObject version = newest(entry.id(), entry.kind());
        if (version == null) {
            throw new Problem("no_version_pack", entry.title(), Shop.gameVersion());
        }
        for (JsonElement e : version.getAsJsonArray("dependencies")) {
            String id = Modrinth.str(e.getAsJsonObject(), "project_id");
            if ("required".equals(Modrinth.str(e.getAsJsonObject(), "dependency_type")) && id != null && state(id) == State.AVAILABLE && also.size() < 4) {
                also.add(title(id));
            }
        }
        return List.of(item(version, entry.title(), true, entry.kind()));
    }

    private static List<Item> resolve(Shop.Entry entry) throws Exception {
        if (state(entry.id()) != State.AVAILABLE) {
            throw new Problem("already", entry.title());
        }
        Map<String, Item> items = new LinkedHashMap<>();
        Deque<JsonObject> pending = new ArrayDeque<>();
        JsonObject main = newest(entry.id(), Filters.Kind.MOD);
        if (main == null) {
            throw new Problem("no_version", entry.title(), Shop.gameVersion());
        }
        items.put(entry.id(), item(main, entry.title(), true, Filters.Kind.MOD));
        pending.add(main);
        while (!pending.isEmpty()) {
            JsonObject version = pending.poll();
            for (JsonElement e : version.getAsJsonArray("dependencies")) {
                JsonObject dependency = e.getAsJsonObject();
                String type = Modrinth.str(dependency, "dependency_type");
                String id = Modrinth.str(dependency, "project_id");
                String exact = Modrinth.str(dependency, "version_id");
                if ("incompatible".equals(type) && id != null && exact == null && (state(id) == State.INSTALLED || state(id) == State.NEXT_START)) {
                    throw new Problem("incompatible", entry.title(), title(id));
                }
                if (!"required".equals(type) || id == null && exact == null) {
                    continue;
                }
                // (piden una versión concreta: sirve si es para este juego; si no, la más reciente)
                JsonObject wanted = exact == null ? null : Modrinth.getJson(Modrinth.API + "/version/" + Shop.encode(exact)).getAsJsonObject();
                if (id == null) {
                    id = Modrinth.str(wanted, "project_id");
                }
                if (items.containsKey(id) || state(id) == State.INSTALLED || state(id) == State.NEXT_START) {
                    continue;
                }
                if (state(id) == State.DISABLED) {
                    throw new Problem("needs_disabled", entry.title(), title(id));
                }
                if (wanted == null || !fits(wanted, Filters.Kind.MOD)) {
                    wanted = newest(id, Filters.Kind.MOD);
                }
                String title = title(id);
                if (wanted == null) {
                    throw new Problem("no_version", title, Shop.gameVersion());
                }
                if (items.size() >= MAX_FILES) {
                    throw new Problem("too_many", entry.title());
                }
                items.put(id, item(wanted, title, false, Filters.Kind.MOD));
                pending.add(wanted);
            }
        }
        return List.copyOf(items.values());
    }

    private static String title(String projectId) throws Exception {
        String title = Modrinth.str(Modrinth.getJson(Modrinth.API + "/project/" + Shop.encode(projectId)).getAsJsonObject(), "title");
        return title == null ? projectId : title;
    }

    private static List<String> loaders(Filters.Kind kind) {
        return switch (kind) {
            case DATAPACK -> List.of("datapack");
            case RESOURCEPACK -> List.of("minecraft");
            case SHADER -> List.of("iris", "optifine");
            default -> List.of("neoforge");
        };
    }

    private static boolean fits(JsonObject version, Filters.Kind kind) {
        return loaders(kind).stream().anyMatch(l -> has(version, "loaders", l)) && has(version, "game_versions", Shop.gameVersion());
    }

    static boolean has(JsonObject version, String key, String wanted) {
        for (JsonElement e : version.getAsJsonArray(key)) {
            if (e.getAsString().equals(wanted)) {
                return true;
            }
        }
        return false;
    }

    // La versión más reciente para NeoForge y este Minecraft: mejor una estable; si no hay, beta; y si no, alfa. null = ninguna
    private static JsonObject newest(String projectId, Filters.Kind kind) throws Exception {
        JsonArray versions = Modrinth.getJson(Modrinth.API + "/project/" + Shop.encode(projectId) + "/version?include_changelog=false&loaders="
                + Shop.encode("[\"" + String.join("\",\"", loaders(kind)) + "\"]") + "&game_versions=" + Shop.encode("[\"" + Shop.gameVersion() + "\"]")).getAsJsonArray();
        JsonObject best = null;
        for (JsonElement e : versions) {
            JsonObject version = e.getAsJsonObject();
            if (fits(version, kind) && (best == null || rank(version) > rank(best) || rank(version) == rank(best)
                    && String.valueOf(Modrinth.str(version, "date_published")).compareTo(String.valueOf(Modrinth.str(best, "date_published"))) > 0)) {
                best = version;
            }
        }
        return best;
    }

    private static int rank(JsonObject version) {
        String type = Modrinth.str(version, "version_type");
        return "release".equals(type) ? 2 : "beta".equals(type) ? 1 : 0;
    }

    // El archivo principal de una versión. Lo que venga raro (otro sitio web, un nombre con carpetas, sin huella) no se acepta
    private static Item item(JsonObject version, String title, boolean main, Filters.Kind kind) throws Problem {
        JsonObject file = null;
        for (JsonElement e : version.getAsJsonArray("files")) {
            JsonObject f = e.getAsJsonObject();
            if (file == null || f.get("primary").getAsBoolean()) {
                file = f;
            }
        }
        if (file == null) {
            throw new Problem("bad_file", title);
        }
        String name = String.valueOf(Modrinth.str(file, "filename"));
        String url = String.valueOf(Modrinth.str(file, "url"));
        String sha512 = Modrinth.str(file.getAsJsonObject("hashes"), "sha512");
        if (!name.matches("[^\\\\/:*?\"<>|\\p{Cntrl}]{1,200}\\." + (kind == Filters.Kind.MOD ? "jar" : "zip")) || !Modrinth.isCdn(url) || sha512 == null || sha512.length() != 128) {
            throw new Problem("bad_file", title);
        }
        return new Item(Modrinth.str(version, "project_id"), title, String.valueOf(Modrinth.str(version, "version_number")),
                String.valueOf(Modrinth.str(version, "version_type")), name, url, file.get("size").getAsLong(), sha512, main);
    }

    // ---- 2) El jugador acepta o cancela

    static void confirm() {
        Job plan = job;
        if (plan.phase() != Phase.CONFIRM) {
            return;
        }
        downloaded = 0;
        job = plan.to(Phase.DOWNLOADING);
        AtomicBoolean cancelled = stop;
        WORKER.execute(() -> install(plan, cancelled));
    }

    // Cierra el aviso; si estaba preparando o descargando, lo para
    static void dismiss() {
        stop.set(true);
        job = IDLE;
    }

    // ---- 3, 4 y 5) Descargar, comprobar y poner en la carpeta de mods

    private static void install(Job plan, AtomicBoolean cancelled) {
        Path folder = Minecraft.getInstance().gameDirectory.toPath().toAbsolutePath().normalize().resolve("comfysmodmenu").resolve("downloads");
        Map<Item, Path> files = new LinkedHashMap<>();
        List<Path> placed = new ArrayList<>();
        try {
            Files.createDirectories(folder);
            for (Item item : plan.items()) {
                Path part = folder.resolve(item.sha512().substring(0, 24) + ".part");
                files.put(item, part);
                download(item, part, cancelled);
            }
            if (cancelled.get()) {
                return;
            }
            finish(cancelled, plan.to(Phase.CHECKING));
            if (plan.kind() != Filters.Kind.MOD) {
                placePack(plan, files, cancelled);
                return;
            }
            Map<Item, JarInfo> infos = new LinkedHashMap<>();
            for (Map.Entry<Item, Path> e : files.entrySet()) {
                infos.put(e.getKey(), JarInfo.read(e.getValue()));
            }
            check(plan.title(), infos);
            List<Added> added = new ArrayList<>();
            for (Map.Entry<Item, JarInfo> e : infos.entrySet()) {
                if (cancelled.get()) {
                    break;
                }
                Path target = ModToggle.modsDir().resolve(e.getKey().fileName());
                if (Files.exists(target)) {
                    throw new Problem("file_exists", e.getKey().fileName());
                }
                Files.move(files.get(e.getKey()), target);
                placed.add(target);
                added.add(new Added(e.getKey(), target, e.getValue()));
            }
            if (cancelled.get()) {
                remove(placed);
                return;
            }
            added.forEach(a -> ADDED.put(a.item.projectId(), a));
            placed.clear();
            ComfysModMenu.LOGGER.info("Comfy's Mod Menu: installed from Modrinth, they load on the next start: {}",
                    added.stream().map(a -> a.item.fileName()).toList());
            finish(cancelled, plan.to(Phase.DONE, infos.keySet().stream().toList(), null, List.of()));
        } catch (Exception e) {
            remove(placed);
            fail(cancelled, plan, e);
        } finally {
            remove(files.values());
        }
    }

    // Un paquete tiene que llevar dentro lo que dice ser; entonces pasa a su carpeta
    private static void placePack(Job plan, Map<Item, Path> files, AtomicBoolean cancelled) throws Exception {
        Item item = plan.items().get(0);
        Path part = files.get(item);
        try (ZipFile zip = new ZipFile(part.toFile())) {
            boolean good = plan.kind() == Filters.Kind.SHADER ? zip.stream().anyMatch(e -> e.getName().matches("(.*/)?shaders/.*"))
                    : zip.getEntry("pack.mcmeta") != null;
            if (!good) {
                throw new Problem("bad_file", item.title());
            }
        }
        Path folder = target;
        Path file = folder.resolve(item.fileName());
        if (Files.exists(file)) {
            throw new Problem("file_exists", item.fileName());
        }
        if (cancelled.get()) {
            return;
        }
        Files.createDirectories(folder);
        Files.move(part, file);
        if (plan.kind() != Filters.Kind.DATAPACK) {
            Set<String> now = new HashSet<>(present);
            now.add(item.projectId());
            present = now;
        }
        ComfysModMenu.LOGGER.info("Comfy's Mod Menu: saved {} from Modrinth in {}", item.fileName(), folder.getFileName());
        finish(cancelled, plan.to(Phase.DONE));
    }

    private static void download(Item item, Path part, AtomicBoolean cancelled) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-512");
        long read = 0;
        try (InputStream in = Modrinth.open(item.url()); OutputStream out = Files.newOutputStream(part)) {
            byte[] buffer = new byte[65536];
            int n;
            while (!cancelled.get() && (n = in.read(buffer)) > 0) {
                read += n;
                if (read > item.size()) {
                    throw new Problem("corrupt", item.title());
                }
                digest.update(buffer, 0, n);
                out.write(buffer, 0, n);
                downloaded += n;
            }
        }
        if (!cancelled.get() && (read != item.size() || !HexFormat.of().formatHex(digest.digest()).equalsIgnoreCase(item.sha512()))) {
            throw new Problem("corrupt", item.title());
        }
    }

    // ¿Arrancaría el juego con estos archivos? Es la misma cuenta que hace NeoForge al abrirse. Quita de la lista las librerías que ya estén
    private static void check(String title, Map<Item, JarInfo> infos) throws Problem {
        Map<String, ArtifactVersion> mods = new HashMap<>();
        Map<String, String> names = new HashMap<>();
        for (IModInfo mod : ModList.get().getMods()) {
            if (ModToggle.isOn(mod)) {
                mods.put(mod.getModId(), mod.getVersion());
                names.put(mod.getModId(), mod.getDisplayName());
            }
        }
        for (Added a : ADDED.values()) {
            a.info.bundled().forEach((id, v) -> mods.putIfAbsent(id, new DefaultArtifactVersion(v)));
            a.info.mods().forEach((id, v) -> {
                mods.put(id, new DefaultArtifactVersion(v));
                names.put(id, a.item.title());
            });
        }
        // El mismo mod, instalado con otro archivo (por ejemplo, bajado de CurseForge): dos copias no dejan arrancar
        infos.entrySet().removeIf(e -> !e.getKey().main() && !e.getValue().mods().isEmpty() && mods.keySet().containsAll(e.getValue().mods().keySet()));
        for (Map.Entry<Item, JarInfo> e : infos.entrySet()) {
            for (String id : e.getValue().mods().keySet()) {
                boolean ownFile = ModList.get().getModContainerById(id).map(c -> ModToggle.jarOf(c.getModInfo()) != null).orElse(false);
                if (ownFile || ADDED.values().stream().anyMatch(a -> a.info.mods().containsKey(id))) {
                    throw new Problem("already", names.getOrDefault(id, id));
                }
            }
        }
        Set<String> fresh = new HashSet<>();
        for (Map.Entry<Item, JarInfo> e : infos.entrySet()) {
            e.getValue().bundled().forEach((id, v) -> mods.putIfAbsent(id, new DefaultArtifactVersion(v)));
            e.getValue().mods().forEach((id, v) -> {
                mods.put(id, new DefaultArtifactVersion(v));
                names.put(id, e.getKey().title());
                fresh.add(id);
            });
        }
        for (Map.Entry<Item, JarInfo> e : infos.entrySet()) {
            for (JarInfo.Need need : e.getValue().needs()) {
                ArtifactVersion have = mods.get(need.modId());
                String name = names.getOrDefault(need.modId(), need.modId());
                boolean match = have != null && inRange(need.range(), have);
                if (need.required() && have == null) {
                    throw new Problem("missing", e.getKey().title(), name);
                }
                if (need.required() && !match) {
                    throw new Problem("wrong_version", e.getKey().title(), name, need.range(), have.toString());
                }
                if (!need.required() && match) {
                    throw new Problem("incompatible", e.getKey().title(), name);
                }
            }
        }
        // Y al revés: los que ya tienes que digan que no van con uno de los nuevos
        for (IModInfo mod : ModList.get().getMods()) {
            for (IModInfo.ModVersion rule : mod.getDependencies()) {
                if (rule.getType() == IModInfo.DependencyType.INCOMPATIBLE && fresh.contains(rule.getModId()) && ModToggle.isOn(mod)
                        && rule.getVersionRange().containsVersion(mods.get(rule.getModId()))) {
                    throw new Problem("incompatible", title, mod.getDisplayName());
                }
            }
        }
    }

    private static boolean inRange(String range, ArtifactVersion version) {
        if (range.isBlank() || version.toString().isBlank()) {
            return true;
        }
        try {
            return VersionRange.createFromVersionSpec(range).containsVersion(version);
        } catch (InvalidVersionSpecificationException e) {
            return true;
        }
    }

    // ---- Deshacer lo instalado en esta partida (aún no está cargado: su archivo se puede quitar)

    static void undo(String projectId) {
        Added target = ADDED.get(projectId);
        if (target == null || busy()) {
            return;
        }
        target.main = false;
        // Se quitan los que ya no hacen falta a nadie: él y las librerías que trajo
        boolean again = true;
        while (again) {
            again = false;
            for (Added a : List.copyOf(ADDED.values())) {
                if (!a.main && ADDED.values().stream().noneMatch(other -> other != a && other.info.needs().stream()
                        .anyMatch(n -> n.required() && a.info.mods().containsKey(n.modId())))) {
                    remove(List.of(a.file));
                    ADDED.remove(a.item.projectId());
                    Set<String> left = new HashSet<>(present);
                    left.remove(a.item.projectId());
                    present = left;
                    again = true;
                }
            }
        }
    }

    private static void remove(Iterable<Path> files) {
        for (Path file : files) {
            try {
                Files.deleteIfExists(file);
            } catch (IOException e) {
                ComfysModMenu.LOGGER.warn("Comfy's Mod Menu: could not remove {}", file, e);
            }
        }
    }

    // ---- Final: si mientras tanto se canceló, no se enseña nada

    private static void finish(AtomicBoolean cancelled, Job result) {
        if (!cancelled.get()) {
            job = result;
        }
    }

    private static void fail(AtomicBoolean cancelled, Job from, Exception e) {
        ComfysModMenu.LOGGER.info("Comfy's Mod Menu: {} was not installed ({})", from.title(), e.toString());
        finish(cancelled, from.to(Phase.ERROR, List.of(),
                e instanceof Problem p ? p.text : Component.translatable("comfysmodmenu.shop.error.network"), List.of()));
    }
}
