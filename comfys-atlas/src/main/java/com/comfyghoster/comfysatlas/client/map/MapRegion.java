package com.comfyghoster.comfysatlas.client.map;

import com.comfyghoster.comfysatlas.ComfysAtlas;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

// UNA REGIÓN DEL MAPA: 512x512 bloques = una imagen de 512x512 píxeles (1 píxel por bloque) que vive en la memoria del PC (NativeImage) y
// también en la tarjeta gráfica (DynamicTexture), para dibujarla de golpe en la vista grande. Los píxeles transparentes son lo que aún
// no se ha explorado (ahí se ve el papel de la página). Al escanear un trozo solo se cambian sus píxeles, y la textura se vuelve a subir a
// la tarjeta como mucho unas pocas veces por segundo (upload)
public final class MapRegion {
    public static final int SIZE = 512;
    public static final int SHIFT = 9;
    // Para las nubes (MapClouds): qué trozos de 16x16 bloques están explorados
    static final int CELL = 16;
    static final int CELLS = SIZE / CELL;

    public final int rx;
    public final int rz;
    public final DynamicTexture texture;
    public final ResourceLocation textureId;
    final NativeImage image;
    boolean dirty;
    // El rectángulo cambiado desde la última subida (solo se sube eso)
    private int dirtyX0 = SIZE, dirtyZ0 = SIZE, dirtyX1 = -1, dirtyZ1 = -1;
    boolean unsaved;
    // Sube con cada cambio (ver MapFar)
    int version = 1;
    long lastUsed;

    private final boolean[] explored = new boolean[CELLS * CELLS];
    // Lo despejado que se ve cada trozo: llega a 1 poco a poco
    private final float[] cover = new float[CELLS * CELLS];

    private static int counter;

    MapRegion(int rx, int rz, NativeImage image) {
        this.rx = rx;
        this.rz = rz;
        this.image = image;
        this.texture = new DynamicTexture(image);
        this.textureId = ResourceLocation.fromNamespaceAndPath(ComfysAtlas.MODID, "map/region_" + (counter++));
        Minecraft.getInstance().getTextureManager().register(textureId, texture);
        uploadAll();
        // (4 píxeles de cada lado de cada trozo bastan para saber si está dibujado)
        for (int z = 2; z < SIZE; z += 4) {
            for (int x = 2; x < SIZE; x += 4) {
                if ((image.getPixelRGBA(x, z) >>> 24) != 0) {
                    int cell = z / CELL * CELLS + x / CELL;
                    explored[cell] = true;
                    cover[cell] = 1.0f;
                }
            }
        }
    }

    float cover(int cellX, int cellZ) {
        return cover[cellZ * CELLS + cellX];
    }

    void fadeCover(float step) {
        for (int i = 0; i < cover.length; i++) {
            if (explored[i] && cover[i] < 1.0f) {
                cover[i] = Math.min(1.0f, cover[i] + step);
            }
        }
    }

    static MapRegion empty(int rx, int rz) {
        NativeImage image = new NativeImage(NativeImage.Format.RGBA, SIZE, SIZE, true);
        return new MapRegion(rx, rz, image);
    }

    // Color en formato ARGB (alfa 0 = sin explorar)
    public int getArgb(int x, int z) {
        return abgrToArgb(image.getPixelRGBA(x, z));
    }

    void setArgb(int x, int z, int argb) {
        image.setPixelRGBA(x, z, argbToAbgr(argb));
        if ((argb >>> 24) != 0) {
            explored[z / CELL * CELLS + x / CELL] = true;
        }
        dirty = true;
        dirtyX0 = Math.min(dirtyX0, x);
        dirtyZ0 = Math.min(dirtyZ0, z);
        dirtyX1 = Math.max(dirtyX1, x);
        dirtyZ1 = Math.max(dirtyZ1, z);
        unsaved = true;
        version++;
    }

    // Sube los cambios a la tarjeta gráfica: solo el rectángulo cambiado, y con "clamp" (sin él, el borde de una región se mezclaba
    // con el borde opuesto y salía una raya fina entre regiones)
    void upload() {
        if (dirty) {
            if (dirtyX1 >= dirtyX0) {
                texture.bind();
                image.upload(0, dirtyX0, dirtyZ0, dirtyX0, dirtyZ0, dirtyX1 - dirtyX0 + 1, dirtyZ1 - dirtyZ0 + 1, false, true, false, false);
            }
            dirty = false;
            dirtyX0 = dirtyZ0 = SIZE;
            dirtyX1 = dirtyZ1 = -1;
        }
    }

    // La primera subida (región nueva o cargada del disco): entera y con clamp
    void uploadAll() {
        texture.bind();
        image.upload(0, 0, 0, 0, 0, SIZE, SIZE, false, true, false, false);
    }

    void release() {
        Minecraft.getInstance().getTextureManager().release(textureId);
    }

    static int argbToAbgr(int c) {
        return (c & 0xFF00FF00) | ((c >> 16) & 0xFF) | ((c & 0xFF) << 16);
    }

    static int abgrToArgb(int c) {
        return (c & 0xFF00FF00) | ((c >> 16) & 0xFF) | ((c & 0xFF) << 16);
    }

    public static long key(int rx, int rz) {
        return ((long) rx << 32) | (rz & 0xFFFFFFFFL);
    }
}
