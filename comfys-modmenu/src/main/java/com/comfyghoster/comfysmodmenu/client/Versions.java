package com.comfyghoster.comfysmodmenu.client;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.comfyghoster.comfysmodmenu.ComfysModMenu;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

// TODAS LAS VERSIONES DE UN MOD en Modrinth para NeoForge y este Minecraft, de la más nueva a la más vieja, con su registro de cambios. Se piden
// al abrir la pestaña VERSIONES (solo las de ese mod) y se guardan mientras dura el juego
final class Versions {
    record Version(String id, String number, String type, String published, long downloads, String changelog, boolean installed) {
    }

    // versions = null mientras se piden; failed = no se pudo
    record Result(List<Version> versions, boolean failed) {
    }

    private static final Result LOADING = new Result(null, false);
    private static final Map<String, Result> RESULTS = new ConcurrentHashMap<>();

    private Versions() {
    }

    static Result of(ModEntry entry, String projectId) {
        Result known = RESULTS.putIfAbsent(projectId, LOADING);
        if (known != null) {
            return known;
        }
        Path file = Modrinth.fileOf(entry);
        Modrinth.pool().execute(() -> {
            try {
                String hash = file == null ? null : Modrinth.hash(file);
                List<Version> out = new ArrayList<>();
                for (JsonElement e : Modrinth.getJson(Modrinth.API + "/project/" + Shop.encode(projectId) + "/version?loaders="
                        + Shop.encode("[\"neoforge\"]") + "&game_versions=" + Shop.encode("[\"" + Shop.gameVersion() + "\"]")).getAsJsonArray()) {
                    JsonObject v = e.getAsJsonObject();
                    boolean installed = false;
                    for (JsonElement f : v.getAsJsonArray("files")) {
                        installed |= hash != null && hash.equals(Modrinth.str(f.getAsJsonObject().getAsJsonObject("hashes"), "sha1"));
                    }
                    out.add(new Version(Modrinth.str(v, "id"), String.valueOf(Modrinth.str(v, "version_number")),
                            String.valueOf(Modrinth.str(v, "version_type")), String.valueOf(Modrinth.str(v, "date_published")),
                            v.get("downloads").getAsLong(), Modrinth.str(v, "changelog"), installed));
                }
                out.sort(java.util.Comparator.comparing(Version::published).reversed());
                RESULTS.put(projectId, new Result(List.copyOf(out), false));
            } catch (Exception e) {
                ComfysModMenu.LOGGER.info("Comfy's Mod Menu: could not read the versions of {} ({})", projectId, e.toString());
                RESULTS.put(projectId, new Result(null, true));
            }
        });
        return LOADING;
    }

    static void retry(String projectId) {
        RESULTS.remove(projectId);
    }
}
