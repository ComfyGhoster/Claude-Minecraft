package com.comfyghoster.comfysmodmenu.client;

import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.comfyghoster.comfysmodmenu.ComfysModMenu;
import com.comfyghoster.comfysmodmenu.Config;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

// LA PÁGINA DE CADA MOD EN MODRINTH (API pública, sin clave: https://api.modrinth.com/v2). Para saber qué proyecto es cada mod se usa la
// "huella" (SHA-1) de su archivo .jar: Modrinth guarda la de cada archivo que se sube, así que el mod se encuentra aunque su id no coincida.
// Solo se pregunta al SELECCIONAR un mod (y solo por ese). Todo en hilos aparte y guardado en memoria mientras dura el juego. Se envía un User-Agent genérico (sin datos del jugador)
public final class Modrinth {
    static final String API = "https://api.modrinth.com/v2";
    // (genérico: solo el nombre y la versión del mod, nada del jugador)
    private static final String USER_AGENT = "comfys-modmenu/" + modVersion();

    enum Status {
        LOADING, FOUND, NOT_FOUND, ERROR
    }

    record GalleryImage(String url, String rawUrl, String title, String description) {
    }

    record Project(String id, String slug, String title, String body, String iconUrl, List<GalleryImage> gallery, long downloads, long followers,
            List<String> categories, List<CreatorLinks.Link> links) {
        String pageUrl() {
            return "https://modrinth.com/project/" + slug;
        }
    }

    record Result(Status status, Project project) {
    }

