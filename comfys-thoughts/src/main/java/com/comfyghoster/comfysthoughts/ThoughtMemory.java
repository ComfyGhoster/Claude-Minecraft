package com.comfyghoster.comfysthoughts;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashSet;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.loading.FMLPaths;

// Recuerda en un archivo (config/comfysthoughts-memory.json) en qué mundos ya viste tu primer diamante,
// para que esa primera vez suene siempre y las siguientes solo a veces
public final class ThoughtMemory {
    private static final Set<String> DIAMOND_WORLDS = new HashSet<>();
    private static boolean loaded;

    private ThoughtMemory() {
    }

    // Identifica el mundo actual: la carpeta de la partida en un mundo local, o la dirección en un servidor
    private static String worldKey(Minecraft mc) {
        IntegratedServer server = mc.getSingleplayerServer();
        if (server != null) {
            Path folder = server.getWorldPath(LevelResource.ROOT).normalize().getFileName();
            return "sp:" + (folder == null ? "unknown" : folder.toString());
        }
        ServerData data = mc.getCurrentServer();
        return data == null ? "unknown" : "mp:" + data.ip;
    }

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve("comfysthoughts-memory.json");
    }

    private static void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        Path file = file();
        if (!Files.exists(file)) {
            return;
        }
        try {
            JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            if (root.has("diamondWorlds")) {
                for (JsonElement element : root.getAsJsonArray("diamondWorlds")) {
                    DIAMOND_WORLDS.add(element.getAsString());
                }
            }
        } catch (Exception e) {
            ComfysThoughts.LOGGER.warn("Could not read comfysthoughts-memory.json, starting empty", e);
        }
    }

    public static boolean hasSeenDiamond(Minecraft mc) {
        load();
        return DIAMOND_WORLDS.contains(worldKey(mc));
    }

    public static void markDiamondSeen(Minecraft mc) {
        load();
        if (!DIAMOND_WORLDS.add(worldKey(mc))) {
            return;
        }
        JsonArray worlds = new JsonArray();
        DIAMOND_WORLDS.forEach(worlds::add);
        JsonObject root = new JsonObject();
        root.add("diamondWorlds", worlds);
        try {
            // Primero en un archivo aparte y luego se cambia por el bueno: si el juego se cierra a la mitad, no queda a medio escribir
            Path temp = file().resolveSibling("comfysthoughts-memory.json.tmp");
            Files.writeString(temp, root.toString(), StandardCharsets.UTF_8);
            Files.move(temp, file(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            ComfysThoughts.LOGGER.warn("Could not save comfysthoughts-memory.json", e);
        }
    }
}
