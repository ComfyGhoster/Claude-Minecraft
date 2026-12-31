package com.comfyghoster.comfysatmosphere.clouds;

import java.nio.ByteBuffer;
import java.util.concurrent.Executor;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.system.MemoryUtil;

import com.comfyghoster.comfysatmosphere.GlHelp;
import com.mojang.blaze3d.platform.GlStateManager;

import net.minecraft.world.phys.Vec3;

// EL MAPA DE LAS NUBES para los estilos PIXEL ART y REALISTA (CloudStyles). Una imagen 2D del cielo alrededor de la cámara: cada píxel es
// una columna de 8 x 8 bloques y guarda lo que dice CloudField (el mismo campo que construye las nubes de cubitos y sus sombras):
//  - R: lo gruesa que es la nube ahí (0 = cielo despejado, 1 = nube de 40 bloques o más)
//  - G: la altura de su base, B: la altura de su cima (de base-48 a base+208, en 0..1)
// Se calcula en el hilo de las nubes cada segundo y medio; entre medias, los shaders lo desplazan con el viento (como las sombras)
public final class CloudMap {
    // Bloques por píxel del mapa (en pixel art, el tamaño de cada "píxel" de nube)
    public static final float CELL = 8.0f;
    public static final float HEIGHT_RANGE = 256.0f;
    public static final float HEIGHT_BELOW = 48.0f;
    private static final long REFRESH_MS = 1500L;
    private static final int MAX_RES = 512;

    private static int texture = -1;
    private static int texRes;
    private static boolean ready;
    // La esquina del mapa (en coordenadas del CAMPO de nubes = mundo + viento) y lo que mide
    private static double originX;
    private static double originZ;
    private static volatile byte[] pending;
    private static volatile int pendingRes;
    private static volatile double pendingX;
    private static volatile double pendingZ;
    private static volatile boolean busy;
    private static long lastStart;
    private static int lastRadius;

    private CloudMap() {
    }

    // Cada fotograma (desde Clouds.render, con los estilos que no son de cubitos)
    static void tick(Executor worker, Vec3 camera, double wind, float amount, float base, float time, int radius) {
        long now = System.currentTimeMillis();
        // (si cambia la distancia, se rehace enseguida)
        if (!busy && (now - lastStart > REFRESH_MS || radius != lastRadius)) {
            busy = true;
            lastStart = now;
            lastRadius = radius;
            int res = Math.min(MAX_RES, (int) Math.ceil(radius * 2.0 / CELL) + 8);
            double span = res * CELL;
            // (la esquina, pegada a la rejilla: así cada píxel del mapa es siempre la misma columna y el pixel art no "baila")
            double ox = Math.floor((camera.x + wind - span * 0.5) / CELL) * CELL;
            double oz = Math.floor((camera.z - span * 0.5) / CELL) * CELL;
            double[] event = CloudEvents.fieldSnapshot(wind);
            worker.execute(() -> {
                try {
                    CloudField.time = time;
                    CloudField.event = event;
                    float[] out = new float[2];
                    byte[] data = new byte[res * res * 4];
                    float empty = norm(base + 12.0f, base);
                    for (int j = 0; j < res; j++) {
                        for (int i = 0; i < res; i++) {
                            int k = (j * res + i) * 4;
                            if (CloudField.column(ox + (i + 0.5) * CELL, oz + (j + 0.5) * CELL, amount, base, out)) {
                                float thick = Math.min(1.0f, Math.max(0.08f, (out[1] - out[0]) / 40.0f));
                                data[k] = (byte) (int) (thick * 255.0f);
                                data[k + 1] = (byte) (int) (norm(out[0], base) * 255.0f);
                                data[k + 2] = (byte) (int) (norm(out[1], base) * 255.0f);
                            } else {
                                data[k] = 0;
                                data[k + 1] = (byte) (int) (empty * 255.0f);
                                data[k + 2] = (byte) (int) (empty * 255.0f);
                            }
                            data[k + 3] = (byte) 255;
                        }
                    }
                    pendingX = ox;
                    pendingZ = oz;
                    pendingRes = res;
                    pending = data;
                } finally {
                    busy = false;
                }
            });
        }
        byte[] data = pending;
        if (data != null) {
            pending = null;
            upload(data, pendingRes);
            originX = pendingX;
            originZ = pendingZ;
            ready = true;
        }
    }

    private static float norm(float y, float base) {
        return Math.max(0.0f, Math.min(1.0f, (y - base + HEIGHT_BELOW) / HEIGHT_RANGE));
    }

    private static void upload(byte[] data, int res) {
        if (texture < 0) {
            texture = GlStateManager._genTexture();
        }
        GlStateManager._bindTexture(texture);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        ByteBuffer buffer = MemoryUtil.memAlloc(data.length);
        try {
            buffer.put(data).flip();
            // (con el modo de lectura de píxeles limpio, como las sombras de las nubes: ver GlHelp)
            GlHelp.cleanUpload(() -> {
                if (res != texRes) {
                    GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, res, res, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
                    texRes = res;
                } else {
                    GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, res, res, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);
                }
            });
        } finally {
            MemoryUtil.memFree(buffer);
        }
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
    }

    static boolean ready() {
        return ready && texture >= 0;
    }

    static int texture() {
        return texture;
    }

    static int resolution() {
        return texRes;
    }

    // La esquina del mapa respecto a la cámara (en el campo de nubes): x, z
    static float cornerX(Vec3 camera, double wind) {
        return (float) (originX - (camera.x + wind));
    }

    static float cornerZ(Vec3 camera) {
        return (float) (originZ - camera.z);
    }

    static void clear() {
        if (texture >= 0) {
            GlStateManager._deleteTexture(texture);
            texture = -1;
        }
        texRes = 0;
        ready = false;
        pending = null;
    }
}