    private static final Result LOADING = new Result(Status.LOADING, null);
    private static final Result NOT_FOUND = new Result(Status.NOT_FOUND, null);
    private static final Result ERROR = new Result(Status.ERROR, null);

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL).build();
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3, r -> {
        Thread thread = new Thread(r, "Comfy's Mod Menu: Modrinth");
        thread.setDaemon(true);
        return thread;
    });

    // Clave de cada mod (ver key) -> lo que se sabe de él en Modrinth
    private static final Map<String, Result> RESULTS = new ConcurrentHashMap<>();
    private static final Map<Path, String> HASHES = new ConcurrentHashMap<>();

    private Modrinth() {
    }

    static String key(ModEntry entry) {
        return entry.loaded() ? "mod:" + entry.id : "file:" + entry.id;
    }

    // Lo que se sabe del mod (LOADING mientras se pide). Si la búsqueda por huellas ya terminó sin encontrarlo, se prueba por su id
    static Result get(ModEntry entry) {
        Result result = RESULTS.get(key(entry));
        return result != null ? result : LOADING;
    }

    // El icono de Modrinth, si ya se sabe (para los mods sin logo propio)
    static String iconUrl(ModEntry entry) {
        Result result = RESULTS.get(key(entry));
        return result != null && result.project() != null ? result.project().iconUrl() : null;
    }

    // Al SELECCIONAR un mod (solo entonces, y solo de ese): su huella -> su versión en Modrinth -> su proyecto. Si no está por la huella, se
    // prueba con su id como "slug" (solo si el nombre del proyecto coincide)
    static void ensure(ModEntry entry) {
        if (RESULTS.putIfAbsent(key(entry), LOADING) != null) {
            return;
        }
        POOL.execute(() -> {
            try {
                Project found = null;
                Path file = fileOf(entry);
                String hash = file == null ? null : hash(file);
                if (hash != null) {
                    try {
                        JsonObject version = getJson(API + "/version_file/" + hash + "?algorithm=sha1").getAsJsonObject();
                        found = parse(getJson(API + "/project/" + version.get("project_id").getAsString()).getAsJsonObject());
                    } catch (NotFound e) {
                        found = null;
                    }
                }
                if (found == null) {
                    try {
                        Project p = parse(getJson(API + "/project/" + URLEncoder.encode(entry.id, StandardCharsets.UTF_8)).getAsJsonObject());
                        String a = ModEntry.normalize(p.title() == null ? "" : p.title()).replaceAll("[^a-z0-9]", "");
                        String b = ModEntry.normalize(entry.name).replaceAll("[^a-z0-9]", "");
                        found = a.equals(b) ? p : null;
                    } catch (NotFound e) {
                        found = null;
                    }
                }
                RESULTS.put(key(entry), found != null ? new Result(Status.FOUND, found) : NOT_FOUND);
            } catch (Exception e) {
                ComfysModMenu.LOGGER.warn("Comfy's Mod Menu: no se pudo consultar Modrinth ({})", e.toString());
                RESULTS.put(key(entry), ERROR);
            }
        });
    }

    // Reintentar (tras un error de red)
    static void retry(ModEntry entry) {
        RESULTS.remove(key(entry));
        ensure(entry);
    }

    // El archivo del mod (cargado: su .jar; desactivado: su .jar.disabled). Los de dentro de otro jar o de las pruebas: ninguno
    static Path fileOf(ModEntry entry) {
        if (!entry.loaded()) {
            return entry.file;
        }
        // (primero el .jar de la carpeta de mods: en los envueltos, como Sodium 0.8, el cargado es uno de dentro)
        Path jar = ModToggle.jarOf(entry.info);
        if (jar != null) {
            return jar;
        }
        if (entry.info.getOwningFile() == null || entry.info.getOwningFile().getFile() == null) {
            return null;
        }
        Path path = entry.info.getOwningFile().getFile().getFilePath();
        return path != null && Files.isRegularFile(path) ? path : null;
    }

    // La versión de este mod (para el User-Agent)
    private static String modVersion() {
        try {
            return net.neoforged.fml.ModList.get().getModContainerById(ComfysModMenu.MODID)
                    .map(c -> c.getModInfo().getVersion().toString()).orElse("0.1.0");
        } catch (RuntimeException e) {
            return "0.1.0";
        }
    }

    // La huella de un archivo, guardada en memoria (la comparten la página, las categorías y las actualizaciones: cada jar se lee una vez)
    static String hash(Path file) {
        Path key = file.toAbsolutePath().normalize();
        String known = HASHES.get(key);
        if (known != null) {
            return known;
        }
        String hash = sha1(key);
        if (hash != null) {
            HASHES.put(key, hash);
        }
        return hash;
    }

    static String sha1(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            byte[] buffer = new byte[65536];
            int read;
            while ((read = in.read(buffer)) > 0) {
                digest.update(buffer, 0, read);
            }
            StringBuilder hex = new StringBuilder();
            for (byte b : digest.digest()) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            return null;
        }
    }

    static Project parse(JsonObject o) {
        List<GalleryImage> gallery = new ArrayList<>();
        if (o.has("gallery") && o.get("gallery").isJsonArray()) {
            for (JsonElement g : o.getAsJsonArray("gallery")) {
                JsonObject image = g.getAsJsonObject();
                gallery.add(new GalleryImage(str(image, "url"), str(image, "raw_url"), str(image, "title"), str(image, "description")));
            }
        }
        List<String> categories = new ArrayList<>();
        if (o.has("categories") && o.get("categories").isJsonArray()) {
            o.getAsJsonArray("categories").forEach(c -> categories.add(c.getAsString()));
        }
        return new Project(str(o, "id"), str(o, "slug"), str(o, "title"), str(o, "body"),
                // (el icono original: el normal suele ser WEBP, que Minecraft no puede leer)
                str(o, "raw_icon_url") != null ? str(o, "raw_icon_url") : str(o, "icon_url"), gallery,
                o.has("downloads") ? o.get("downloads").getAsLong() : 0, o.has("followers") ? o.get("followers").getAsLong() : 0, categories,
                CreatorLinks.read(o));
    }

    static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? null : e.getAsString();
    }

    private static final class NotFound extends Exception {
        NotFound() {
            super("404");
        }
    }

    static JsonElement getJson(String url) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).header("User-Agent", USER_AGENT).timeout(Duration.ofSeconds(15)).GET().build();
        return send(request);
    }

    static JsonElement postJson(String url, String json) throws Exception {
        return postJson(url, json, Duration.ofSeconds(20));
    }

    static JsonElement postJson(String url, String json, Duration timeout) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).header("User-Agent", USER_AGENT).header("Content-Type", "application/json")
                .timeout(timeout).POST(HttpRequest.BodyPublishers.ofString(json)).build();
        return send(request);
    }

    private static JsonElement send(HttpRequest request) throws Exception {
        requireOnline();
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() == 404) {
            throw new NotFound();
        }
        if (response.statusCode() / 100 != 2) {
            throw new IllegalStateException("HTTP " + response.statusCode());
        }
        return JsonParser.parseString(response.body());
    }

    // Con la opción "useModrinth" apagada, el mod no se conecta a internet para nada
    private static void requireOnline() {
        if (!Config.USE_MODRINTH.get()) {
            throw new IllegalStateException("Modrinth is turned off in the settings");
        }
    }

    // ¿Es un archivo de Modrinth? Las imágenes y los mods solo se descargan de aquí
    static boolean isCdn(String url) {
        return url.startsWith("https://cdn.modrinth.com/");
    }

    // Abre la descarga de un archivo (en el hilo que llama; hay que cerrarla)
    static InputStream open(String url) throws Exception {
        requireOnline();
        if (!isCdn(url)) {
            throw new IllegalArgumentException("Not a Modrinth file: " + url);
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(url)).header("User-Agent", USER_AGENT).timeout(Duration.ofSeconds(30)).GET().build();
        HttpResponse<InputStream> response = HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
        if (response.statusCode() / 100 != 2) {
            response.body().close();
            throw new IllegalStateException("HTTP " + response.statusCode());
        }
        return response.body();
    }

    // Descarga los bytes de una imagen, de 16 MB como mucho (en el hilo que llama)
    static byte[] download(String url) throws Exception {
        try (InputStream in = open(url)) {
            return in.readNBytes(16 << 20);
        }
    }

    static ExecutorService pool() {
        return POOL;
    }
}
