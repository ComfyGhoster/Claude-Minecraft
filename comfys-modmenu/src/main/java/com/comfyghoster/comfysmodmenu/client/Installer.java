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
import net.neoforged.fml.loading.VersionSupportMatrix;
import net.neoforged.neoforgespi.language.IModInfo;

// INSTALAR UN MOD DE LA TIENDA, paso a paso y solo cuando el jugador lo pide:
//  1) PLANNING     se busca su versión más reciente para NeoForge y este Minecraft, y los mods obligatorios que faltan
//  2) CONFIRM      la pantalla enseña los archivos y su tamaño; no se descarga nada hasta que el jugador acepta
//  3) DOWNLOADING  se descargan (solo de cdn.modrinth.com) a una carpeta aparte y se comprueba su tamaño y su huella SHA-512
//  4) CHECKING     se lee qué necesita cada .jar: si al juego le faltaría algo para arrancar, NO se instala y se explica
//  5) DONE         solo entonces pasan TODOS a la carpeta de mods (si uno falla, no pasa ninguno). Se cargan al reiniciar
// Los paquetes (de recursos, de datos y shaders) van igual, pero son un .zip suelto que se guarda en su carpeta y no piden reiniciar.
// ACTUALIZAR un mod sigue los mismos pasos, pero su archivo está en uso: la versión nueva espera en una carpeta aparte y se cambia por la vieja
// AL CERRAR el juego (ApplyAfterExit). La vieja se guarda en comfysmodmenu/old-versions. Si otro mod tiene que cambiar a la vez para que el
// juego arranque (por ejemplo, Sodium e Iris), se vuelve a CONFIRM con los dos. Al bajar
// un mod de versión bajan también sus dependencias, a la de aquella época. Lo mismo al instalar uno de la tienda que pide otra versión.
// Hasta reiniciar se puede deshacer. Nunca se pisa ni se borra un archivo que no haya puesto esta tienda en esta misma partida
final class Installer {
    enum Phase {
        IDLE, PLANNING, CONFIRM, DOWNLOADING, CHECKING, DONE, ERROR
    }

    enum State {
        AVAILABLE, INSTALLED, DISABLED, NEXT_START
    }

    // "replaces" = el .jar que cambia (null = es nuevo); "older" = es una versión más vieja que la que hay
    record Item(String projectId, String title, String version, String type, String fileName, String url, long size, String sha512, boolean main,
            Path replaces, String versionId, boolean older) {
    }

    // "kind" = qué es, "world" = el mundo de un paquete de datos, "also" = lo que un paquete pide tener además (al cambiar un mod, avisos ya
    // escritos)
    record Job(Phase phase, String title, List<Item> items, Component error, Filters.Kind kind, String world, List<String> also) {
        Job to(Phase next, List<Item> newItems, Component newError, List<String> newAlso) {
            return new Job(next, title, newItems, newError, kind, world, newAlso);
        }

        Job to(Phase next) {
            return to(next, items, error, also);
        }

