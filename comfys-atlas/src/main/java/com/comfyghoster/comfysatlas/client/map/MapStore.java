package com.comfyghoster.comfysatlas.client.map;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.jetbrains.annotations.Nullable;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.comfyghoster.comfysatlas.Config;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.world.level.storage.LevelResource;

// EL ALMACÉN DEL MAPA: las regiones de 512x512 de la dimensión actual, las MARCAS (puntos de muerte y chinchetas del jugador) y el
// guardado en disco de lo explorado: <juego>/comfysatlas/<mundo>/<dimensión>/r.<x>.<z>.png (una imagen por región) y
// <juego>/comfysatlas/<mundo>/markers.json. Para no dar tirones, las imágenes se codifican y escriben en un hilo aparte; en memoria se
// guardan como mucho MAX_LOADED regiones (las más lejanas y viejas se guardan y se sueltan)
public final class MapStore {
    public static final int MAX_LOADED = 24;

    // time = cuándo se puso, en la hora REAL del ordenador (milisegundos desde 1970; 0 = no se sabe: marcas de versiones anteriores)
    public record Marker(String type, String dimension, int x, int y, int z, String label, long time) {
        public boolean isDeath() {
            return type.equals("death");
        }
    }

    private static final Map<Long, MapRegion> REGIONS = new HashMap<>();
    private static final List<Marker> MARKERS = new ArrayList<>();
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "Comfy's Atlas map saver");
        thread.setDaemon(true);
        return thread;
    });
    @Nullable
    private static Path worldDir;
    @Nullable
    private static String dimension;
    private static long lastSave;

    private MapStore() {
    }

    // ---------- mundo y dimensión ----------

    // Se llama cada tick: si cambió de mundo o de dimensión, guarda lo anterior y empieza de nuevo
    public static void tick(Minecraft mc) {
        if (mc.level == null) {
            if (worldDir != null) {
                close();
            }
            return;
        }
        String dim = mc.level.dimension().location().toString();
        if (worldDir == null) {
            worldDir = mc.gameDirectory.toPath().resolve("comfysatlas").resolve(worldKey(mc));
            loadMarkers();
        }
        if (!dim.equals(dimension)) {
            saveAll(true);
            releaseAll();
            dimension = dim;
            MapFar.open(Config.SAVE_EXPLORED.get() ? dimensionDir() : null, IO);
            MapScanner.reset();
        }
        long now = System.currentTimeMillis();
        if (now - lastSave > 30_000L) {
            lastSave = now;
            saveAll(false);
        }
        evict(mc);
        MapFar.tick();
    }

    public static void close() {
        saveAll(true);
        saveMarkers();
        releaseAll();
        MARKERS.clear();
        worldDir = null;
        dimension = null;
        MapFar.open(null, IO);
        MapScanner.reset();
    }

    // Un nombre de carpeta para el mundo: la carpeta del mundo (un jugador) o la dirección del servidor
    private static String worldKey(Minecraft mc) {
        String key;
        if (mc.getSingleplayerServer() != null) {
            Path root = mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
            key = "sp_" + root.getFileName();
        } else {
            ServerData server = mc.getCurrentServer();
            key = "mp_" + (server != null ? server.ip : "unknown");
        }
        return key.replaceAll("[^A-Za-z0-9._-]", "_").toLowerCase(Locale.ROOT);
    }

    private static Path dimensionDir() {
        return worldDir.resolve(dimension.replace(':', '_').replace('/', '_'));
    }

    // ---------- regiones ----------

    @Nullable
    public static MapRegion get(int rx, int rz) {
        MapRegion region = REGIONS.get(MapRegion.key(rx, rz));
        if (region != null) {
            region.lastUsed = System.currentTimeMillis();
        }
        return region;
    }

    // (sin contar como usada)
    @Nullable
    static MapRegion peek(int rx, int rz) {
        return REGIONS.get(MapRegion.key(rx, rz));
    }

    // La región (la carga del disco o la crea vacía si no existe)
    @Nullable
    public static MapRegion getOrCreate(int rx, int rz) {
        if (worldDir == null || dimension == null) {
            return null;
        }
        long key = MapRegion.key(rx, rz);
        MapRegion region = REGIONS.get(key);
        if (region == null) {
            region = loadFromDisk(rx, rz);
            if (region == null) {
                region = MapRegion.empty(rx, rz);
            }
            REGIONS.put(key, region);
        }
        region.lastUsed = System.currentTimeMillis();
        return region;
    }

    // Para dibujar: la región si está en memoria, o si hay archivo en el disco (lo carga). No crea regiones vacías
    @Nullable
    public static MapRegion getForView(int rx, int rz) {
        MapRegion region = get(rx, rz);
        if (region == null && worldDir != null && dimension != null && Config.SAVE_EXPLORED.get()
                && Files.exists(dimensionDir().resolve(fileName(rx, rz)))) {
            region = getOrCreate(rx, rz);
        }
        return region;
    }

    public static Collection<MapRegion> loaded() {
        return REGIONS.values();
    }

    // Color ARGB del mapa en un bloque del mundo (0 = sin explorar)
    public static int sample(int x, int z) {
        MapRegion region = get(x >> MapRegion.SHIFT, z >> MapRegion.SHIFT);
        if (region == null) {
            // (lejos de donde estás: su copia pequeña)
            return MapFar.sample(x, z);
        }
        return region.getArgb(x & (MapRegion.SIZE - 1), z & (MapRegion.SIZE - 1));
    }

    // EL LIBRO ABIERTO enseña el mapa tal como estaba al abrirlo: las regiones cambiadas no se suben hasta cerrarlo. (Recién abierto, sí: lo pendiente)
    public static void uploadStill(int ticksOpen) {
        if (ticksOpen < 10 || MapScanner.pending() > 40) {
            uploadDirty();
        }
    }

    // Sube a la tarjeta las regiones cambiadas (como mucho 2 por llamada)
    public static void uploadDirty() {
        int budget = 2;
        for (MapRegion region : REGIONS.values()) {
            if (region.dirty && budget-- > 0) {
                region.upload();
            }
        }
    }

    private static void evict(Minecraft mc) {
        if (REGIONS.size() <= MAX_LOADED || mc.player == null) {
            return;
        }
        int prx = mc.player.getBlockX() >> MapRegion.SHIFT, prz = mc.player.getBlockZ() >> MapRegion.SHIFT;
        MapRegion oldest = null;
        for (MapRegion region : REGIONS.values()) {
            if (Math.abs(region.rx - prx) <= 1 && Math.abs(region.rz - prz) <= 1) {
                continue;
            }
            if (oldest == null || region.lastUsed < oldest.lastUsed) {
                oldest = region;
            }
        }
        if (oldest != null) {
            save(oldest);
            MapFar.keep(oldest);
            oldest.release();
            REGIONS.remove(MapRegion.key(oldest.rx, oldest.rz));
        }
    }

    private static void releaseAll() {
        for (MapRegion region : REGIONS.values()) {
            region.release();
        }
        REGIONS.clear();
    }

    // ---------- disco ----------

    static String fileName(int rx, int rz) {
        return "r." + rx + "." + rz + ".png";
    }

    @Nullable
    private static MapRegion loadFromDisk(int rx, int rz) {
        if (!Config.SAVE_EXPLORED.get()) {
            return null;
        }
        Path file = dimensionDir().resolve(fileName(rx, rz));
        if (!Files.exists(file)) {
            return null;
        }
        try (InputStream in = Files.newInputStream(file)) {
            NativeImage image = NativeImage.read(in);
            if (image.getWidth() != MapRegion.SIZE || image.getHeight() != MapRegion.SIZE) {
                image.close();
                return null;
            }
            return new MapRegion(rx, rz, image);
        } catch (IOException | RuntimeException e) {
            ComfysAtlas.LOGGER.warn("[Comfy's Atlas] Could not read {}: {}", file, e.getMessage());
            return null;
        }
    }

    private static void saveAll(boolean all) {
        if (worldDir == null || dimension == null) {
            return;
        }
        for (MapRegion region : REGIONS.values()) {
            if (region.unsaved) {
                save(region);
            }
        }
        if (all) {
            saveMarkers();
        }
    }

    // Copia los píxeles ahora (rápido) y los escribe como PNG en el hilo de guardado
    private static void save(MapRegion region) {
        if (!region.unsaved || !Config.SAVE_EXPLORED.get() || worldDir == null || dimension == null) {
            return;
        }
        region.unsaved = false;
        int[] pixels = region.image.getPixelsRGBA();
        Path file = dimensionDir().resolve(fileName(region.rx, region.rz));
        IO.execute(() -> {
            try (NativeImage copy = new NativeImage(NativeImage.Format.RGBA, MapRegion.SIZE, MapRegion.SIZE, false)) {
                for (int i = 0; i < pixels.length; i++) {
                    copy.setPixelRGBA(i & (MapRegion.SIZE - 1), i >> MapRegion.SHIFT, pixels[i]);
                }
                Files.createDirectories(file.getParent());
                copy.writeToFile(file);
            } catch (IOException | RuntimeException e) {
                ComfysAtlas.LOGGER.warn("[Comfy's Atlas] Could not save {}: {}", file, e.getMessage());
            }
        });
    }

    // ---------- marcas ----------

    public static List<Marker> markers() {
        return MARKERS;
    }

    public static void addMarker(Marker marker) {
        MARKERS.add(marker);
        // Puntos de muerte: solo los 5 últimos
        long deaths = MARKERS.stream().filter(m -> m.type().equals("death")).count();
        if (deaths > 5) {
            for (Iterator<Marker> it = MARKERS.iterator(); it.hasNext();) {
                if (it.next().type().equals("death")) {
                    it.remove();
                    break;
                }
            }
        }
        saveMarkers();
    }

    public static void removeMarker(Marker marker) {
        MARKERS.remove(marker);
        saveMarkers();
    }

    // La última muerte apuntada (en cualquier dimensión), o null
    @Nullable
    public static Marker lastDeath() {
        for (int i = MARKERS.size() - 1; i >= 0; i--) {
            if (MARKERS.get(i).type().equals("death")) {
                return MARKERS.get(i);
            }
        }
        return null;
    }

    @Nullable
    public static String dimension() {
        return dimension;
    }

    private static void loadMarkers() {
        MARKERS.clear();
        Path file = worldDir.resolve("markers.json");
        if (!Files.exists(file)) {
            return;
        }
        try {
            JsonArray array = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonArray();
            array.forEach(element -> {
                JsonObject o = element.getAsJsonObject();
                MARKERS.add(new Marker(o.get("type").getAsString(), o.get("dimension").getAsString(), o.get("x").getAsInt(),
                        o.get("y").getAsInt(), o.get("z").getAsInt(), o.has("label") ? o.get("label").getAsString() : "",
                        o.has("time") ? o.get("time").getAsLong() : 0L));
            });
        } catch (IOException | RuntimeException e) {
            ComfysAtlas.LOGGER.warn("[Comfy's Atlas] Could not read the markers: {}", e.getMessage());
        }
    }

    private static void saveMarkers() {
        if (worldDir == null) {
            return;
        }
        JsonArray array = new JsonArray();
        for (Marker m : MARKERS) {
            JsonObject o = new JsonObject();
            o.addProperty("type", m.type());
            o.addProperty("dimension", m.dimension());
            o.addProperty("x", m.x());
            o.addProperty("y", m.y());
            o.addProperty("z", m.z());
            o.addProperty("label", m.label());
            o.addProperty("time", m.time());
            array.add(o);
        }
        Path dir = worldDir;
        String text = array.toString();
        IO.execute(() -> {
            try {
                Files.createDirectories(dir);
                Files.writeString(dir.resolve("markers.json"), text, StandardCharsets.UTF_8);
            } catch (IOException e) {
                ComfysAtlas.LOGGER.warn("[Comfy's Atlas] Could not save the markers: {}", e.getMessage());
            }
        });
    }
}
