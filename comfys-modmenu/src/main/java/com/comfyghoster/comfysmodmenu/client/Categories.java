package com.comfyghoster.comfysmodmenu.client;

import java.io.InputStreamReader;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.comfyghoster.comfysmodmenu.ComfysModMenu;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;

// LAS CATEGORÍAS DE CADA MOD (para el panel de filtros). Dos fuentes, combinadas:
//  1) MODRINTH (oficial): las categorías que el autor puso a su proyecto. Se piden EN LOTE para todos los mods a la vez: una petición con
//     las huellas (SHA-1) de todos los jars → qué proyecto es cada uno; y otra (o pocas, en trozos de 100) con esos proyectos → categorías
//  2) LO QUE TRAE EL JAR (HEURÍSTICO, aproximado): solo se listan los nombres de sus archivos (y se leen sus *.mixins.json, que son
//     pequeños): trae worldgen → Terreno; shaders o cambia el dibujado del mundo / la luz → Luz y gráficos; texturas de interfaz o cambia
//     pantallas → Interfaz; sonidos → Sonido; animaciones del jugador → Animaciones...
// Todo en un hilo aparte, una sola vez: el resultado se guarda por huella en <juego>/comfysmodmenu/categories.json y la siguiente vez solo
// se analizan (y se piden a Modrinth) los jars nuevos o cambiados
public final class Categories {
    // Las categorías del panel (en este orden)
    public enum Category {
        TERRAIN, ADVENTURE, MOBS, ITEMS, BLOCKS, MAGIC, TECH, FOOD, STORAGE, GAMEPLAY, LIGHT, GUI, SOUND, ANIMATION, OPTIMIZATION, UTILITY,
        LIBRARY
    }

    // Si cambian las reglas locales, se sube y se rehace lo local de todos (lo de Modrinth se conserva)
    private static final int LOCAL_RULES = 1;

    // De las categorías de Modrinth a las nuestras
    private static final Map<String, Category> MODRINTH = new HashMap<>();

    static {
        MODRINTH.put("worldgen", Category.TERRAIN);
        MODRINTH.put("adventure", Category.ADVENTURE);
        MODRINTH.put("mobs", Category.MOBS);
        MODRINTH.put("equipment", Category.ITEMS);
        MODRINTH.put("decoration", Category.BLOCKS);
        MODRINTH.put("magic", Category.MAGIC);
        MODRINTH.put("technology", Category.TECH);
        MODRINTH.put("food", Category.FOOD);
        MODRINTH.put("storage", Category.STORAGE);
        MODRINTH.put("game-mechanics", Category.GAMEPLAY);
        MODRINTH.put("optimization", Category.OPTIMIZATION);
        MODRINTH.put("utility", Category.UTILITY);
        MODRINTH.put("management", Category.UTILITY);
        MODRINTH.put("transportation", Category.UTILITY);
        MODRINTH.put("library", Category.LIBRARY);
    }

    // (HEURÍSTICO) nombres de mixins que delatan qué toca el mod
    private static final Pattern LIGHT_MIXIN = Pattern.compile(
            "LevelRenderer|LightTexture|LightEngine|Lighting|FogRenderer|PostChain|PostPass|ShaderInstance|SkyRender|CloudRender|WeatherRender|DimensionSpecialEffects|Shader");
    private static final Pattern GUI_MIXIN = Pattern.compile("Screen|Gui(?!de)|Hud|Overlay|Toast|Tooltip|Button|Widget|Crosshair|Hotbar");
    private static final Pattern ANIM_MIXIN = Pattern.compile("HumanoidModel|PlayerModel|PlayerRenderer|ItemInHandRenderer|ArmedModel|Animat|BipedEntityModel");
    private static final Pattern WORLDGEN_TERRAIN = Pattern.compile(
            "^data/[^/]+/worldgen/(biome|noise_settings|noise|density_function|configured_feature|placed_feature|configured_carver|world_preset|multi_noise_biome_source_parameter_list)/");
    private static final Pattern WORLDGEN_STRUCTURE = Pattern.compile("^data/[^/]+/(worldgen/(structure|structure_set|template_pool|processor_list)|structures?)/");

    private record Info(Set<String> local, List<String> remote) {
    }

