package com.comfyghoster.comfysmodmenu.client;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

// LOS ICONOS DE LOS MODS, cargados SOLO cuando se ven (con 600 mods, cargarlos todos de golpe tardaría y gastaría memoria de vídeo):
// - la lista pide el icono de cada fila visible; se lee en segundo plano (abrir el archivo y decodificar la imagen)
// - en el hilo de dibujo se convierte en textura, unas pocas por fotograma (para no dar tirones)
// - los logos grandes se reducen a 64 píxeles (en la lista se ven a 16 y en el detalle a 40)
// Se guardan mientras dura el juego (volver a abrir la lista es instantáneo)
public final class ModIcons {
    private static final int MAX_SIZE = 64;
    private static final int UPLOADS_PER_FRAME = 6;

    // Un icono listo: su textura y su tamaño (los logos no siempre son cuadrados)
    record Icon(ResourceLocation texture, int width, int height) {
    }

    private static final Icon NONE = new Icon(null, 0, 0);
    private static final Map<String, Icon> CACHE = new HashMap<>();
    private record Loaded(String key, NativeImage image) {
    }
    private static final ConcurrentLinkedQueue<Loaded> READY = new ConcurrentLinkedQueue<>();
    private static int counter;

    private ModIcons() {
    }

    private static String key(ModEntry entry) {
        return entry.loaded() ? "mod:" + entry.id : "file:" + entry.file.getFileName();
    }

    // El icono de un mod: null = aún cargando (se pide si hace falta); NONE (texture null) = no tiene
    static Icon get(ModEntry entry) {
        String key = key(entry);
        Icon icon = CACHE.get(key);
        if (icon != null) {
            return icon;
        }
        CACHE.put(key, NONE);
        if (entry.logo == null || entry.logo.isBlank()) {
            return NONE;
        }
        // (marcado como "cargando" hasta que llegue)
        CACHE.put(key, LOADING);
        Util.backgroundExecutor().execute(() -> {
            NativeImage image = null;
            try (InputStream in = entry.openLogo()) {
                if (in != null) {
                    image = shrink(NativeImage.read(in));
                }
            } catch (Exception e) {
                // (logo roto o que no es PNG: se queda sin icono)
            }
            READY.add(new Loaded(key, image));
        });
        return null;
    }

    private static final Icon LOADING = new Icon(null, -1, -1);

    static boolean isLoading(Icon icon) {
        return icon == null || icon == LOADING;
    }

    private static NativeImage shrink(NativeImage image) {
        int w = image.getWidth();
        int h = image.getHeight();
        if (w <= MAX_SIZE && h <= MAX_SIZE) {
            return image;
        }
        float k = MAX_SIZE / (float) Math.max(w, h);
        int nw = Math.max(1, Math.round(w * k));
        int nh = Math.max(1, Math.round(h * k));
        NativeImage small = new NativeImage(nw, nh, false);
        image.resizeSubRectTo(0, 0, w, h, small);
        image.close();
        return small;
    }

    // Cada fotograma (desde la pantalla): convierte en textura unas pocas imágenes ya leídas
    static void pump() {
        for (int i = 0; i < UPLOADS_PER_FRAME; i++) {
            Loaded loaded = READY.poll();
            if (loaded == null) {
                return;
            }
            if (loaded.image() == null) {
                CACHE.put(loaded.key(), NONE);
                continue;
            }
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath("comfysmodmenu", "icon/" + counter++);
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(loaded.image()));
            CACHE.put(loaded.key(), new Icon(id, loaded.image().getWidth(), loaded.image().getHeight()));
        }
    }

    // Al cambiar un mod desactivado de nombre de archivo, su icono sigue valiendo
    static void rename(String oldFileName, String newFileName) {
        Icon icon = CACHE.remove("file:" + oldFileName);
        if (icon != null) {
            CACHE.put("file:" + newFileName, icon);
        }
    }
}
