package com.comfyghoster.comfysconnected;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

// PARTE UNA CARA EN 4 CUARTOS. Una cara (BakedQuad) son 4 esquinas; cada esquina guarda 8 números: posición (x, y, z), color, coordenadas de
// la textura (u, v), luz y normal. Aquí se averigua hacia dónde va "la derecha" y "abajo" de la textura en el mundo (mirando qué esquina
// tiene qué coordenadas de textura), se elige la versión de la textura de cada cuarto según los vecinos y se fabrican los 4 cuartos
final class QuadSplitter {
    private static final int STRIDE = 8;
    private static final float EPS = 0.02f;

    private QuadSplitter() {
    }

    // Los 4 cuartos de la cara, o null si se queda como está (no es una cara entera, o no tiene ningún vecino conectado)
    static List<BakedQuad> split(BakedQuad quad, TextureAtlasSprite[] versions, int mask) {
        if (mask == 0) {
            return null;
        }
        int[] data = quad.getVertices();
        if (data.length < STRIDE * 4) {
            return null;
        }
        TextureAtlasSprite sprite = quad.getSprite();
        float du = sprite.getU1() - sprite.getU0();
        float dv = sprite.getV1() - sprite.getV0();
        float[][] pos = new float[4][3];
        int[] cu = new int[4];
        int[] cv = new int[4];
        int i00 = -1;
        int i10 = -1;
        int i01 = -1;
        for (int i = 0; i < 4; i++) {
            int o = i * STRIDE;
            pos[i][0] = Float.intBitsToFloat(data[o]);
            pos[i][1] = Float.intBitsToFloat(data[o + 1]);
            pos[i][2] = Float.intBitsToFloat(data[o + 2]);
            float lu = (Float.intBitsToFloat(data[o + 4]) - sprite.getU0()) / du;
            float lv = (Float.intBitsToFloat(data[o + 5]) - sprite.getV0()) / dv;
            // Solo caras que usan la textura entera (cada esquina en una esquina de la textura)
            cu[i] = corner(lu);
            cv[i] = corner(lv);
            if (cu[i] < 0 || cv[i] < 0) {
                return null;
            }
            if (cu[i] == 0 && cv[i] == 0) {
                i00 = i;
            } else if (cu[i] == 1 && cv[i] == 0) {
                i10 = i;
            } else if (cu[i] == 0 && cv[i] == 1) {
                i01 = i;
            }
        }
        if (i00 < 0 || i10 < 0 || i01 < 0) {
            return null;
        }
        // Hacia dónde van la derecha (u) y el "abajo" (v) de la textura en el mundo: tiene que ser exactamente un bloque en un eje
        float[] uVec = sub(pos[i10], pos[i00]);
        float[] vVec = sub(pos[i01], pos[i00]);
        int[] u = axis(uVec);
        int[] v = axis(vVec);
        if (u == null || v == null) {
            return null;
        }
        // La versión de cada cuarto (-1 = la textura normal)
        int[] chosen = new int[4];
        boolean any = false;
        for (int q = 0; q < 4; q++) {
            int sx = (q & 1) == 0 ? -1 : 1;
            int sy = (q & 2) == 0 ? -1 : 1;
            boolean vertical = ConnectedModel.connected(mask, v[0] * sy, v[1] * sy, v[2] * sy);
            boolean horizontal = ConnectedModel.connected(mask, u[0] * sx, u[1] * sx, u[2] * sx);
            boolean diagonal = ConnectedModel.connected(mask, u[0] * sx + v[0] * sy, u[1] * sx + v[1] * sy, u[2] * sx + v[2] * sy);
            int version;
            if (!vertical && !horizontal) {
                version = -1;
            } else if (vertical && !horizontal) {
                version = 0;
            } else if (!vertical) {
                version = 1;
            } else {
                version = diagonal ? 2 : 3;
            }
            chosen[q] = version;
            any |= version >= 0;
        }
        if (!any) {
            return null;
        }
        List<BakedQuad> parts = new ArrayList<>(4);
        for (int q = 0; q < 4; q++) {
            float baseU = (q & 1) * 0.5f;
            float baseV = ((q >> 1) & 1) * 0.5f;
            TextureAtlasSprite use = chosen[q] < 0 ? sprite : versions[chosen[q]];
            int[] out = data.clone();
            for (int i = 0; i < 4; i++) {
                int o = i * STRIDE;
                float lu = baseU + cu[i] * 0.5f;
                float lv = baseV + cv[i] * 0.5f;
                for (int k = 0; k < 3; k++) {
                    out[o + k] = Float.floatToRawIntBits(pos[i00][k] + uVec[k] * lu + vVec[k] * lv);
                }
                out[o + 4] = Float.floatToRawIntBits(use.getU(lu));
                out[o + 5] = Float.floatToRawIntBits(use.getV(lv));
            }
            parts.add(new BakedQuad(out, quad.getTintIndex(), quad.getDirection(), use, quad.isShade(), quad.hasAmbientOcclusion()));
        }
        return parts;
    }

    // 0 o 1 si está en un borde de la textura; -1 si no
    private static int corner(float value) {
        if (Math.abs(value) < EPS) {
            return 0;
        }
        if (Math.abs(value - 1.0f) < EPS) {
            return 1;
        }
        return -1;
    }

    private static float[] sub(float[] a, float[] b) {
        return new float[] { a[0] - b[0], a[1] - b[1], a[2] - b[2] };
    }

    // El eje (un bloque exacto en x, y o z, con su signo) de un vector, o null si no es eso
    private static int[] axis(float[] vec) {
        int[] result = new int[3];
        int found = 0;
        for (int k = 0; k < 3; k++) {
            if (Math.abs(Math.abs(vec[k]) - 1.0f) < EPS) {
                result[k] = vec[k] > 0 ? 1 : -1;
                found++;
            } else if (Math.abs(vec[k]) > EPS) {
                return null;
            }
        }
        return found == 1 ? result : null;
    }
}
