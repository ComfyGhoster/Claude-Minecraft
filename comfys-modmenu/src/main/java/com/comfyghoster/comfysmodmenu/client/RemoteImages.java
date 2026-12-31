package com.comfyghoster.comfysmodmenu.client;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

import javax.imageio.ImageIO;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

// IMÁGENES DE INTERNET (iconos y galería de Modrinth): se descargan en segundo plano y se convierten en texturas en el hilo de dibujo.
// Minecraft solo lee PNG: los JPEG (y GIF) se pasan a PNG en memoria con Java; los WEBP no se pueden leer (se muestra un aviso para
// abrirla en el navegador). Las grandes se reducen (miniaturas a 256 píxeles, vistas grandes a 1024). Las de la galería se liberan al cerrar
// la lista; los iconos se guardan mientras dura el juego
public final class RemoteImages {
    record Image(ResourceLocation texture, int width, int height) {
    }

    static final Image LOADING = new Image(null, -1, -1);
    static final Image FAILED = new Image(null, 0, 0);

    private record Key(String url, int max) {
    }

    private record Ready(Key key, NativeImage image) {
    }

    private static final Map<Key, Image> CACHE = new ConcurrentHashMap<>();
    private static final Map<Key, Boolean> TEMPORARY = new ConcurrentHashMap<>();
    private static final ConcurrentLinkedQueue<Ready> READY = new ConcurrentLinkedQueue<>();
    private static int counter;

    private RemoteImages() {
    }

    // La imagen (LOADING mientras llega, FAILED si no se pudo). keep = guardarla aunque se cierre la lista (los iconos)
    static Image get(String url, int max, boolean keep) {
        if (url == null || url.isBlank()) {
            return FAILED;
        }
        Key key = new Key(url, max);
        Image image = CACHE.get(key);
        if (image != null) {
            return image;
        }
        CACHE.put(key, LOADING);
        if (!keep) {
            TEMPORARY.put(key, Boolean.TRUE);
        }
        Modrinth.pool().execute(() -> {
            NativeImage result = null;
            try {
                result = decode(Modrinth.download(url), max);
            } catch (Exception e) {
                // (sin red, o un formato que no se puede leer)
            }
            READY.add(new Ready(key, result));
        });
        return LOADING;
    }

    private static NativeImage decode(byte[] bytes, int max) throws Exception {
        boolean png = bytes.length > 4 && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G';
        if (!png) {
            BufferedImage buffered = ImageIO.read(new ByteArrayInputStream(bytes));
            if (buffered == null) {
                return null;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(buffered, "png", out);
            bytes = out.toByteArray();
        }
        NativeImage image = NativeImage.read(new ByteArrayInputStream(bytes));
        int w = image.getWidth();
        int h = image.getHeight();
        if (w <= max && h <= max) {
            return image;
        }
        float k = max / (float) Math.max(w, h);
        NativeImage small = new NativeImage(Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)), false);
        image.resizeSubRectTo(0, 0, w, h, small);
        image.close();
        return small;
    }

    // Cada fotograma: unas pocas imágenes ya descargadas pasan a textura
    static void pump() {
        for (int i = 0; i < 3; i++) {
            Ready ready = READY.poll();
            if (ready == null) {
                return;
            }
            if (!CACHE.containsKey(ready.key())) {
                // (ya se liberó: la lista se cerró mientras se descargaba)
                if (ready.image() != null) {
                    ready.image().close();
                }
                continue;
            }
            if (ready.image() == null) {
                CACHE.put(ready.key(), FAILED);
                continue;
            }
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath("comfysmodmenu", "remote/" + counter++);
            DynamicTexture texture = new DynamicTexture(ready.image());
            Minecraft.getInstance().getTextureManager().register(id, texture);
            CACHE.put(ready.key(), new Image(id, ready.image().getWidth(), ready.image().getHeight()));
        }
    }

    // Al cerrar la lista: se liberan las imágenes de la galería y de las páginas (los iconos se quedan)
    static void releaseTemporary() {
        List<Key> keys = new ArrayList<>(TEMPORARY.keySet());
        TEMPORARY.clear();
        for (Key key : keys) {
            Image image = CACHE.remove(key);
            if (image != null && image.texture() != null) {
                Minecraft.getInstance().getTextureManager().release(image.texture());
            }
        }
    }
}