    // Por huella del jar: lo local y lo de Modrinth (null = aún sin preguntar)
    private static final Map<String, Info> BY_HASH = new ConcurrentHashMap<>();
    // El jar de cada mod → su huella
    private static final Map<Path, String> HASH_OF = new ConcurrentHashMap<>();
    private static volatile boolean started;
    private static volatile int done;
    private static volatile int total;
    private static volatile boolean finished;
    private static volatile boolean offline;
    // Sube cada vez que hay datos nuevos (la pantalla rehace sus filtros y contadores)
    private static volatile int version;

    private Categories() {
    }

    public static int version() {
        return version;
    }

    public static int done() {
        return done;
    }

    public static int total() {
        return total;
    }

    public static boolean finished() {
        return finished;
    }

    public static boolean offline() {
        return offline;
    }

    // Las categorías de un mod (vacío si aún no se sabe). Las librerías que ya se adivinan por el nombre también cuentan
    public static Set<Category> of(ModEntry entry) {
        EnumSet<Category> out = EnumSet.noneOf(Category.class);
        if (entry.library) {
            out.add(Category.LIBRARY);
        }
        // (Minecraft y NeoForge traen de todo: no se clasifican)
        if (entry.id.equals("minecraft") || entry.id.equals("neoforge")) {
            return out;
        }
        Path file = Modrinth.fileOf(entry);
        String hash = file == null ? null : HASH_OF.get(file.toAbsolutePath().normalize());
        Info info = hash == null ? null : BY_HASH.get(hash);
        if (info == null) {
            return out;
        }
        for (String name : info.local()) {
            try {
                out.add(Category.valueOf(name));
            } catch (IllegalArgumentException ignored) {
                // (de una versión vieja de las reglas)
            }
        }
        if (info.remote() != null) {
            for (String name : info.remote()) {
                Category c = MODRINTH.get(name);
                if (c != null) {
                    out.add(c);
                }
            }
        }
        return out;
    }

    // Empieza (una sola vez por partida) a analizar los mods, en segundo plano
    public static void start(List<ModEntry> mods) {
        if (started) {
            return;
        }
        started = true;
        // Los jars, sin repetir (varios mods pueden ir en el mismo)
        Map<Path, Boolean> files = new LinkedHashMap<>();
        for (ModEntry entry : mods) {
            Path file = Modrinth.fileOf(entry);
            if (file != null) {
                files.put(file.toAbsolutePath().normalize(), Boolean.TRUE);
            }
        }
        List<Path> jars = new ArrayList<>(files.keySet());
        total = jars.size();
        Thread thread = new Thread(() -> run(jars), "ComfysModMenu-categories");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.start();
    }

    // Un mod nuevo que aparece después (p. ej. uno desactivado): se analiza también
    private static void run(List<Path> jars) {
        load();
        version++;
        // 1) Huella y análisis local de cada jar (lo que ya está guardado no se vuelve a abrir)
        for (Path jar : jars) {
            try {
                String hash = Modrinth.hash(jar);
                if (hash != null) {
                    HASH_OF.put(jar, hash);
                    Info info = BY_HASH.get(hash);
                    if (info == null || info.local() == null) {
                        BY_HASH.put(hash, new Info(analyze(jar), info == null ? null : info.remote()));
                    }
                }
            } catch (Exception e) {
                ComfysModMenu.LOGGER.debug("Comfy's Mod Menu: no se pudo analizar {}", jar, e);
            }
            done++;
            if (done % 25 == 0) {
                version++;
            }
        }
        version++;
        save();
        // 2) Modrinth en lote, solo para los que aún no se preguntaron
        List<String> missing = new ArrayList<>();
        for (String hash : new HashSet<>(HASH_OF.values())) {
            Info info = BY_HASH.get(hash);
            if (info != null && info.remote() == null) {
                missing.add(hash);
            }
        }
        if (!missing.isEmpty()) {
            try {
                askModrinth(missing);
                save();
            } catch (Exception e) {
                offline = true;
                ComfysModMenu.LOGGER.info("Comfy's Mod Menu: could not reach Modrinth for the categories ({})", e.toString());
            }
        }
        finished = true;
        version++;
    }

