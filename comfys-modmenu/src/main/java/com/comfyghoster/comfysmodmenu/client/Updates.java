package com.comfyghoster.comfysmodmenu.client;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.comfyghoster.comfysmodmenu.ComfysModMenu;
import com.comfyghoster.comfysmodmenu.Config;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

// LAS ACTUALIZACIONES DE LOS MODS (API pública de Modrinth, sin clave). Con la huella (SHA-1) del jar de cada mod se hacen DOS preguntas en
// lote, para todos los mods a la vez:
//  1) POST /version_files        → qué versión de Modrinth es la que tienes instalada
//  2) POST /version_files/update → la versión más reciente para NeoForge y esta versión de Minecraft
// Si son distintas (y la nueva es más reciente), hay actualización. Los mods que no están en Modrinth no salen en ninguna de las dos.
// Todo en un hilo aparte, una sola vez por partida (se guarda en memoria); el botón "Comprobar de nuevo" lo repite. Aquí solo se
// avisa: descargar y cambiar el archivo lo hace Installer, cuando el jugador pulsa ACTUALIZAR. Si no hay conexión no pasa nada (solo un aviso discreto en la lista)
public final class Updates {
    private static final String API = "https://api.modrinth.com/v2";
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    enum State {
        IDLE, CHECKING, DONE, ERROR, DISABLED
    }

    // Una actualización: la versión que tienes y la nueva (con su registro de cambios, si lo trae)
    record Update(String projectId, String installedId, String installedNumber, String newId, String newNumber, String newName, String changelog,
            String published) {
        String pageUrl() {
            return "https://modrinth.com/mod/" + projectId + "/version/" + newId;
        }
    }

    private static volatile State state = State.IDLE;
    // Huella del jar → su actualización (solo los que tienen)
    private static volatile Map<String, Update> byHash = Map.of();
    // El jar de cada mod → su huella (para encontrar la actualización de cada mod de la lista)
    private static final Map<Path, String> HASH_OF = new ConcurrentHashMap<>();
    private static List<ModEntry> lastMods = List.of();
    // Sube cada vez que hay datos nuevos (la pantalla rehace su lista y sus contadores)
    private static volatile int version;

    private Updates() {
    }

    private static boolean enabled() {
        return Config.USE_MODRINTH.get() && Config.CHECK_UPDATES.get();
    }

    static State state() {
        return enabled() ? state : State.DISABLED;
    }

    static int version() {
        return version;
    }

    // La actualización de un mod (o null si no tiene, no está en Modrinth o aún no se sabe)
    static Update of(ModEntry entry) {
        return ofFile(Modrinth.fileOf(entry));
    }

    // Lo mismo, por su archivo
    static Update ofFile(Path file) {
        if (!enabled()) {
            return null;
        }
        String hash = file == null ? null : HASH_OF.get(file.toAbsolutePath().normalize());
        return hash == null ? null : byHash.get(hash);
    }

    // Empieza la comprobación (solo la primera vez por partida y si está activada en los ajustes)
    static synchronized void start(List<ModEntry> mods) {
        lastMods = List.copyOf(mods);
        if (state != State.IDLE || !enabled()) {
            return;
        }
        launch();
    }

    // "Comprobar de nuevo": vuelve a preguntar (si no se está preguntando ya)
    static synchronized void recheck() {
        if (state == State.CHECKING || !enabled()) {
            return;
        }
        launch();
    }

    private static void launch() {
        state = State.CHECKING;
        version++;
        List<ModEntry> mods = lastMods;
        Thread thread = new Thread(() -> run(mods), "ComfysModMenu-updates");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        thread.start();
    }

    private static void run(List<ModEntry> mods) {
        try {
            // Las huellas de los jars, sin repetir (varios mods pueden ir en el mismo archivo)
            LinkedHashSet<String> hashes = new LinkedHashSet<>();
            for (ModEntry entry : mods) {
                Path file = Modrinth.fileOf(entry);
                if (file == null) {
                    continue;
                }
                Path key = file.toAbsolutePath().normalize();
                String hash = Modrinth.hash(key);
                if (hash != null) {
                    HASH_OF.put(key, hash);
                    hashes.add(hash);
                }
            }
            Map<String, Update> found = new HashMap<>();
            List<String> all = new ArrayList<>(hashes);
            String game = net.minecraft.SharedConstants.getCurrentVersion().getName();
            // (en trozos de 300 huellas por petición)
            for (int i = 0; i < all.size(); i += 300) {
                List<String> part = all.subList(i, Math.min(all.size(), i + 300));
                JsonArray array = new JsonArray();
                part.forEach(array::add);
                JsonObject installedBody = new JsonObject();
                installedBody.add("hashes", array);
                installedBody.addProperty("algorithm", "sha1");
                JsonObject updateBody = installedBody.deepCopy();
                JsonArray loaders = new JsonArray();
                loaders.add("neoforge");
                updateBody.add("loaders", loaders);
                JsonArray games = new JsonArray();
                games.add(game);
                updateBody.add("game_versions", games);
                JsonElement installed = Modrinth.postJson(API + "/version_files", installedBody.toString(), TIMEOUT);
                JsonElement latest = Modrinth.postJson(API + "/version_files/update", updateBody.toString(), TIMEOUT);
                if (!installed.isJsonObject() || !latest.isJsonObject()) {
                    continue;
                }
                for (String hash : part) {
                    JsonObject have = object(installed.getAsJsonObject(), hash);
                    JsonObject next = object(latest.getAsJsonObject(), hash);
                    if (have == null || next == null) {
                        continue;
                    }
                    String haveId = str(have, "id");
                    String nextId = str(next, "id");
                    if (haveId == null || nextId == null || haveId.equals(nextId) || !newer(str(next, "date_published"), str(have, "date_published"))) {
                        continue;
                    }
                    found.put(hash, new Update(str(next, "project_id"), haveId, str(have, "version_number"), nextId, str(next, "version_number"),
                            str(next, "name"), str(next, "changelog"), str(next, "date_published")));
                }
            }
            byHash = Map.copyOf(found);
            state = State.DONE;
            ComfysModMenu.LOGGER.info("Comfy's Mod Menu: {} mods have an update on Modrinth (out of {} files)", found.size(), all.size());
        } catch (Exception e) {
            state = State.ERROR;
            ComfysModMenu.LOGGER.info("Comfy's Mod Menu: no se pudo comprobar si hay actualizaciones ({})", e.toString());
        }
        version++;
    }

    // ¿La nueva es más reciente que la instalada? (si no se sabe la fecha, se da por buena)
    static boolean newer(String next, String have) {
        if (next == null || have == null) {
            return true;
        }
        try {
            return Instant.parse(next).isAfter(Instant.parse(have));
        } catch (RuntimeException e) {
            return next.compareTo(have) > 0;
        }
    }

    private static JsonObject object(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    private static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? null : e.getAsString();
    }
}
