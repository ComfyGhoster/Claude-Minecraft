package com.comfyghoster.comfysatlas.client;

import java.util.Arrays;

import com.comfyghoster.comfysatlas.client.screen.AtlasArt;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

// Un montón de caras (cuatro puntos con su sitio en la piel, y hacia dónde miran), hechas una vez y dibujadas muchas
final class BookMesh {
    // Por cara: 4 x (x, y, z, u, v) + normal + sombra
    private static final int STRIDE = 24;
    private float[] data = new float[STRIDE * 64];
    private int count;

    void quad(float[] a, float[] b, float[] c, float[] d, float nx, float ny, float nz, float shade) {
        if ((count + 1) * STRIDE > data.length) {
            data = Arrays.copyOf(data, data.length * 2);
        }
        int at = count++ * STRIDE;
        System.arraycopy(a, 0, data, at, 5);
        System.arraycopy(b, 0, data, at + 5, 5);
        System.arraycopy(c, 0, data, at + 10, 5);
        System.arraycopy(d, 0, data, at + 15, 5);
        float len = Math.max(1.0e-6f, Mth.sqrt(nx * nx + ny * ny + nz * nz));
        data[at + 20] = nx / len;
        data[at + 21] = ny / len;
        data[at + 22] = nz / len;
        data[at + 23] = shade;
    }

    // Un punto: su sitio y el píxel de la piel
    static float[] at(float x, float y, float z, float px, float py) {
        return new float[] { x, y, z, px / AtlasArt.SKIN, py / AtlasArt.SKIN };
    }

    // Una caja de un solo color por cara (un píxel de una muestra de la piel): tones = el tono de arriba, de los lados de luz, de los de sombra
    void box(float x0, float y0, float z0, float x1, float y1, float z1, int[] swatch, int top, int lit, int dark) {
        flat(x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0, swatch, top);
        flat(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, swatch, top);
        flat(x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, 0, 0, -1, swatch, lit);
        flat(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1, swatch, dark);
        flat(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0, swatch, lit);
        flat(x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, 1, 0, 0, swatch, dark);
    }

    private void flat(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz, float nx, float ny,
            float nz, int[] swatch, int tone) {
        float u = swatch[0] + tone + 0.5f;
        float v = swatch[1] + 0.5f;
        quad(at(ax, ay, az, u, v), at(bx, by, bz, u, v), at(cx, cy, cz, u, v), at(dx, dy, dz, u, v), nx, ny, nz, 1.0f);
    }

    // Un dibujo de la piel con grosor, como los objetos de Minecraft: el píxel (0, 0) cae en (x, z) y cada uno mide (px, pz), entre las alturas y0 e y1
    void extrude(AtlasArt.Canvas skin, int[] region, float x, float z, float px, float pz, float y0, float y1) {
        int u = region[0];
        int v = region[1];
        int w = region[2];
        int h = region[3];
        float xe = x + w * px;
        float ze = z + h * pz;
        quad(at(x, y1, z, u, v), at(x, y1, ze, u, v + h), at(xe, y1, ze, u + w, v + h), at(xe, y1, z, u + w, v), 0, 1, 0, 1.0f);
        quad(at(x, y0, z, u, v), at(xe, y0, z, u + w, v), at(xe, y0, ze, u + w, v + h), at(x, y0, ze, u, v + h), 0, -1, 0, 1.0f);
        for (int j = 0; j < h; j++) {
            for (int i = 0; i < w; i++) {
                if (!solid(skin, region, i, j)) {
                    continue;
                }
                float cu = u + i + 0.5f;
                float cv = v + j + 0.5f;
                float xa = x + i * px;
                float xb = xa + px;
                float za = z + j * pz;
                float zb = za + pz;
                if (!solid(skin, region, i - 1, j)) {
                    side(xa, za, xa, zb, y0, y1, cu, cv, -px, 0);
                }
                if (!solid(skin, region, i + 1, j)) {
                    side(xb, za, xb, zb, y0, y1, cu, cv, px, 0);
                }
                if (!solid(skin, region, i, j - 1)) {
                    side(xa, za, xb, za, y0, y1, cu, cv, 0, -pz);
                }
                if (!solid(skin, region, i, j + 1)) {
                    side(xa, zb, xb, zb, y0, y1, cu, cv, 0, pz);
                }
            }
        }
    }

    private void side(float xa, float za, float xb, float zb, float y0, float y1, float u, float v, float nx, float nz) {
        quad(at(xa, y0, za, u, v), at(xb, y0, zb, u, v), at(xb, y1, zb, u, v), at(xa, y1, za, u, v), nx, 0, nz, 0.9f);
    }

    private static boolean solid(AtlasArt.Canvas skin, int[] region, int i, int j) {
        return i >= 0 && j >= 0 && i < region[2] && j < region[3] && skin.px[(region[1] + j) * skin.w + region[0] + i] >>> 24 == 255;
    }

    void draw(PoseStack.Pose pose, VertexConsumer vc, int light) {
        for (int q = 0; q < count; q++) {
            int at = q * STRIDE;
            int g = (int) (255 * data[at + 23]);
            int color = 0xFF000000 | g << 16 | g << 8 | g;
            for (int k = 0; k < 4; k++) {
                int p = at + k * 5;
                vc.addVertex(pose, data[p], data[p + 1], data[p + 2]).setColor(color).setUv(data[p + 3], data[p + 4]).setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(light).setNormal(pose, data[at + 20], data[at + 21], data[at + 22]);
            }
        }
    }
}
