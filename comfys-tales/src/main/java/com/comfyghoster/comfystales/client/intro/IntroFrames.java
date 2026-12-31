package com.comfyghoster.comfystales.client.intro;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import com.comfyghoster.comfystales.ComfysTales;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

// Los fotogramas de la intro grabada (IntroRecorder) y su reproducción.
// Están en <carpeta del juego>/comfystales/intro/: frames/0000.jpg, 0001.jpg... y intro.properties (cuántos y a qué velocidad).
// Igual que un vídeo, pero hecho de imágenes: un hilo aparte va leyendo (descomprimiendo) los siguientes fotogramas mientras se
// ve el actual, y en cada fotograma de pantalla se sube a la tarjeta gráfica el que toca. Así no se carga todo en memoria (serían
// cientos de megas) y la reproducción no se atasca.
public final class IntroFrames implements AutoCloseable {
    // Cuántos fotogramas se tienen leídos por delante del actual
    private static final int AHEAD = 8;

    public static Path dir() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("comfystales").resolve("intro");
    }

    static Path frame(Path framesDir, int index) {
        return framesDir.resolve(String.format("%04d.jpg", index));
    }

    // null si no hay intro grabada (o está incompleta)
    public static IntroFrames open() {
        Path dir = dir();
        Path props = dir.resolve("intro.properties");
        if (!Files.isRegularFile(props)) {
            return null;
        }
        try (Reader reader = Files.newBufferedReader(props)) {
            Properties p = new Properties();
            p.load(reader);
            int count = Integer.parseInt(p.getProperty("frames", "0"));
            int fps = Integer.parseInt(p.getProperty("fps", "30"));
            Path frames = dir.resolve("frames");
            if (count < 2 || fps < 1 || !Files.isRegularFile(frame(frames, 0)) || !Files.isRegularFile(frame(frames, count - 1))) {
                return null;
            }
            return new IntroFrames(frames, count, fps);
        } catch (IOException | RuntimeException e) {
            ComfysTales.LOGGER.warn("The recorded intro in {} could not be read; using the built-in one", dir, e);
            return null;
        }
    }

    private final Path framesDir;
    private final int count;
    private final int fps;
    private final ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "dynamic/intro_frame");
    private final ExecutorService pool;
    private final Map<Integer, NativeImage> ready = new ConcurrentHashMap<>();
    private final Set<Integer> requested = ConcurrentHashMap.newKeySet();
    private DynamicTexture texture;
    private int shown = -1;
    private int width;
    private int height;
    private volatile boolean closed;

    private IntroFrames(Path framesDir, int count, int fps) {
        this.framesDir = framesDir;
        this.count = count;
        this.fps = fps;
        this.pool = Executors.newFixedThreadPool(2, runnable -> {
            Thread thread = new Thread(runnable, "Comfy's Tales intro frames");
            thread.setDaemon(true);
            return thread;
        });
        for (int i = 0; i < AHEAD; i++) {
            request(i);
        }
    }

    public int count() {
        return count;
    }

    public int fps() {
        return fps;
    }

    public float seconds() {
        return count / (float) fps;
    }

    public ResourceLocation texture() {
        return id;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public boolean hasFrame() {
        return shown >= 0;
    }

    // ¿Están listos los primeros fotogramas? (para no empezar a trompicones)
    public boolean primed() {
        for (int i = 0; i < Math.min(AHEAD, count); i++) {
            if (!ready.containsKey(i)) {
                return false;
            }
        }
        return true;
    }

    private void request(int index) {
        if (index < 0 || index >= count || closed || !requested.add(index)) {
            return;
        }
        pool.execute(() -> {
            if (closed) {
                return;
            }
            try {
                NativeImage image = readJpg(frame(framesDir, index));
                if (closed) {
                    image.close();
                } else {
                    ready.put(index, image);
                    // (si se cerró justo ahora, nadie más la soltaría)
                    if (closed && ready.remove(index, image)) {
                        image.close();
                    }
                }
            } catch (IOException | RuntimeException e) {
                if (!closed) {
                    ComfysTales.LOGGER.warn("Intro frame {} could not be read", index, e);
                }
            }
        });
    }

    // Lee un JPG con stb (la librería de imágenes que trae Minecraft). NativeImage.read de Minecraft solo acepta PNG
    static NativeImage readJpg(Path file) throws IOException {
        byte[] bytes = Files.readAllBytes(file);
        ByteBuffer data = MemoryUtil.memAlloc(bytes.length);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            data.put(bytes).flip();
            IntBuffer w = stack.mallocInt(1);
            IntBuffer h = stack.mallocInt(1);
            IntBuffer channels = stack.mallocInt(1);
            ByteBuffer pixels = STBImage.stbi_load_from_memory(data, w, h, channels, 4);
            if (pixels == null) {
                throw new IOException("Could not decode " + file.getFileName() + ": " + STBImage.stbi_failure_reason());
            }
            try {
                int width = w.get(0);
                int height = h.get(0);
                NativeImage image = new NativeImage(NativeImage.Format.RGBA, width, height, false);
                // Los bytes R, G, B, A leídos como número en el orden del procesador dan justo el formato de NativeImage (ABGR)
                IntBuffer rgba = pixels.order(ByteOrder.nativeOrder()).asIntBuffer();
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        image.setPixelRGBA(x, y, rgba.get(y * width + x));
                    }
                }
                return image;
            } finally {
                STBImage.stbi_image_free(pixels);
            }
        } finally {
            MemoryUtil.memFree(data);
        }
    }

    // Pone en la textura el fotograma "index" (o el más cercano anterior que ya esté leído). Hay que llamarlo desde el hilo de
    // dibujo
    public void show(int index) {
        index = Math.min(index, count - 1);
        for (int i = index; i < index + AHEAD; i++) {
            request(i);
        }
        if (index == shown) {
            return;
        }
        // El más reciente que esté listo sin pasarse
        NativeImage image = null;
        int found = -1;
        for (int i = index; i > shown; i--) {
            NativeImage candidate = ready.remove(i);
            if (candidate != null) {
                image = candidate;
                found = i;
                break;
            }
        }
        // Los anteriores ya no sirven
        for (Map.Entry<Integer, NativeImage> entry : ready.entrySet()) {
            if (entry.getKey() < index && ready.remove(entry.getKey(), entry.getValue())) {
                entry.getValue().close();
            }
        }
        if (image == null) {
            return;
        }
        if (texture == null || image.getWidth() != width || image.getHeight() != height) {
            width = image.getWidth();
            height = image.getHeight();
            texture = new DynamicTexture(image);
            Minecraft.getInstance().getTextureManager().register(id, texture);
            texture.setFilter(true, false);
        } else {
            texture.setPixels(image);
            texture.upload();
        }
        shown = found;
    }

    @Override
    public void close() {
        closed = true;
        pool.shutdownNow();
        for (NativeImage image : ready.values()) {
            image.close();
        }
        ready.clear();
        if (texture != null) {
            Minecraft.getInstance().getTextureManager().release(id);
            texture = null;
        }
    }
}