    private static void askModrinth(List<String> hashes) throws Exception {
        // a) huella → proyecto (en trozos de 500)
        Map<String, String> projectOf = new HashMap<>();
        for (int i = 0; i < hashes.size(); i += 500) {
            List<String> part = hashes.subList(i, Math.min(hashes.size(), i + 500));
            JsonObject body = new JsonObject();
            JsonArray array = new JsonArray();
            part.forEach(array::add);
            body.add("hashes", array);
            body.addProperty("algorithm", "sha1");
            JsonElement answer = Modrinth.postJson("https://api.modrinth.com/v2/version_files", body.toString());
            if (answer.isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : answer.getAsJsonObject().entrySet()) {
                    JsonObject v = e.getValue().getAsJsonObject();
                    if (v.has("project_id")) {
                        projectOf.put(e.getKey(), v.get("project_id").getAsString());
                    }
                }
            }
        }
        // b) proyecto → categorías (en trozos de 100)
        List<String> ids = new ArrayList<>(new HashSet<>(projectOf.values()));
        Map<String, List<String>> categoriesOf = new HashMap<>();
        for (int i = 0; i < ids.size(); i += 100) {
            List<String> part = ids.subList(i, Math.min(ids.size(), i + 100));
            String list = new Gson().toJson(part);
            JsonElement answer = Modrinth.getJson("https://api.modrinth.com/v2/projects?ids="
                    + java.net.URLEncoder.encode(list, StandardCharsets.UTF_8));
            for (JsonElement p : answer.getAsJsonArray()) {
                JsonObject o = p.getAsJsonObject();
                List<String> cats = new ArrayList<>();
                for (String key : new String[] { "categories", "additional_categories" }) {
                    if (o.has(key) && o.get(key).isJsonArray()) {
                        o.getAsJsonArray(key).forEach(c -> cats.add(c.getAsString()));
                    }
                }
                categoriesOf.put(o.get("id").getAsString(), cats);
            }
        }
        // Los que no están en Modrinth: lista vacía (ya preguntado: no se vuelve a pedir)
        for (String hash : hashes) {
            Info info = BY_HASH.get(hash);
            String project = projectOf.get(hash);
            List<String> cats = project == null ? List.of() : categoriesOf.getOrDefault(project, List.of());
            BY_HASH.put(hash, new Info(info == null ? Set.of() : info.local(), cats));
        }
    }

    // (HEURÍSTICO) lo que dice el contenido del jar. Solo nombres de archivo y los *.mixins.json
    private static Set<String> analyze(Path jar) throws Exception {
        Set<Category> out = EnumSet.noneOf(Category.class);
        int gui = 0;
        int sounds = 0;
        int entities = 0;
        int itemModels = 0;
        int blockStates = 0;
        List<String> mixinConfigs = new ArrayList<>();
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                String name = entries.nextElement().getName();
                if (WORLDGEN_TERRAIN.matcher(name).find()) {
                    out.add(Category.TERRAIN);
                } else if (WORLDGEN_STRUCTURE.matcher(name).find()) {
                    out.add(Category.ADVENTURE);
                }
                if (name.startsWith("assets/")) {
                    if (name.contains("/shaders/") && (name.endsWith(".fsh") || name.endsWith(".vsh") || name.endsWith(".glsl"))) {
                        out.add(Category.LIGHT);
                    } else if (name.contains("/textures/gui/")) {
                        gui++;
                    } else if (name.contains("/sounds/") && name.endsWith(".ogg")) {
                        sounds++;
                    } else if (name.contains("/player_animation") || name.contains("/player_animations/")) {
                        out.add(Category.ANIMATION);
                    } else if (name.contains("/textures/entity/") || name.contains("/geo/")) {
                        entities++;
                    } else if (name.contains("/models/item/")) {
                        itemModels++;
                    } else if (name.contains("/blockstates/")) {
                        blockStates++;
                    }
                } else if (name.startsWith("shaders/")) {
                    out.add(Category.LIGHT);
                }
                if (name.indexOf('/') < 0 && name.endsWith(".json") && name.toLowerCase(Locale.ROOT).contains("mixin")) {
                    mixinConfigs.add(name);
                }
            }
            for (String config : mixinConfigs) {
                for (String mixin : mixinNames(zip, config)) {
                    if (LIGHT_MIXIN.matcher(mixin).find()) {
                        out.add(Category.LIGHT);
                    }
                    if (GUI_MIXIN.matcher(mixin).find()) {
                        out.add(Category.GUI);
                    }
                    if (ANIM_MIXIN.matcher(mixin).find()) {
                        out.add(Category.ANIMATION);
                    }
                }
            }
        }
        if (gui >= 3) {
            out.add(Category.GUI);
        }
        if (sounds >= 3) {
            out.add(Category.SOUND);
        }
        if (entities >= 4) {
            out.add(Category.MOBS);
        }
        if (itemModels >= 10) {
            out.add(Category.ITEMS);
        }
        if (blockStates >= 10) {
            out.add(Category.BLOCKS);
        }
        Set<String> names = new HashSet<>();
        out.forEach(c -> names.add(c.name()));
        return names;
    }

    // Los nombres cortos de las clases mixin de un *.mixins.json (mixins, client, server)
    private static List<String> mixinNames(ZipFile zip, String config) {
        List<String> out = new ArrayList<>();
        ZipEntry entry = zip.getEntry(config);
        if (entry == null || entry.getSize() > 200_000) {
            return out;
        }
        try (Reader reader = new InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8)) {
            JsonElement root = JsonParser.parseReader(reader);
            if (!root.isJsonObject()) {
                return out;
            }
            for (String key : new String[] { "mixins", "client", "server" }) {
                JsonElement list = root.getAsJsonObject().get(key);
                if (list != null && list.isJsonArray()) {
                    for (JsonElement e : list.getAsJsonArray()) {
                        String full = e.getAsString();
                        out.add(full.substring(full.lastIndexOf('.') + 1));
                    }
                }
            }
        } catch (Exception ignored) {
            // (un json raro: se ignora)
        }
        return out;
    }

    // ---- La caché en disco

    private static Path cacheFile() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("comfysmodmenu").resolve("categories.json");
    }

    private static void load() {
        Path file = cacheFile();
        if (!Files.isRegularFile(file)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            boolean sameRules = root.has("localRules") && root.get("localRules").getAsInt() == LOCAL_RULES;
            JsonObject mods = root.getAsJsonObject("mods");
            for (Map.Entry<String, JsonElement> e : mods.entrySet()) {
                JsonObject o = e.getValue().getAsJsonObject();
                Set<String> local = null;
                if (sameRules && o.has("local")) {
                    local = new HashSet<>();
                    for (JsonElement c : o.getAsJsonArray("local")) {
                        local.add(c.getAsString());
                    }
                }
                List<String> remote = null;
                if (o.has("modrinth")) {
                    remote = new ArrayList<>();
                    for (JsonElement c : o.getAsJsonArray("modrinth")) {
                        remote.add(c.getAsString());
                    }
                }
                BY_HASH.put(e.getKey(), new Info(local, remote));
            }
        } catch (Exception e) {
            ComfysModMenu.LOGGER.warn("Comfy's Mod Menu: could not read the category cache ({})", e.toString());
        }
    }

    private static synchronized void save() {
        JsonObject root = new JsonObject();
        root.addProperty("localRules", LOCAL_RULES);
        JsonObject mods = new JsonObject();
        for (Map.Entry<String, Info> e : BY_HASH.entrySet()) {
            JsonObject o = new JsonObject();
            if (e.getValue().local() != null) {
                JsonArray a = new JsonArray();
                e.getValue().local().forEach(a::add);
                o.add("local", a);
            }
            if (e.getValue().remote() != null) {
                JsonArray a = new JsonArray();
                e.getValue().remote().forEach(a::add);
                o.add("modrinth", a);
            }
            mods.add(e.getKey(), o);
        }
        root.add("mods", mods);
        Path file = cacheFile();
        try {
            Files.createDirectories(file.getParent());
            try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                new GsonBuilder().create().toJson(root, writer);
            }
        } catch (Exception e) {
            ComfysModMenu.LOGGER.warn("Comfy's Mod Menu: could not save the category cache ({})", e.toString());
        }
    }
}
