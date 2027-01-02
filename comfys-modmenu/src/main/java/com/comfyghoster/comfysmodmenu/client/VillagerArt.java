package com.comfyghoster.comfysmodmenu.client;

import java.util.Arrays;

// EL DIBUJO DEL TENDERO (Shopkeeper): un aldeano en pixel art con volumen. No es una imagen hecha: se pinta entero cada vez, píxel a píxel, a partir de
// formas redondeadas con su luz (arriba a la izquierda), una paleta corta de tonos por material y tramado entre tono y tono, como se hace a mano. Así
// puede mover la cabeza, los brazos y los ojos como quiera y los píxeles quedan siempre en su rejilla (girar una imagen los torcería).
// No usa nada de Minecraft: solo llena una tabla de colores ARGB
final class VillagerArt {
    static final int W = 156;
    static final int H = 108;
    private static final int CX = W / 2;

    // Las paletas, de la sombra a la luz
    private static final int[] SKIN = { 0x54301F, 0x74452F, 0x955F43, 0xB27A59, 0xC99470, 0xDDB08C, 0xEECBAA };
    private static final int[] NOSE = { 0x5F3423, 0x824A33, 0xA36446, 0xBD7B59, 0xD2946F, 0xE4AF8A, 0xF4CDAE };
    private static final int[] ROBE = { 0x2B1A12, 0x3D271B, 0x513626, 0x664632, 0x7B573F, 0x91694D, 0xA67E60 };
    private static final int[] SLEEVE = { 0x301E15, 0x452D20, 0x5B3E2C, 0x715039, 0x886247, 0x9D7656, 0xB28B69 };
    private static final int[] RED = { 0x4E1411, 0x6F1E19, 0x932A22, 0xB3382C, 0xCB4B3B, 0xDD6652 };
    private static final int[] CREAM = { 0x85786A, 0xA89A88, 0xC6B9A5, 0xDED3C0, 0xEFE7D7, 0xFBF6EA };
    private static final int[] LEATHER = { 0x2A1B10, 0x422C19, 0x5E4023, 0x7B562F, 0x98703F };
    private static final int[] EMERALD = { 0x0B4A2A, 0x11703D, 0x1C9A55, 0x35C574, 0x7BEBA5, 0xD6FFE4 };
    private static final int[] CLOTH = { 0x6D7A80, 0x8E9BA0, 0xB0BCBF, 0xCFD9DA, 0xEDF3F2 };
    private static final int OUTLINE = 0x24150E;
    private static final float[] LIGHT = { -0.46f, -0.62f, 0.635f };
    private static final int[] BAYER = { 0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5 };

    static final int NOTHING = 0;
    static final int GEM = 1;
    static final int RAG = 2;

    // Cómo está colocado (ángulos en radianes: 0 = el brazo colgando; positivo = hacia fuera, hacia su lado)
    static final class Pose {
        float breath;
        float lean;
        float bob;
        float headTilt;
        float headX;
        float headY;
        // Hacia dónde mira (-1 a 1)
        float lookX;
        float lookY;
        float blink;
        float brow;
        float mouth;
        float smile;
        float leftArm = 0.25f;
        float leftElbow = 1.9f;
        float rightArm = 0.25f;
        float rightElbow = 1.9f;
        int prop;
        // La esmeralda en el aire: cuánto por encima de la mano (píxeles)
        float toss;
        float spin;
    }

    final int[] pixels = new int[W * H];
    // Dónde quedó la mano derecha (para lo que lleve)
    private float handX;
    private float handY;

    // Lo que añade cada material a su luz (arrugas, vetas...), en el sitio (x, y) de la propia forma
    private interface Grain {
        float at(float x, float y);
    }

