package com.comfyghoster.comfysmonitor.core;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

// INFORMACIÓN DE MODRINTH (opcional, solo si se pulsa el botón): las categorías de cada mod, su descripción corta y si hay una versión
// más nueva para NeoForge 1.21.1. Se usa la API pública de Modrinth (no hace falta cuenta ni clave), igual que hace Modrinth App:
// SOLO se envían las huellas SHA-1 de los archivos .jar (no se envía tu nombre, ni rutas, ni nada más). El resultado se guarda en
// comfysmonitor/analisis-cache.json. Sin internet, simplemente se avisa
public final class ModrinthLookup {
    private ModrinthLookup() {
    }

    private static final String API = "https://api.modrinth.com/v2";
    // (un nombre genérico del programa, sin datos de nadie)
    private static final String USER_AGENT = "ComfysMonitor/" + version() + " (modpack analysis)";
    // (una respuesta normal ocupa como mucho unos pocos MB: más que esto no se lee)
    private static final int MAX_BYTES = 32 * 1024 * 1024;
    public static volatile boolean busy;
    public static volatile long lastWhen;

    public static void fetchAsync() {
        ModAnalysis.Result r = ModAnalysis.result;
        if (busy || r == null) {
            return;
        }
        busy = true;
        ModAnalysis.onlineStatus = L.get("comfysmonitor.analysis.online_busy");
        Thread t = new Thread(() -> {
            try {
                List<String> hashes = new ArrayList<>();
                for (ModAnalysis.Mod m : r.mods()) {
                    if (m.sha1() != null && !m.sha1().isEmpty()) {
                        hashes.add(m.sha1());
                    }
                }
                int[] counts = fetch(hashes);
                lastWhen = System.currentTimeMillis();
                ModAnalysis.onlineStatus = L.f("comfysmonitor.analysis.online_ok", counts[0], hashes.size(), counts[1]);
            } catch (Throwable e) {
                ModAnalysis.onlineStatus = L.f("comfysmonitor.analysis.online_error", e.getClass().getSimpleName());
                Monitor.LOG.info("[Comfy's Monitor] No se pudo consultar Modrinth: {}", e.toString());
            } finally {
                busy = false;
                ModAnalysis.attachOnline();
            }
        }, "Comfy's Monitor Modrinth");
        t.setDaemon(true);
        t.start();
    }

    // Devuelve [mods encontrados, con actualización]
    private static int[] fetch(List<String> hashes) throws Exception {
        if (hashes.isEmpty()) {
            return new int[2];
        }
        // 1) ¿De qué versión de Modrinth es cada .jar?
        JsonObject body = new JsonObject();
        body.add("hashes", array(hashes));
        body.addProperty("algorithm", "sha1");
        JsonObject versions = request("POST", "/version_files", body.toString()).getAsJsonObject();
        Map<String, String> projectOf = new HashMap<>();
        Map<String, String> versionOf = new HashMap<>();
        for (var e : versions.entrySet()) {
            JsonObject v = e.getValue().getAsJsonObject();
            projectOf.put(e.getKey(), v.get("project_id").getAsString());
            versionOf.put(e.getKey(), v.get("id").getAsString());
        }
        // 2) Los datos de cada proyecto (de 50 en 50)
        Map<String, JsonObject> projects = new HashMap<>();
        List<String> ids = new ArrayList<>(new java.util.LinkedHashSet<>(projectOf.values()));
        for (int i = 0; i < ids.size(); i += 50) {
            String list = array(ids.subList(i, Math.min(ids.size(), i + 50))).toString();
            JsonArray found = request("GET", "/projects?ids=" + URLEncoder.encode(list, StandardCharsets.UTF_8), null).getAsJsonArray();
            for (JsonElement p : found) {
                projects.put(p.getAsJsonObject().get("id").getAsString(), p.getAsJsonObject());
            }
        }
        // 3) ¿Hay una versión más nueva para NeoForge 1.21.1?
        JsonObject updateBody = new JsonObject();
        updateBody.add("hashes", array(new ArrayList<>(projectOf.keySet())));
        updateBody.addProperty("algorithm", "sha1");
        updateBody.add("loaders", array(List.of("neoforge")));
        updateBody.add("game_versions", array(List.of("1.21.1")));
        JsonObject latest = new JsonObject();
        try {
            latest = request("POST", "/version_files/update", updateBody.toString()).getAsJsonObject();
        } catch (Throwable ignored) {
            // (sin datos de actualizaciones: el resto sirve igual)
        }
        int found = 0;
        int updates = 0;
        for (var e : projectOf.entrySet()) {
            JsonObject p = projects.get(e.getValue());
            if (p == null) {
                continue;
            }
            found++;
            List<String> cats = new ArrayList<>();
            if (p.get("categories") instanceof JsonArray list) {
                for (JsonElement c : list) {
                    cats.add(c.getAsString());
                }
            }
            String newest = "";
            boolean update = false;
            if (latest.has(e.getKey())) {
                JsonObject v = latest.getAsJsonObject(e.getKey());
                newest = text(v, "version_number");
                update = !v.get("id").getAsString().equals(versionOf.get(e.getKey()));
            }
            if (update) {
                updates++;
            }
            ModAnalysis.ONLINE.put(e.getKey(), new ModAnalysis.Online(e.getValue(), text(p, "title"),
                    text(p, "description"), cats, newest, update));
        }
        return new int[] { found, updates };
    }

    private static String version() {
        try {
            return net.neoforged.fml.ModList.get().getModContainerById(com.comfyghoster.comfysmonitor.ComfysMonitor.MODID)
                    .map(c -> c.getModInfo().getVersion().toString()).orElse("1");
        } catch (Throwable t) {
            return "1";
        }
    }

    private static String text(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }

    private static JsonArray array(List<String> values) {
        JsonArray a = new JsonArray();
        for (String v : values) {
            a.add(v);
        }
        return a;
    }

    private static JsonElement request(String method, String path, String body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) URI.create(API + path).toURL().openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(10_000);
        c.setReadTimeout(20_000);
        c.setRequestProperty("User-Agent", USER_AGENT);
        c.setRequestProperty("Accept", "application/json");
        try {
            return exchange(c, body);
        } finally {
            c.disconnect();
        }
    }

    private static JsonElement exchange(HttpURLConnection c, String body) throws Exception {
        if (body != null) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            try (OutputStream out = c.getOutputStream()) {
                out.write(body.getBytes(StandardCharsets.UTF_8));
            }
        }
        int code = c.getResponseCode();
        if (code != 200) {
            throw new java.io.IOException("HTTP " + code);
        }
        try (InputStream in = c.getInputStream()) {
            byte[] data = in.readNBytes(MAX_BYTES + 1);
            if (data.length > MAX_BYTES) {
                throw new java.io.IOException("respuesta demasiado grande");
            }
            return JsonParser.parseString(new String(data, StandardCharsets.UTF_8));
        }
    }
}
