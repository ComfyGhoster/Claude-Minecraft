package com.comfyghoster.comfysatlas.client.map;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;

import org.jetbrains.annotations.Nullable;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

// EL MAPA DE LEJOS: de cada región explorada, una copia pequeña (un píxel cada 4 bloques), para poder alejar el mapa miles de bloques sin tener en memoria
// cientos de imágenes grandes. Las regiones que no están en memoria se leen del disco y se encogen en otro hilo, y van apareciendo según llegan; las que sí
// están (donde se está explorando) se vuelven a encoger cada poco si han cambiado
public final class MapFar {
    // Por debajo de este zoom, el mapa grande se dibuja con estas copias
    public static final float ZOOM = 0.2f;
    public static final int SIZE = 128;
    private static final int STEP = MapRegion.SIZE / SIZE;
    private static final long REFRESH_MS = 1500L;

    public static final class Piece {
        // (ARGB, 0 = sin explorar)
        private final int[] pixels;
        private final boolean[] explored;
        private int version;
        private long madeAt;
        @Nullable
        private DynamicTexture texture;
        private ResourceLocation id;

        private Piece(int[] pixels, int version) {
            this.pixels = pixels;
            this.version = version;
            int cell = MapRegion.CELL / STEP;
            explored = new boolean[MapRegion.CELLS * MapRegion.CELLS];
            for (int i = 0; i < pixels.length; i++) {
                if (pixels[i] != 0) {
                    explored[i / SIZE / cell * MapRegion.CELLS + i % SIZE / cell] = true;
                }
            }
        }

        boolean explored(int cellX, int cellZ) {
            return explored[cellZ * MapRegion.CELLS + cellX];
        }

        // La textura (se sube la primera vez que se dibuja)
        public ResourceLocation texture() {
            if (texture == null) {
                NativeImage image = new NativeImage(NativeImage.Format.RGBA, SIZE, SIZE, false);
                for (int i = 0; i < pixels.length; i++) {
                    image.setPixelRGBA(i % SIZE, i / SIZE, MapRegion.argbToAbgr(pixels[i]));
                }
                texture = new DynamicTexture(image);
                id = ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "map/far_" + counter++);
                Minecraft.getInstance().getTextureManager().register(id, texture);
            }
            return id;
        }