    void paint(Pose p) {
        Arrays.fill(pixels, 0);
        float lean = p.lean;
        float sway = lean * 40.0f;
        float y = p.bob - p.breath;
        // ---- El cuerpo: túnica, con pliegues que caen
        Grain folds = (a, b) -> 0.07f * (float) Math.sin(a * 0.62f + Math.sin(b * 0.09f) * 1.6f) - 0.05f * (float) Math.max(0.0, Math.sin(a * 0.31f + 1.2f))
                + 0.03f * noise(a * 0.7f, b * 0.3f);
        shape(CX + sway * 0.3f, 90 + y, 25, 34, 3.2f, lean, ROBE, folds, true);
        shape(CX + sway * 0.55f, 68 + y, 29 + p.breath * 0.6f, 13, 2.6f, lean, ROBE, folds, true);
        // El delantal a rayas, como la carpa de la tienda
        apron(CX + sway * 0.4f, 88 + y, lean);
        // ---- El cuello y la cabeza
        float hx = CX + sway + p.headX;
        float hy = 37 + y * 1.1f + p.headY;
        shape(CX + sway * 0.8f, 58 + y, 10, 7, 2.5f, 0, SKIN, (a, b) -> -0.28f, false);
        collar(CX + sway * 0.6f, 62 + y, lean);
        head(p, hx, hy);
        // ---- Los brazos, por delante
        arm(CX - 25 + sway * 0.55f, 66 + y, -1, p.leftArm + lean, p.leftElbow, NOTHING, p);
        arm(CX + 25 + sway * 0.55f, 66 + y, 1, p.rightArm - lean, p.rightElbow, p.prop, p);
        outline();
    }

    // ---- La cabeza

    private void head(Pose p, float x, float y) {
        float t = p.headTilt;
        float turn = p.lookX * 2.6f;
        float nod = p.lookY * 1.6f;
        // El cráneo: alto, de frente despejada, con manchas de la edad y barba de dos días
        shape(x, y, 17, 22.5f, 4.2f, t, SKIN, (a, b) -> {
            float g = 0.025f * noise(a * 0.9f, b * 0.9f);
            // las cuencas de los ojos y la sombra bajo los pómulos
            g -= 0.30f * blob(a - turn, b - nod + 1, 13.5f, 4.2f);
            g += 0.10f * blob(a + 9 - turn, b - 8 - nod, 5, 4) + 0.08f * blob(a - 9 - turn, b - 8 - nod, 5, 4);
            g -= 0.16f * blob(Math.abs(a - turn * 0.5f) - 13, b - 13, 4, 7);
            // la frente: luz arriba y dos arrugas que siguen a la ceja
            g += 0.10f * blob(a + 5, b + 15, 7, 4);
            float wrinkle = b + 11.5f - p.brow * 1.2f + 0.02f * (a - turn) * (a - turn);
            if (Math.abs(a - turn) < 9 && (Math.abs(wrinkle) < 0.55f || Math.abs(wrinkle + 3.4f) < 0.5f && Math.abs(a - turn) < 6)) {
                g -= 0.15f;
            }
            if (b > 12 && noise(a * 3.1f, b * 3.1f) > 0.35f) {
                g -= 0.11f;
            }
            return g;
        }, true);
        // Mejillas sonrosadas
        for (int side = -1; side <= 1; side += 2) {
            float[] c = turned(x, y, side * 10.5f + turn, 8.5f + nod, t);
            blush(c[0], c[1], 4.2f, 2.8f);
        }
        // Los ojos
        for (int side = -1; side <= 1; side += 2) {
            eye(p, x, y, side, t, turn, nod);
        }
        // La boca: una línea que se curva al sonreír y se abre al hablar
        float my = 15.5f + nod;
        for (float a = -6.5f; a <= 6.5f; a += 0.5f) {
            float curve = -p.smile * (a * a) * 0.055f;
            float[] c = turned(x, y, a + turn * 0.9f, my + curve, t);
            dot(c[0], c[1], 0x5A2A20);
            for (float o = 1; o <= p.mouth * 3.2f * (1 - a * a / 45); o++) {
                float[] d = turned(x, y, a + turn * 0.9f, my + curve + o, t);
                dot(d[0], d[1], o < 2 ? 0x3A1512 : 0x8E3E38);
            }
        }
        // La ceja: una sola, poblada, hecha de pelos
        for (float a = -13.5f; a <= 13.5f; a += 0.5f) {
            float arch = Math.abs(a) * 0.10f - (float) Math.pow(Math.abs(a) / 13.5f, 4) * -2.2f;
            for (float b = 0; b < 3.6f - Math.abs(a) * 0.09f; b += 0.5f) {
                float[] c = turned(x, y, a + turn, -4.6f + b + arch - p.brow * 2.0f + nod, t);
                float hair = noise(a * 2.3f + b, b * 2.0f);
                dot(c[0], c[1], b < 1 && hair > 0 ? 0x6E4A30 : hair > 0.2f ? 0x553722 : 0x3A2416);
            }
        }
        // LA NARIZ: larga, ganchuda y con brillo; es lo que más se adelanta, así que se mueve más que el resto al girar la cabeza
        float[] n = turned(x, y, turn * 2.1f + 1.2f, 8.5f + nod * 1.7f, t);
        shade(n[0] + 3.2f, n[1] + 1.5f, 5.0f, 11.5f, 0.62f);
        float[] top = turned(x, y, turn * 1.5f, 1.0f + nod * 1.3f, t);
        limb(top[0], top[1], n[0], n[1] + 2, 3.6f, 4.9f, NOSE, null, false);
        shape(n[0], n[1] + 4.5f, 5.4f, 5.6f, 2.5f, t, NOSE, (a, b) -> 0.24f * blob(a + 1.8f, b + 1.6f, 1.6f, 1.9f) - 0.2f * blob(a, b - 4.5f, 4, 1.6f), true);
    }