        // ¿Es cambiar un mod que ya se tiene? (el primero es siempre el que se pidió)
        boolean update() {
            return !items.isEmpty() && items.get(0).replaces() != null;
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
        // Lo que se aceptó a la vez
        final Job batch;
        boolean main;

        Added(Item item, Path file, JarInfo info, Job batch) {
            this.batch = batch;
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

    // Otros mods que hay que cambiar a la vez: su archivo y la versión que les toca
    private static final class Together extends Exception {
        final transient Map<Path, String> wanted;

        Together(Map<Path, String> wanted) {
            super("must change together: " + wanted);
            this.wanted = wanted;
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
    // Lo mismo, con el archivo y la versión de cada uno (solo los .jar encendidos)
    private record Have(Path jar, String versionId, String published, JsonArray dependencies) {
    }

    private static volatile Map<String, Have> owned = Map.of();
    private static final Map<String, Added> ADDED = new ConcurrentHashMap<>();
    // Las actualizaciones descargadas que se pondrán al cerrar el juego
    private static final Map<String, Added> STAGED = new ConcurrentHashMap<>();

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
                Set<String> off = projectsOf(ModToggle.modsDir(), "*.jar.disabled").keySet();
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
        owned = projectsOf(ModToggle.modsDir(), "*.jar");
        Set<String> out = new HashSet<>(owned.keySet());
        out.addAll(projectsOf(folder(Filters.Kind.RESOURCEPACK), "*.zip").keySet());
        out.addAll(projectsOf(folder(Filters.Kind.SHADER), "*.zip").keySet());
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

    private static Map<String, Have> projectsOf(Path folder, String glob) throws Exception {
        JsonArray hashes = new JsonArray();
        Map<String, Path> files = new HashMap<>();
        if (!Files.isDirectory(folder)) {
            return Map.of();
        }
        try (DirectoryStream<Path> found = Files.newDirectoryStream(folder, glob)) {
            for (Path file : found) {
                String hash = Modrinth.hash(file);
                if (hash != null) {
                    hashes.add(hash);
                    files.put(hash, file.toAbsolutePath().normalize());
                }
            }
        }
        Map<String, Have> out = new HashMap<>();
        if (!hashes.isEmpty()) {
            JsonObject body = new JsonObject();
            body.add("hashes", hashes);
            body.addProperty("algorithm", "sha1");
            for (Map.Entry<String, JsonElement> e : Modrinth.postJson(Modrinth.API + "/version_files", body.toString()).getAsJsonObject().entrySet()) {
                JsonObject version = e.getValue().getAsJsonObject();
                out.put(Modrinth.str(version, "project_id"),
                        new Have(files.get(e.getKey()), Modrinth.str(version, "id"), Modrinth.str(version, "date_published"),
                                version.getAsJsonArray("dependencies")));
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
                disabled = projectsOf(ModToggle.modsDir(), "*.jar.disabled").keySet();
                List<String> also = new ArrayList<>();
                List<Item> items = entry.kind() == Filters.Kind.MOD ? resolve(entry, also) : pack(entry, also);
                finish(cancelled, start.to(Phase.CONFIRM, items, null, List.copyOf(also)));
            } catch (Exception e) {
                fail(cancelled, start, e);
            }
        });
    }

    // ---- Actualizar un mod de la lista

    // ¿Se puede desde aquí? Su archivo tiene que ser un .jar de la carpeta de mods, encendido y que no lleve esta misma lista
    static boolean canChange(ModEntry entry) {
        return entry.loaded() && ModToggle.canToggle(entry.info) && ModToggle.isOn(entry.info);
    }

    static boolean canUpdate(ModEntry entry) {
        return canChange(entry) && Updates.of(entry) != null;
    }

    // La versión ya descargada que espera a que se cierre el juego (su id en Modrinth), o null
    static String stagedVersion(ModEntry entry) {
        Added added = STAGED.isEmpty() || !entry.loaded() ? null : stagedFor(ModToggle.jarOf(entry.info));
        return added == null ? null : added.item.versionId();
    }

    static boolean staged(ModEntry entry) {
        return stagedVersion(entry) != null;
    }

    private static Added stagedFor(Path jar) {
        return jar == null ? null : STAGED.values().stream().filter(a -> a.item.replaces().equals(jar)).findFirst().orElse(null);
    }

    static int stagedCount() {
        return STAGED.size();
    }

    static void planUpdate(ModEntry entry) {
        Updates.Update update = Updates.of(entry);
        if (update != null) {
            planVersion(entry, update.newId());
        }
    }

    // Cambiar un mod a otra de sus versiones, más nueva o más vieja
    static void planVersion(ModEntry entry, String versionId) {
        if (busy() || staged(entry) || !canChange(entry)) {
            return;
        }
        AtomicBoolean cancelled = new AtomicBoolean();
        stop = cancelled;
        Job start = new Job(Phase.PLANNING, entry.name, List.of(), null, Filters.Kind.MOD, "", List.of());
        job = start;
        Path jar = ModToggle.jarOf(entry.info);
        WORKER.execute(() -> {
            try {
                present = installed();
                disabled = projectsOf(ModToggle.modsDir(), "*.jar.disabled").keySet();
                List<String> notes = new ArrayList<>();
                List<Item> items = resolveChanges(new LinkedHashMap<>(), Map.of(jar, versionId), true, notes);
                finish(cancelled, start.to(Phase.CONFIRM, items, null, List.copyOf(notes)));
            } catch (Exception e) {
                fail(cancelled, start, e);
            }
        });
    }

    // wanted = cada archivo que se cambia y la versión que se quiere; asked = lo pidió el jugador (si no, acompañan a otro: se avisa); notes =
    // los avisos para el jugador; items = lo que ya estaba decidido (se queda como está)
    private static List<Item> resolveChanges(Map<String, Item> items, Map<Path, String> wanted, boolean asked, List<String> notes)
            throws Exception {
        Deque<JsonObject> pending = new ArrayDeque<>();
        String root = "";
        for (Map.Entry<Path, String> e : wanted.entrySet()) {
            root = nameOf(e.getKey());
            JsonObject version = Modrinth.getJson(Modrinth.API + "/version/" + Shop.encode(e.getValue())).getAsJsonObject();
            if (!fits(version, Filters.Kind.MOD)) {
                throw new Problem("no_version", root, Shop.gameVersion());
            }
            Have have = owned.values().stream().filter(h -> h.jar().equals(e.getKey())).findFirst().orElse(null);
            boolean older = have != null && Updates.newer(have.published(), Modrinth.str(version, "date_published"));
            items.put(Modrinth.str(version, "project_id"), item(version, root, true, Filters.Kind.MOD, e.getKey(), older));
            pending.add(version);
            if (!asked) {
                notes.add(alongside(e.getKey(), version, older));
            } else if (older) {
                notes.add(say("older", root));
            }
        }
        do {
            addNeeds(root, items, pending, notes);
            lowerUsers(items, pending, notes);
        } while (!pending.isEmpty());
        return List.copyOf(items.values());
    }

    // Lo contrario de matchNeed: los mods que tienes hechos para una versión más nueva (según su página) de uno que baja, bajan con él a la suya
    // de aquella fecha. Por ejemplo, el Iris nuevo no funciona con el Sodium viejo, y eso su archivo no lo dice
    private static void lowerUsers(Map<String, Item> items, Deque<JsonObject> pending, List<String> notes) throws Exception {
        for (Item lowered : List.copyOf(items.values())) {
            if (!lowered.older()) {
                continue;
            }
            String date = null;
            for (Map.Entry<String, Have> e : owned.entrySet()) {
                IModInfo mod = items.containsKey(e.getKey()) ? null : modOf(e.getValue().jar());
                if (mod == null) {
                    continue;
                }
                for (JsonElement d : e.getValue().dependencies()) {
                    JsonObject dependency = d.getAsJsonObject();
                    String exact = Modrinth.str(dependency, "version_id");
                    if (exact == null || !"required".equals(Modrinth.str(dependency, "dependency_type"))
                            || !lowered.projectId().equals(Modrinth.str(dependency, "project_id"))) {
                        continue;
                    }
                    if (date == null) {
                        date = published(lowered.versionId());
                    }
                    JsonObject old = Updates.newer(published(exact), date) ? oldVersion(mod, date) : null;
                    if (old != null) {
                        items.put(e.getKey(), item(old, mod.getDisplayName(), true, Filters.Kind.MOD, e.getValue().jar(), true));
                        notes.add(alongside(e.getValue().jar(), old, true));
                        pending.add(old);
                    }
                    break;
                }
            }
        }
    }

    private static String published(String versionId) throws Exception {
        return Modrinth.str(Modrinth.getJson(Modrinth.API + "/version/" + Shop.encode(versionId)).getAsJsonObject(), "date_published");
    }

    private static String say(String key, Object... args) {
        return Component.translatable("comfysmodmenu.updates." + key, args).getString();
    }

    private static IModInfo modOf(Path jar) {
        return ModList.get().getMods().stream().filter(m -> jar.equals(ModToggle.jarOf(m))).findFirst().orElse(null);
    }

    // "También baja Sodium: 0.8.13 → 0.6.13"
    private static String alongside(Path jar, JsonObject version, boolean older) {
        IModInfo mod = modOf(jar);
        return say(older ? "also_down" : "also_up", nameOf(jar), mod == null ? "?" : mod.getVersion().toString(), Modrinth.str(version, "version_number"));
    }

    // Una dependencia que ya tienes: ¿va a juego con la versión elegida del mod que la pide ("by")?
    //  - si su página pide una más nueva que la tuya, sube con él
    //  - si "by" baja de versión y la dependencia es posterior, baja también: a la que pide su página o, si no dice cuál, a la de aquella fecha
    // Si otro mod encendido pide una más nueva, baja también ese a su versión de aquella fecha; si no la tiene, no se baja y solo se avisa
    private static void matchNeed(String id, JsonObject pinned, JsonObject byVersion, Map<String, Item> items, Deque<JsonObject> pending,
            List<String> notes) throws Exception {
        Item by = items.get(Modrinth.str(byVersion, "project_id"));
        Have have = owned.get(id);
        if (by == null || have == null || stagedFor(have.jar()) != null) {
            return;
        }
        JsonObject version = pinned != null && fits(pinned, Filters.Kind.MOD) ? pinned
                : by.older() ? newest(id, Filters.Kind.MOD, Modrinth.str(byVersion, "date_published")) : null;
        IModInfo mod = modOf(have.jar());
        if (version == null || have.versionId().equals(Modrinth.str(version, "id")) || mod == null || !ModToggle.canToggle(mod)) {
            return;
        }
        boolean older = !Updates.newer(Modrinth.str(version, "date_published"), have.published());
        if (older != by.older()) {
            return;
        }
        if (older) {
            ArtifactVersion next = new DefaultArtifactVersion(plainVersion(Modrinth.str(version, "version_number")));
            Set<Path> changing = new HashSet<>();
            items.values().forEach(i -> changing.add(i.replaces()));
            Map<IModInfo, JsonObject> others = new LinkedHashMap<>();
            for (IModInfo other : ModList.get().getMods()) {
                if (!ModToggle.isOn(other) || changing.contains(ModToggle.jarOf(other))) {
                    continue;
                }
                for (IModInfo.ModVersion rule : other.getDependencies()) {
                    if (rule.getModId().equals(mod.getModId()) && rule.getType() == IModInfo.DependencyType.REQUIRED
                            && !inRange(rule.getModId(), rule.getVersionRange(), next)) {
                        JsonObject old = oldVersion(other, Modrinth.str(byVersion, "date_published"));
                        if (old != null) {
                            others.put(other, old);
                            changing.add(ModToggle.jarOf(other));
                            break;
                        }
                        notes.add(say("made_for", by.title(), mod.getDisplayName(), Modrinth.str(version, "version_number"), other.getDisplayName()));
                        return;
                    }
                }
            }
            for (Map.Entry<IModInfo, JsonObject> e : others.entrySet()) {
                Path jar = ModToggle.jarOf(e.getKey());
                items.put(Modrinth.str(e.getValue(), "project_id"), item(e.getValue(), e.getKey().getDisplayName(), true, Filters.Kind.MOD, jar, true));
                notes.add(alongside(jar, e.getValue(), true));
                pending.add(e.getValue());
            }
        }
        items.put(id, item(version, mod.getDisplayName(), true, Filters.Kind.MOD, have.jar(), older));
        notes.add(alongside(have.jar(), version, older));
        pending.add(version);
    }

    // La versión de un mod que había en esa fecha, si es más vieja que la que tienes y se puede cambiar desde aquí. Si no, null
    private static JsonObject oldVersion(IModInfo mod, String date) throws Exception {
        Path jar = ModToggle.canToggle(mod) && ModToggle.isOn(mod) ? ModToggle.jarOf(mod) : null;
        Map.Entry<String, Have> have = jar == null || stagedFor(jar) != null ? null
                : owned.entrySet().stream().filter(h -> h.getValue().jar().equals(jar)).findFirst().orElse(null);
        JsonObject old = have == null ? null : newest(have.getKey(), Filters.Kind.MOD, date);
        return old != null && Updates.newer(have.getValue().published(), Modrinth.str(old, "date_published")) ? old : null;
    }

    // En Modrinth el número suele llevar más cosas ("mc1.21.1-0.6.13-neoforge"): se queda con la versión del mod. Es solo para adelantar el aviso;
    // la cuenta buena la hace check con el archivo ya descargado
    private static String plainVersion(String number) {
        String plain = number.replace("mc" + Shop.gameVersion(), "").replace(Shop.gameVersion(), "");
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\d+(\\.\\d+)+").matcher(plain);
        return m.find() ? m.group() : number;
    }

    // El nombre del mod de un archivo (si lleva varios, el primero)
    private static String nameOf(Path jar) {
        return ModList.get().getMods().stream().filter(m -> jar.equals(ModToggle.jarOf(m))).map(IModInfo::getDisplayName).findFirst()
                .orElse(jar.getFileName().toString());
    }

    // Hay que cambiar más mods a la vez: se vuelve a preguntar, ahora con todos
    private static void askTogether(Job plan, Map<Path, String> wanted, AtomicBoolean cancelled) {
        try {
            Map<String, Item> items = new LinkedHashMap<>();
            plan.items().forEach(i -> items.put(i.projectId(), i));
            List<String> notes = new ArrayList<>(plan.also());
            resolveChanges(items, wanted, false, notes);
            if (items.size() > MAX_FILES) {
                throw new Problem("too_many", plan.title());
            }
            finish(cancelled, plan.to(Phase.CONFIRM, List.copyOf(items.values()), null, List.copyOf(notes)));
        } catch (Exception e) {
            fail(cancelled, plan, e);
        }
    }

    // Lo que tiene que hacer ApplyAfterExit con cada actualización (off = los mods que se apagan: su versión nueva entra desactivada)
    static List<List<String>> replacements(Set<Path> off) {
        Path oldVersions = oldVersions();
        return STAGED.values().stream().map(a -> List.of("replace", a.item.replaces().toString(), a.file.toString(),
                ModToggle.modsDir().resolve(a.item.fileName() + (off.contains(a.item.replaces()) ? ".disabled" : "")).toString(),
                oldVersions.toString())).toList();
    }

    private static Path oldVersions() {
        return Helpers.folder().resolve("old-versions");
    }

    // ---- Lo que necesita CrashNotice si el próximo arranque falla: qué cambió, qué conviene actualizar también y los textos en el idioma del
    // jugador (fuera del juego no hay traducciones). Se escribe con cada cambio en next-changes.txt; al cerrar el juego pasa a changes.txt

    private static void writeNotes() {
        Path file = Helpers.folder().resolve("next-changes.txt");
        try {
            List<String> lines = new ArrayList<>();
            for (Added a : waiting()) {
                Path old = a.item.replaces();
                IModInfo mod = old == null ? null : ModList.get().getMods().stream().filter(m -> old.equals(ModToggle.jarOf(m))).findFirst().orElse(null);
                lines.add(line("change", a.info.mods().keySet().stream().sorted().findFirst().orElse("-"), a.item.title(),
                        mod == null ? "" : mod.getVersion().toString(), a.item.version(),
                        old == null ? "" : oldVersions().resolve(old.getFileName()).toString(), old == null ? "" : old.toString(),
                        ModToggle.modsDir().resolve(a.item.fileName()).toString()));
            }
            if (lines.isEmpty()) {
                Files.deleteIfExists(file);
                return;
            }
            recommended(waiting()).forEach(text -> lines.add(line("hint", text)));
            for (String key : List.of("title", "crashed", "no_menu", "changed", "new", "suspect", "hints", "report", "folder", "restore", "restored",
                    "restore_failed", "close")) {
                lines.add(line("text", key, Component.translatable("comfysmodmenu.crash." + key).getString()));
            }
            Files.createDirectories(file.getParent());
            Files.write(file, lines);
        } catch (IOException e) {
            ComfysModMenu.LOGGER.warn("Comfy's Mod Menu: could not write {}", file, e);
        }
    }

    private static String line(String... parts) {
        return String.join("\t", java.util.Arrays.stream(parts).map(p -> p.replaceAll("\\s+", " ")).toList());
    }

    // Al cerrar el juego. Si lo cambiado la otra vez aún no se ha probado bien, se suma
    static void commitNotes() {
        Path next = Helpers.folder().resolve("next-changes.txt");
        try {
            if (!waiting().isEmpty() && Files.exists(next)) {
                Files.write(Helpers.folder().resolve("changes.txt"), Files.readAllLines(next), java.nio.file.StandardOpenOption.CREATE,
                        java.nio.file.StandardOpenOption.APPEND);
            }
            Files.deleteIfExists(next);
        } catch (IOException e) {
            System.err.println("Comfy's Mod Menu: could not write the changes: " + e);
        }
    }

    // Los mods que trabajan con los cambiados (los que usan o los que los usan) y que tienen una versión nueva sin poner
    private static List<String> recommended(List<Added> changed) {
        Map<Path, String> out = new LinkedHashMap<>();
        for (Added a : changed) {
            if (a.item.older()) {
                continue;
            }
            for (IModInfo mod : ModList.get().getMods()) {
                Path jar = ModToggle.jarOf(mod);
                Updates.Update update = jar == null || !ModToggle.isOn(mod) || stagedFor(jar) != null ? null : Updates.ofFile(jar);
                boolean related = update != null && (a.info.needs().stream().anyMatch(n -> n.required() && n.modId().equals(mod.getModId()))
                        || mod.getDependencies().stream().anyMatch(d -> a.info.mods().containsKey(d.getModId())
                                && (d.getType() == IModInfo.DependencyType.REQUIRED || d.getType() == IModInfo.DependencyType.OPTIONAL)));
                if (related) {
                    out.putIfAbsent(jar, say("hint", mod.getDisplayName(), mod.getVersion().toString(), update.newNumber(), a.item.title()));
                }
            }
        }
        return List.copyOf(out.values());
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
        return List.of(item(version, entry.title(), true, entry.kind(), null, false));
    }

    private static List<Item> resolve(Shop.Entry entry, List<String> notes) throws Exception {
        if (state(entry.id()) != State.AVAILABLE) {
            throw new Problem("already", entry.title());
        }
        Map<String, Item> items = new LinkedHashMap<>();
        Deque<JsonObject> pending = new ArrayDeque<>();
        JsonObject main = newest(entry.id(), Filters.Kind.MOD);
        if (main == null) {
            throw new Problem("no_version", entry.title(), Shop.gameVersion());
        }
        items.put(entry.id(), item(main, entry.title(), true, Filters.Kind.MOD, null, false));
        pending.add(main);
        addNeeds(entry.title(), items, pending, notes);
        return List.copyOf(items.values());
    }

    // Añade los mods obligatorios que faltan (y los que necesiten ellos)
    private static void addNeeds(String root, Map<String, Item> items, Deque<JsonObject> pending, List<String> notes) throws Exception {
        while (!pending.isEmpty()) {
            JsonObject version = pending.poll();
            for (JsonElement e : version.getAsJsonArray("dependencies")) {
                JsonObject dependency = e.getAsJsonObject();
                String type = Modrinth.str(dependency, "dependency_type");
                String id = Modrinth.str(dependency, "project_id");
                String exact = Modrinth.str(dependency, "version_id");
                if ("incompatible".equals(type) && id != null && exact == null && (state(id) == State.INSTALLED || state(id) == State.NEXT_START)) {
                    throw new Problem("incompatible", root, title(id));
                }
                if (!"required".equals(type) || id == null && exact == null) {
                    continue;
                }
                // (piden una versión concreta: sirve si es para este juego; si no, la más reciente)
                JsonObject wanted = exact == null ? null : Modrinth.getJson(Modrinth.API + "/version/" + Shop.encode(exact)).getAsJsonObject();
                if (id == null) {
                    id = Modrinth.str(wanted, "project_id");
                }
                if (items.containsKey(id)) {
                    continue;
                }
                if (state(id) == State.INSTALLED) {
                    matchNeed(id, wanted, version, items, pending, notes);
                    continue;
                }
                if (state(id) == State.NEXT_START) {
                    continue;
                }
                if (state(id) == State.DISABLED) {
                    throw new Problem("needs_disabled", root, title(id));
                }
                if (wanted == null || !fits(wanted, Filters.Kind.MOD)) {
                    wanted = newest(id, Filters.Kind.MOD);
                }
                String title = title(id);
                if (wanted == null) {
                    throw new Problem("no_version", title, Shop.gameVersion());
                }
                if (items.size() >= MAX_FILES) {
                    throw new Problem("too_many", root);
                }
                items.put(id, item(wanted, title, false, Filters.Kind.MOD, null, false));
                pending.add(wanted);
            }
        }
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
        return newest(projectId, kind, null);
    }

    // until = solo las publicadas hasta esa fecha (null = todas)
    private static JsonObject newest(String projectId, Filters.Kind kind, String until) throws Exception {
        JsonArray versions = Modrinth.getJson(Modrinth.API + "/project/" + Shop.encode(projectId) + "/version?include_changelog=false&loaders="
                + Shop.encode("[\"" + String.join("\",\"", loaders(kind)) + "\"]") + "&game_versions=" + Shop.encode("[\"" + Shop.gameVersion() + "\"]")).getAsJsonArray();
        JsonObject best = null;
        for (JsonElement e : versions) {
            JsonObject version = e.getAsJsonObject();
            if (fits(version, kind) && (until == null || !Updates.newer(Modrinth.str(version, "date_published"), until)) && (best == null || rank(version) > rank(best) || rank(version) == rank(best)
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
    private static Item item(JsonObject version, String title, boolean main, Filters.Kind kind, Path replaces, boolean older) throws Problem {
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
                String.valueOf(Modrinth.str(version, "version_type")), name, url, file.get("size").getAsLong(), sha512, main, replaces,
                Modrinth.str(version, "id"), older);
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
        Path folder = Helpers.folder().resolve("downloads");
        Map<Item, Path> files = new LinkedHashMap<>();
        List<Path> placed = new ArrayList<>();
        try {
            Files.createDirectories(folder);
            removeLeftovers(folder);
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
                Path replaces = e.getKey().replaces();
                if (Files.exists(target) && (replaces == null || !Files.isSameFile(target, replaces))) {
                    throw new Problem("file_exists", e.getKey().fileName());
                }
                if (replaces != null) {
                    // (el viejo está en uso: el nuevo espera aquí hasta que se cierre el juego)
                    target = folder.resolve(e.getKey().sha512().substring(0, 24) + ".update");
                }
                Files.move(files.get(e.getKey()), target);
                placed.add(target);
                added.add(new Added(e.getKey(), target, e.getValue(), plan));
            }
            if (cancelled.get()) {
                remove(placed);
                return;
            }
            added.forEach(a -> (a.item.replaces() == null ? ADDED : STAGED).put(a.item.projectId(), a));
            writeNotes();
            ModToggle.addHook();
            placed.clear();
            ComfysModMenu.LOGGER.info("Comfy's Mod Menu: installed from Modrinth, they load on the next start: {}",
                    added.stream().map(a -> a.item.fileName()).toList());
            finish(cancelled, plan.to(Phase.DONE, infos.keySet().stream().toList(), null, recommended(added)));
        } catch (Together e) {
            askTogether(plan, e.wanted, cancelled);
        } catch (Exception e) {
            remove(placed);
            fail(cancelled, plan, e);
        } finally {
            remove(files.values());
        }
    }

    // Actualizaciones de otra partida que no llegaron a ponerse (por ejemplo, si el juego se cerró de golpe)
    private static void removeLeftovers(Path folder) throws IOException {
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*.update")) {
            for (Path file : files) {
                if (STAGED.values().stream().noneMatch(a -> a.file.equals(file))) {
                    remove(List.of(file));
                }
            }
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

    // Los mods que habrá en el próximo arranque y su versión: los encendidos (menos los de los archivos que se cambian), más lo instalado y lo
    // actualizado en esta partida. names = el nombre de cada uno, para los avisos
    private static Map<String, ArtifactVersion> nextStart(Set<Path> replaced, Map<String, String> names) {
        Map<String, ArtifactVersion> mods = new HashMap<>();
        for (IModInfo mod : ModList.get().getMods()) {
            Path jar = ModToggle.jarOf(mod);
            if (ModToggle.isOn(mod) && (jar == null || !replaced.contains(jar) && stagedFor(jar) == null)) {
                mods.put(mod.getModId(), mod.getVersion());
                names.put(mod.getModId(), mod.getDisplayName());
            }
        }
        for (Added a : waiting()) {
            addTo(mods, names, a.item, a.info);
        }
        return mods;
    }

    private static void addTo(Map<String, ArtifactVersion> mods, Map<String, String> names, Item item, JarInfo info) {
        // (de una librería que viene dentro de varios mods, NeoForge usa la más nueva)
        info.bundled().forEach((id, v) -> mods.merge(id, new DefaultArtifactVersion(v), (a, b) -> a.compareTo(b) >= 0 ? a : b));
        info.mods().forEach((id, v) -> {
            mods.put(id, new DefaultArtifactVersion(v));
            names.put(id, item.title());
        });
    }

    // Todo lo que esta partida ha dejado listo para el próximo arranque
    private static List<Added> waiting() {
        List<Added> all = new ArrayList<>(ADDED.values());
        all.addAll(STAGED.values());
        return all;
    }

    // ¿Un mod que ya tienes deja de funcionar con lo que habrá? (lo que pide, obligatorio u opcional, tiene que tener una versión que le valga)
    private static boolean broken(IModInfo.ModVersion rule, Map<String, ArtifactVersion> mods) {
        if (!rule.getSide().isCorrectSide()) {
            return false;
        }
        ArtifactVersion have = mods.get(rule.getModId());
        return switch (rule.getType()) {
            case REQUIRED -> have == null || !inRange(rule.getModId(), rule.getVersionRange(), have);
            case OPTIONAL -> have != null && !inRange(rule.getModId(), rule.getVersionRange(), have);
            default -> false;
        };
    }

    private static boolean unmet(JarInfo.Need need, Map<String, ArtifactVersion> mods) {
        ArtifactVersion have = mods.get(need.modId());
        return need.required() && (have == null || !inRange(need.modId(), need.range(), have));
    }

    // ¿Arrancaría el juego con estos archivos? Es la misma cuenta que hace NeoForge al abrirse. Quita de la lista las librerías que ya estén
    private static void check(String title, Map<Item, JarInfo> infos) throws Exception {
        Set<Path> replaced = new HashSet<>();
        infos.keySet().stream().filter(i -> i.replaces() != null).forEach(i -> replaced.add(i.replaces()));
        Map<String, String> names = new HashMap<>();
        Map<String, ArtifactVersion> mods = nextStart(replaced, names);
        // El mismo mod, instalado con otro archivo (por ejemplo, bajado de CurseForge): dos copias no dejan arrancar
        infos.entrySet().removeIf(e -> !e.getKey().main() && !e.getValue().mods().isEmpty() && mods.keySet().containsAll(e.getValue().mods().keySet()));
        for (Map.Entry<Item, JarInfo> e : infos.entrySet()) {
            for (String id : e.getValue().mods().keySet()) {
                Path own = ModList.get().getModContainerById(id).map(c -> ModToggle.jarOf(c.getModInfo())).orElse(null);
                if (own != null && !replaced.contains(own) || waiting().stream().anyMatch(a -> a.info.mods().containsKey(id))) {
                    throw new Problem("already", names.getOrDefault(id, id));
                }
            }
        }
        Set<String> fresh = new HashSet<>();
        for (Map.Entry<Item, JarInfo> e : infos.entrySet()) {
            addTo(mods, names, e.getKey(), e.getValue());
            fresh.addAll(e.getValue().mods().keySet());
        }
        // Los mods que habría que cambiar a la vez
        Map<Path, String> together = new HashMap<>();
        for (Map.Entry<Item, JarInfo> e : infos.entrySet()) {
            for (JarInfo.Need need : e.getValue().needs()) {
                ArtifactVersion have = mods.get(need.modId());
                String name = names.getOrDefault(need.modId(), need.modId());
                boolean match = have != null && inRange(need.modId(), need.range(), have);
                if (need.required() && have == null) {
                    throw new Problem("missing", e.getKey().title(), name);
                }
                if (need.required() && !match) {
                    if (!partner(need.modId(), e.getKey().older() || tooNew(need.range(), have), e.getKey(), replaced, together)) {
                        throw new Problem("wrong_version", e.getKey().title(), name, need.range(), have.toString());
                    }
                }
                if (!need.required() && match && !partner(need.modId(), e.getKey().older(), e.getKey(), replaced, together)) {
                    throw new Problem("incompatible", e.getKey().title(), name);
                }
            }
        }
        // Y al revés: los que ya tienes que digan que no van con uno de los nuevos, o que pedían la versión vieja de uno que se actualiza
        Set<String> changed = new HashSet<>();
        for (IModInfo mod : ModList.get().getMods()) {
            if (replaced.contains(ModToggle.jarOf(mod))) {
                changed.add(mod.getModId());
            }
        }
        Item first = infos.keySet().iterator().next();
        for (IModInfo mod : ModList.get().getMods()) {
            Path jar = ModToggle.jarOf(mod);
            if (!ModToggle.isOn(mod) || jar != null && (replaced.contains(jar) || stagedFor(jar) != null)) {
                continue;
            }
            for (IModInfo.ModVersion rule : mod.getDependencies()) {
                if (rule.getType() == IModInfo.DependencyType.INCOMPATIBLE && fresh.contains(rule.getModId())
                        && rule.getVersionRange().containsVersion(mods.get(rule.getModId()))
                        && !partner(mod.getModId(), first.older(), first, replaced, together)) {
                    throw new Problem("incompatible", title, mod.getDisplayName());
                }
                if (changed.contains(rule.getModId()) && broken(rule, mods) && !partner(mod.getModId(), first.older(), first, replaced, together)) {
                    throw new Problem("breaks", mod.getDisplayName(), names.getOrDefault(rule.getModId(), rule.getModId()));
                }
            }
        }
        for (Added a : waiting()) {
            for (JarInfo.Need need : a.info.needs()) {
                if (changed.contains(need.modId()) && unmet(need, mods)) {
                    throw new Problem("breaks", a.item.title(), names.getOrDefault(need.modId(), need.modId()));
                }
            }
        }
        if (!together.isEmpty()) {
            throw new Together(together);
        }
    }

    // Un mod que choca con uno de los que se cambian: ¿hay otra versión suya que proponer? Hacia arriba, su actualización; hacia abajo, la de la
    // fecha del otro. Si la hay, la apunta en together; al aceptar se vuelve a comprobar todo
    private static boolean partner(String modId, boolean down, Item with, Set<Path> replaced, Map<Path, String> together) throws Exception {
        IModInfo mod = ModList.get().getModContainerById(modId).map(c -> c.getModInfo()).orElse(null);
        Path jar = mod != null && ModToggle.canToggle(mod) && ModToggle.isOn(mod) ? ModToggle.jarOf(mod) : null;
        if (jar == null || replaced.contains(jar) || stagedFor(jar) != null) {
            return false;
        }
        String version = null;
        if (!down) {
            Updates.Update update = Updates.ofFile(jar);
            version = update == null ? null : update.newId();
        } else {
            JsonObject old = oldVersion(mod, published(with.versionId()));
            version = old == null ? null : Modrinth.str(old, "id");
        }
        if (version != null) {
            together.put(jar, version);
        }
        return version != null;
    }

    // ¿La versión que hay se pasa de lo que se pide? (si no, es que se queda corta)
    private static boolean tooNew(String range, ArtifactVersion have) {
        try {
            return VersionRange.createFromVersionSpec(range).getRestrictions().stream()
                    .allMatch(x -> x.getUpperBound() != null && have.compareTo(x.getUpperBound()) >= 0);
        } catch (InvalidVersionSpecificationException e) {
            return false;
        }
    }

    // (con las excepciones de NeoForge: en Minecraft 1.21.1 también vale lo que pide la 1.21, como hace Iris)
    private static boolean inRange(String id, VersionRange range, ArtifactVersion version) {
        return VersionSupportMatrix.testVersionSupportMatrix(range, id, "mod", (i, r) -> r.containsVersion(version));
    }

    private static boolean inRange(String id, String range, ArtifactVersion version) {
        if (range.isBlank() || version.toString().isBlank()) {
            return true;
        }
        try {
            return inRange(id, VersionRange.createFromVersionSpec(range), version);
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
        if (STAGED.values().stream().anyMatch(a -> a.batch == target.batch)) {
            // (con él cambiaron otros mods: vuelven también a su versión)
            drop(target);
            return;
        }
        target.main = false;
        removeUnused();
    }

    // Deja un mod en la versión que tiene, y también los que se actualizaron junto a él (van a juego). Si otra cosa de esta partida ya no funcionaría sin su versión nueva, se deshace también
    static void undoUpdate(ModEntry entry) {
        Added target = entry.loaded() ? stagedFor(ModToggle.jarOf(entry.info)) : null;
        if (target == null || busy()) {
            return;
        }
        drop(target);
    }

    private static void drop(Added target) {
        while (target != null) {
            Job batch = target.batch;
            List<Added> drop = new ArrayList<>(List.of(target));
            waiting().stream().filter(a -> a.batch == batch && a.item.main() && !drop.contains(a)).forEach(drop::add);
            for (Added a : drop) {
                remove(List.of(a.file));
                if (a.item.replaces() == null) {
                    ADDED.remove(a.item.projectId());
                    Set<String> left = new HashSet<>(present);
                    left.remove(a.item.projectId());
                    present = left;
                } else {
                    STAGED.remove(a.item.projectId());
                }
            }
            target = firstBroken();
        }
        removeUnused();
    }

    private static Added firstBroken() {
        Map<String, ArtifactVersion> mods = nextStart(Set.of(), new HashMap<>());
        for (Added a : waiting()) {
            if (a.info.needs().stream().anyMatch(n -> unmet(n, mods))) {
                return a;
            }
        }
        for (IModInfo mod : ModList.get().getMods()) {
            if (!ModToggle.isOn(mod) || stagedFor(ModToggle.jarOf(mod)) != null) {
                continue;
            }
            for (IModInfo.ModVersion rule : mod.getDependencies()) {
                if (broken(rule, mods)) {
                    for (Added a : STAGED.values()) {
                        if (a.info.mods().containsKey(rule.getModId())) {
                            return a;
                        }
                    }
                }
            }
        }
        return null;
    }

    // Quita de la carpeta de mods los que ya no hacen falta a nadie (y rehace la lista de cambios): el que se deshace y las librerías que trajo
    private static void removeUnused() {
        boolean again = true;
        while (again) {
            again = false;
            for (Added a : List.copyOf(ADDED.values())) {
                if (!a.main && waiting().stream().noneMatch(other -> other != a && other.info.needs().stream()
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
        writeNotes();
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