        private void release() {
            if (texture != null) {
                Minecraft.getInstance().getTextureManager().release(id);
                texture = null;
            }
        }
    }

    private record Read(long key, int generation, @Nullable int[] pixels) {
    }

    private static final Map<Long, Piece> PIECES = new HashMap<>();
    // Las regiones que hay en el disco, y las que ya se han pedido
    private static final Set<Long> ON_DISK = new HashSet<>();
    private static final Set<Long> ASKED = new HashSet<>();
    private static final Queue<Read> READY = new ConcurrentLinkedQueue<>();
    private static volatile int generation;
    private static int counter;
    private static long lastShrink;
    // (la última preguntada en este tick: los píxeles vecinos casi siempre caen en la misma)
    private static long nearKey;
    private static boolean nearKnown;
    @Nullable
    private static Piece near;
    @Nullable
    private static Path folder;
    @Nullable
    private static Executor io;

    private MapFar() {
    }

    // Otro mundo u otra dimensión (folder = su carpeta; null = ninguno o no se guarda lo explorado)
    public static void open(@Nullable Path dir, Executor executor) {
        generation++;
        nearKnown = false;
        near = null;
        PIECES.values().forEach(Piece::release);
        PIECES.clear();
        ON_DISK.clear();
        ASKED.clear();
        READY.clear();
        folder = dir;
        io = executor;
        if (dir == null || !Files.isDirectory(dir)) {
            return;
        }
        try (DirectoryStream<Path> files = Files.newDirectoryStream(dir, "r.*.png")) {
            for (Path file : files) {
                String[] part = file.getFileName().toString().split("\\.");
                if (part.length == 4) {
                    ON_DISK.add(MapRegion.key(Integer.parseInt(part[1]), Integer.parseInt(part[2])));
                }
            }
        } catch (IOException | NumberFormatException e) {
            ComfysAtlas.LOGGER.warn("[Comfy's Atlas] Could not list {}: {}", dir, e.getMessage());
        }
    }

    // Cada tick: lo que ha llegado del disco
    static void tick() {
        nearKnown = false;
        for (Read read = READY.poll(); read != null; read = READY.poll()) {
            if (read.generation == generation && read.pixels != null) {
                PIECES.putIfAbsent(read.key, new Piece(read.pixels, 0));
            }
        }
    }

    // La copia de esa región, o null si no está explorada o aún está de camino
    @Nullable
    public static Piece get(int rx, int rz) {
        long key = MapRegion.key(rx, rz);
        Piece piece = PIECES.get(key);
        MapRegion region = MapStore.peek(rx, rz);
        if (region != null) {
            long now = System.currentTimeMillis();
            // (encoger una cuesta un par de milisegundos: como mucho, una cada 50)
            if ((piece == null || piece.version != region.version && now - piece.madeAt > REFRESH_MS) && now - lastShrink >= 50L) {
                lastShrink = now;
                keep(region);
                piece = PIECES.get(key);
            }
            return piece;
        }
        if (piece == null && folder != null && ON_DISK.contains(key) && ASKED.add(key)) {
            Path file = folder.resolve(MapStore.fileName(rx, rz));
            int asked = generation;
            io.execute(() -> {
                int[] pixels = null;
                if (asked == generation) {
                    try (InputStream in = Files.newInputStream(file); NativeImage image = NativeImage.read(in)) {
                        if (image.getWidth() == MapRegion.SIZE && image.getHeight() == MapRegion.SIZE) {
                            pixels = shrink(image);
                        }
                    } catch (IOException | RuntimeException e) {
                        ComfysAtlas.LOGGER.warn("[Comfy's Atlas] Could not read {}: {}", file, e.getMessage());
                    }
                }
                READY.add(new Read(key, asked, pixels));
            });
        }
        return piece;
    }

    // Una región que está en memoria (y quizá a punto de soltarse): su copia, al día
    static void keep(MapRegion region) {
        Piece piece = new Piece(shrink(region.image), region.version);
        piece.madeAt = System.currentTimeMillis();
        Piece old = PIECES.put(MapRegion.key(region.rx, region.rz), piece);
        if (old != null) {
            old.release();
        }
    }

    // El color de un bloque (0 = sin explorar o aún sin cargar)
    static int sample(int x, int z) {
        int rx = x >> MapRegion.SHIFT;
        int rz = z >> MapRegion.SHIFT;
        long key = MapRegion.key(rx, rz);
        if (!nearKnown || key != nearKey) {
            near = get(rx, rz);
            nearKey = key;
            nearKnown = true;
        }
        Piece piece = near;
        return piece == null ? 0 : piece.pixels[(z & MapRegion.SIZE - 1) / STEP * SIZE + (x & MapRegion.SIZE - 1) / STEP];
    }

    // Cada píxel, la media de sus 16 bloques explorados
    private static int[] shrink(NativeImage image) {
        int[] out = new int[SIZE * SIZE];
        for (int z = 0; z < SIZE; z++) {
            for (int x = 0; x < SIZE; x++) {
                int n = 0;
                int r = 0;
                int g = 0;
                int b = 0;
                for (int j = 0; j < STEP; j++) {
                    for (int i = 0; i < STEP; i++) {
                        int c = image.getPixelRGBA(x * STEP + i, z * STEP + j);
                        if (c >>> 24 != 0) {
                            n++;
                            r += c & 255;
                            g += c >> 8 & 255;
                            b += c >> 16 & 255;
                        }
                    }
                }
                out[z * SIZE + x] = n == 0 ? 0 : 0xFF000000 | r / n << 16 | g / n << 8 | b / n;
            }
        }
        return out;
    }
}