    private void eye(Pose p, float x, float y, int side, float t, float turn, float nod) {
        float ex = side * 8.2f + turn;
        float ey = 1.6f + nod;
        float open = 3.1f * (1.0f - p.blink);
        float ix = p.lookX * 2.1f;
        float iy = p.lookY * 1.0f;
        for (float a = -4.6f; a <= 4.6f; a += 0.5f) {
            for (float b = -3.4f; b <= 3.4f; b += 0.5f) {
                float edge = a * a / 21.0f + b * b / 11.0f;
                if (edge > 1.0f) {
                    continue;
                }
                float[] c = turned(x, y, ex + a, ey + b, t);
                int color;
                if (b < -open + 0.3f + p.blink * 3.0f || b > open + 0.2f) {
                    // el párpado
                    color = b < -open + 1.0f + p.blink * 3.0f && p.blink < 0.6f ? 0x74452F : p.blink > 0.6f && Math.abs(b - 1.0f) < 0.6f ? 0x54301F : 0xB27A59;
                } else {
                    float r = (a - ix) * (a - ix) + (b - iy) * (b - iy);
                    color = r < 0.9f ? 0x0D2416 : r < 5.3f ? (b - iy < -0.6f ? 0x1E6B41 : 0x3FA568) : b < -1.6f ? 0xB9B6AE : 0xF4F1E8;
                    // el brillo
                    if (Math.abs(a - ix + 1.0f) < 0.6f && Math.abs(b - iy + 1.1f) < 0.6f) {
                        color = 0xFFFFFF;
                    }
                }
                dot(c[0], c[1], color);
            }
        }
        // la bolsa de debajo
        for (float a = -3.5f; a <= 3.5f; a += 0.5f) {
            float[] c = turned(x, y, ex + a, ey + 4.6f - a * a * 0.06f, t);
            darken(c[0], c[1], 0.84f);
        }
    }

    // ---- La ropa

    private void apron(float x, float y, float lean) {
        float cos = (float) Math.cos(lean);
        float sin = (float) Math.sin(lean);
        for (int py = (int) y - 24; py < H; py++) {
            for (int px = (int) x - 24; px <= x + 24; px++) {
                float a = (px + 0.5f - x) * cos + (py + 0.5f - y) * sin;
                float b = -(px + 0.5f - x) * sin + (py + 0.5f - y) * cos;
                float half = b < -6 ? 11.5f + (b + 22) * 0.12f : 17.5f + (b + 6) * 0.1f;
                if (b < -20 || Math.abs(a) > half) {
                    continue;
                }
                boolean edge = Math.abs(a) > half - 1.1f || b < -18.9f || b >= -7 && b < -5.9f && Math.abs(a) > 12.4f;
                float fold = 0.07f * (float) Math.sin(a * 0.45f + b * 0.05f) + 0.03f * noise(a, b * 0.5f);
                float shade = 0.70f - a * 0.012f - Math.max(0, b) * 0.004f + fold;
                int stripe = Math.floorMod((int) Math.floor((a + 2.5f) / 5.0f), 2);
                // el bolsillo, con su pespunte
                boolean pocket = b > 2 && b < 15 && Math.abs(a) < 10;
                if (pocket) {
                    shade -= 0.06f;
                    if (b < 3.2f || Math.abs(a) > 8.9f || b > 13.9f) {
                        shade -= 0.22f;
                    } else if (b < 5.2f && Math.floorMod(px, 2) == 0) {
                        shade += 0.16f;
                    }
                }
                tone(px, py, stripe == 0 ? RED : CREAM, edge ? shade - 0.3f : shade);
            }
        }
        // Los tirantes, de cuero
        for (int side = -1; side <= 1; side += 2) {
            limb(x + side * 9 + lean * 18, y - 19, x + side * 12 + lean * 30, y - 31, 1.9f, 1.9f, LEATHER, null, false);
            shape(x + side * 9 + lean * 18, y - 18, 1.7f, 1.7f, 2, 0, new int[] { 0x6B4A12, 0xB98A2C, 0xF1CF6B }, null, false);
        }
    }

    private void collar(float x, float y, float lean) {
        for (int side = -1; side <= 1; side += 2) {
            limb(x + side * 11, y - 3, x + side * 1.5f, y + 4, 2.8f, 2.2f, SLEEVE, null, true);
        }
        // el broche: una esmeralda
        shape(x, y + 5, 2.9f, 3.3f, 1.4f, lean, EMERALD, (a, b) -> a + b < -1 ? 0.25f : 0, true);
    }

    // ---- Los brazos: hombro, codo, puño de la manga y mano
    private void arm(float x, float y, int side, float shoulder, float elbow, int prop, Pose p) {
        float ex = x + side * (float) Math.sin(shoulder) * 19;
        float ey = y + (float) Math.cos(shoulder) * 19;
        // (el codo dobla hacia dentro, por delante del pecho)
        float fore = shoulder - elbow;
        float wx = ex + side * (float) Math.sin(fore) * 18;
        float wy = ey + (float) Math.cos(fore) * 18;
        Grain folds = (a, b) -> 0.08f * (float) Math.sin(b * 0.9f + a * 0.3f) + 0.03f * noise(a, b);
        limb(x, y, ex, ey, 7.8f, 6.6f, SLEEVE, folds, true);
        float dx = (wx - ex) / 18;
        float dy = (wy - ey) / 18;
        float hx = wx + dx * 5;
        float hy = wy + dy * 5;
        hand(hx, hy, dx, dy, side);
        limb(ex, ey, wx, wy, 6.6f, 5.9f, SLEEVE, folds, true);
        // el puño de la manga, vuelto
        limb(wx - dx * 1.5f, wy - dy * 1.5f, wx + dx * 0.8f, wy + dy * 0.8f, 6.6f, 6.6f, ROBE, null, true);
        if (side > 0) {
            handX = hx + dx * 4;
            handY = hy + dy * 4;
            if (prop == GEM) {
                gem(handX, handY - 5 - p.toss, p.spin);
            } else if (prop == RAG) {
                shape(handX - 1, handY + 3, 11, 4.2f, 2.3f, 0.06f, CLOTH, (a, b) -> 0.12f * (float) Math.sin(a * 0.9f + b), true);
            }
        }
    }

    private void hand(float x, float y, float dx, float dy, int side) {
        shape(x, y, 5.2f, 5.2f, 2.4f, 0, SKIN, null, true);
        // cuatro dedos y el pulgar
        for (int i = 0; i < 4; i++) {
            float o = (i - 1.5f) * 2.5f;
            float bx = x + dx * 3 - dy * o;
            float by = y + dy * 3 + dx * o;
            float l = i == 0 || i == 3 ? 3.4f : 4.6f;
            limb(bx, by, bx + dx * l, by + dy * l, 1.55f, 1.35f, SKIN, null, true);
        }
        float s = side * 4.6f;
        limb(x - dy * -s, y + dx * -s, x - dy * -s * 1.35f + dx * 3, y + dx * -s * 1.35f + dy * 3, 1.7f, 1.4f, SKIN, null, true);
    }

    private void gem(float x, float y, float spin) {
        // (gira: se estrecha y se ensancha)
        float wide = 2.0f + 4.2f * Math.abs((float) Math.cos(spin));
        shape(x, y, wide, 7.2f, 1.35f, 0.0f, EMERALD, (a, b) -> (a < 0 ? 0.16f : -0.14f) + (Math.abs(a) < wide * 0.35f && b < 2 ? 0.14f : 0), true);
        dot(x - wide * 0.35f, y - 3, 0xFFFFFF);
        dot(x - wide * 0.35f, y - 2, 0xE8FFF0);
    }

    // ---- Las herramientas de dibujo

    private static float[] turned(float x, float y, float a, float b, float t) {
        float cos = (float) Math.cos(t);
        float sin = (float) Math.sin(t);
        return new float[] { x + a * cos - b * sin, y + a * sin + b * cos };
    }

    // Una forma redondeada (power: 2 = elipse, 4 = caja de esquinas redondas) con su volumen
    private void shape(float cx, float cy, float hw, float hh, float power, float turn, int[] ramp, Grain grain, boolean edge) {
        float cos = (float) Math.cos(turn);
        float sin = (float) Math.sin(turn);
        int reach = (int) Math.ceil(Math.hypot(hw, hh)) + 1;
        for (int py = Math.max(0, (int) cy - reach); py <= Math.min(H - 1, cy + reach); py++) {
            for (int px = Math.max(0, (int) cx - reach); px <= Math.min(W - 1, cx + reach); px++) {
                float dx = px + 0.5f - cx;
                float dy = py + 0.5f - cy;
                float a = dx * cos + dy * sin;
                float b = -dx * sin + dy * cos;
                float u = Math.abs(a) / hw;
                float v = Math.abs(b) / hh;
                float d = (float) (Math.pow(u, power) + Math.pow(v, power));
                if (d > 1.0f) {
                    continue;
                }
                float nu = Math.copySign((float) Math.pow(u, power - 1), a);
                float nv = Math.copySign((float) Math.pow(v, power - 1), b);
                float nz = (float) Math.pow(1.0f - d, 0.5f) + 0.12f;
                lit(px, py, nu * cos - nv * sin, nu * sin + nv * cos, nz, ramp, grain == null ? 0 : grain.at(a, b),
                        edge && Math.pow((Math.abs(a) + 1.0f) / hw, power) + Math.pow((Math.abs(b) + 1.0f) / hh, power) > 1.12f);
            }
        }
    }

    // Un tramo redondo de un punto a otro (brazos, dedos)
    private void limb(float x0, float y0, float x1, float y1, float r0, float r1, int[] ramp, Grain grain, boolean edge) {
        float lx = x1 - x0;
        float ly = y1 - y0;
        float length = Math.max(0.001f, (float) Math.hypot(lx, ly));
        float max = Math.max(r0, r1) + 1;
        for (int py = Math.max(0, (int) (Math.min(y0, y1) - max)); py <= Math.min(H - 1, Math.max(y0, y1) + max); py++) {
            for (int px = Math.max(0, (int) (Math.min(x0, x1) - max)); px <= Math.min(W - 1, Math.max(x0, x1) + max); px++) {
                float dx = px + 0.5f - x0;
                float dy = py + 0.5f - y0;
                float k = Math.max(0, Math.min(1, (dx * lx + dy * ly) / (length * length)));
                float ox = dx - lx * k;
                float oy = dy - ly * k;
                float r = r0 + (r1 - r0) * k;
                float d = (float) Math.hypot(ox, oy);
                if (d > r) {
                    continue;
                }
                float across = (-dx * ly + dy * lx) / length;
                lit(px, py, ox / r, oy / r, (float) Math.sqrt(1 - d * d / (r * r)) + 0.1f, ramp, grain == null ? 0 : grain.at(across, k * length), edge && d > r - 1.0f && k > 0.02f && k < 0.98f);
            }
        }
    }

    private void lit(int x, int y, float nx, float ny, float nz, int[] ramp, float extra, boolean edge) {
        float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        float light = Math.max(0, (nx * LIGHT[0] + ny * LIGHT[1] + nz * LIGHT[2]) / length);
        // (un poco de luz rebotada desde abajo a la derecha, para que la sombra no quede plana)
        float bounce = Math.max(0, (nx * 0.6f + ny * 0.5f) / length) * 0.10f;
        tone(x, y, ramp, 0.16f + 0.80f * light + bounce + extra - (edge ? 0.30f : 0));
    }

    // El tono de la paleta, con tramado entre uno y el siguiente
    private void tone(int x, int y, int[] ramp, float shade) {
        if (x < 0 || y < 0 || x >= W || y >= H) {
            return;
        }
        float dither = (BAYER[(y & 3) * 4 + (x & 3)] + 0.5f) / 16.0f - 0.5f;
        int i = Math.round(shade * (ramp.length - 1) + dither * 0.55f);
        pixels[y * W + x] = 0xFF000000 | ramp[Math.max(0, Math.min(ramp.length - 1, i))];
    }

    private void dot(float fx, float fy, int color) {
        int x = (int) Math.floor(fx);
        int y = (int) Math.floor(fy);
        if (x >= 0 && y >= 0 && x < W && y < H) {
            pixels[y * W + x] = 0xFF000000 | color;
        }
    }

    private void darken(float fx, float fy, float k) {
        mix((int) Math.floor(fx), (int) Math.floor(fy), 0x3A1E12, 1 - k);
    }

    private void mix(int x, int y, int color, float k) {
        if (x < 0 || y < 0 || x >= W || y >= H || pixels[y * W + x] == 0) {
            return;
        }
        int c = pixels[y * W + x];
        int r = Math.round((c >> 16 & 255) * (1 - k) + (color >> 16 & 255) * k);
        int g = Math.round((c >> 8 & 255) * (1 - k) + (color >> 8 & 255) * k);
        int b = Math.round((c & 255) * (1 - k) + (color & 255) * k);
        pixels[y * W + x] = 0xFF000000 | r << 16 | g << 8 | b;
    }

    private void blush(float cx, float cy, float rx, float ry) {
        for (int y = (int) (cy - ry); y <= cy + ry; y++) {
            for (int x = (int) (cx - rx); x <= cx + rx; x++) {
                float d = blob(x + 0.5f - cx, y + 0.5f - cy, rx, ry);
                if (d > 0.2f) {
                    mix(x, y, 0xD5604A, 0.32f * d);
                }
            }
        }
    }

    // La sombra que echa la nariz sobre la cara
    private void shade(float cx, float cy, float rx, float ry, float k) {
        for (int y = (int) (cy - ry); y <= cy + ry; y++) {
            for (int x = (int) (cx - rx); x <= cx + rx; x++) {
                if (blob(x + 0.5f - cx, y + 0.5f - cy, rx, ry) > 0.25f) {
                    mix(x, y, 0x3A1E12, 1 - k);
                }
            }
        }
    }

    // 1 en el centro, 0 en el borde de una elipse
    private static float blob(float a, float b, float rx, float ry) {
        float d = a * a / (rx * rx) + b * b / (ry * ry);
        return d >= 1 ? 0 : (1 - d) * (1 - d) * (1 + d * 0.6f);
    }

    // Ruido suave, de -1 a 1
    private static float noise(float x, float y) {
        int ix = (int) Math.floor(x);
        int iy = (int) Math.floor(y);
        float fx = x - ix;
        float fy = y - iy;
        float top = hash(ix, iy) * (1 - fx) + hash(ix + 1, iy) * fx;
        float low = hash(ix, iy + 1) * (1 - fx) + hash(ix + 1, iy + 1) * fx;
        return top * (1 - fy) + low * fy;
    }

    private static float hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 32767.5f - 1.0f;
    }

    // El contorno oscuro de toda la figura
    private void outline() {
        int[] old = pixels.clone();
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                if (old[y * W + x] == 0 && (x > 0 && old[y * W + x - 1] != 0 || x < W - 1 && old[y * W + x + 1] != 0 || y > 0 && old[(y - 1) * W + x] != 0
                        || y < H - 1 && old[(y + 1) * W + x] != 0)) {
                    pixels[y * W + x] = 0xFF000000 | OUTLINE;
                }
            }
        }
    }
}
