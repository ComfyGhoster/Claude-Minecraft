package com.comfyghoster.comfystales.client;

import java.util.HashMap;
import java.util.Map;

import com.comfyghoster.comfystales.Tattoos;
import com.mojang.blaze3d.platform.NativeImage;

// PINTA LOS TATUAJES sobre la textura del cuerpo de Tales (NakedSkins, a 2 píxeles por píxel de skin). Como van en la misma textura que
// la piel, se doblan con codos y rodillas, se ven en primera persona y quedan DEBAJO de la ropa sin hacer nada más. Tres tipos de diseño:
//  - PLANTILLAS: un dibujo de píxeles (8 de ancho) en una cara: la de fuera del brazo o la pierna, o centrado en el pecho o la espalda
//    (en la espalda, al doble de tamaño)
//  - ENVOLVENTES: un patrón que da la vuelta entera a la extremidad (bandas, zigzag, rombos, celta, polinesio, manga tribal, enredadera).
//    Se calcula con una fórmula sobre la tira de las cuatro caras de lado, que en la textura están seguidas y en el mismo orden en que
//    rodean el brazo: por eso el dibujo sigue continuo de una cara a la siguiente
//  - GRANDES de varias zonas: el tribal de pecho y hombro (pecho, hombro y la parte de arriba del brazo, con las mismas curvas)
// La tinta solo se pone sobre piel (no sobre la ropa interior) y conserva un poco su luz y sombra. Desvaído = más clara y algo verdosa
public final class TattooPainter {
    private static final int S = 2;

    // Plantillas: '#' = tinta, '+' = media tinta, '.' = nada (8 de ancho, a la resolución de la textura)
    private static final Map<Integer, String[]> TEMPLATES = new HashMap<>();

    static {
        t(1, "#.......", "##....#.", ".##...##", ".###.##.", "..####..", ".###....", "####..#.", ".#####.#", "..#####.", "...####.",
                "....###.", ".....##.");
        t(3, "..####..", ".#....#.", "#..##..#", "#.#..#.#", "#.#.##.#", "#..#...#", ".#....#.", "..####..");
        t(4, ".##..##.", "#..##..#", "#.#..#.#", ".#.##.#.", ".#.##.#.", "#.#..#.#", "#..##..#", ".##..##.");
        t(8, "#.......", "##......", ".##..#..", "..####..", "...####.", "..##.###", ".##....#", "##......", "#.......", "........");
        t(14, "...##...", "..####..", ".##..##.", "##....##", "########", "........", "#.#.#.#.", ".#.#.#.#");
        t(15, "#.#.#.#.", "........", ".#.#.#.#", "........", "#.#.#.#.", "........", ".#.#.#.#", "........");
        t(16, "########", "#..#..#.", "#..#..#.", "########", "#..#..#.", "#..#..#.", "########");
        t(17, "..#..#..", ".#.##.#.", "#.#..#.#", ".#.++.#.", ".#.++.#.", "#.#..#.#", ".#.##.#.", "..#..#..");
        t(18, "...##...", "..####..", ".#.##.#.", "...##...", "...##...", "...##...", "...##...", "..#..#..", ".#.##.#.", "#..##..#");
        t(19, "#.......", ".#......", "..##....", "....##..", "......##", "....##..", "..##....", "##......");
        t(20, ".##..##.", "########", "########", ".######.", "..####..", "...##...");
        t(21, "...##...", "...##...", "########", ".######.", "..####..", ".##..##.", "##....##");
        t(22, ".######.", "########", "#..##..#", "#..##..#", "########", ".##..##.", ".#.##.#.", ".######.");
        t(23, "...##...", "..#..#..", "...##...", "########", "...##...", "...##...", "#..##..#", "##.##.##", ".######.", "..####..");
        t(24, "#.#..#..", "##...##.", "#.#..#.#", "........", "##..#..#", ".#..#.#.", "##..##..", "........", "#.#.##..", ".#..#.#.");
        t(25, "..####..", ".##.....", "##......", "##......", "##......", "##......", ".##.....", "..####..");
        t(26, "#..##..#", ".#.##.#.", "..####..", "###++###", "###++###", "..####..", ".#.##.#.", "#..##..#");
        t(27, "..####..", ".#.##.#.", "########", ".#.##.#.", "..#..#..", "...##...");
        t(28, "##....##", ".##..##.", "..####..", ".######.", "##.##.##", "#..##..#", "...##...");
        t(29, "..####..", ".#+##+#.", "#+#++#+#", ".#+##+#.", "..####..", "...##...", ".#.##...", "##.##.#.", "...##.##");
        t(31, "..###...", ".#...#..", "#..##.#.", "#.#..##.", "#..#...#", "########");
        t(32, "....##..", "...###..", "..####..", "..#+##..", ".##+#...", ".#+##...", ".#+#....", "..##....", "..#.....", ".#......");
        t(33, "#......#", "##....##", "#+####+#", "########", "#.#..#.#", "########", ".##++##.", "..####..");
        t(34, "....###.", "...##.##", "...#....", "..##....", ".##.....", ".#....##", "##...##.", ".##.##..", "..###...", "...#....");
    }

    private static void t(int design, String... rows) {
        TEMPLATES.put(design, rows);
    }

    // Diseños que dan la vuelta a la extremidad (o la recorren entera)
    private static boolean wraps(int design) {
        return design == 2 || design == 5 || design == 6 || design == 9 || design == 10 || design == 11 || design == 12 || design == 13
                || design == 30;
    }

    private TattooPainter() {
    }

    // Pinta todos los tatuajes en la textura del cuerpo. arm = ancho de los brazos (3 finos, 4 normales); tone = el tono de la piel
    static void paint(NativeImage image, Tattoos tattoos, int arm, int tone) {
        if (tattoos == null || !tattoos.any()) {
            return;
        }
        for (int zone = 0; zone < Tattoos.ZONES.length; zone++) {
            int p = tattoos.at(zone);
            int design = Tattoos.design(p);
            if (design == 0 || zone == Tattoos.FACE) {
                continue;
            }
            Ink ink = new Ink(Tattoos.INKS[Tattoos.ink(p)], Tattoos.faded(p), tone);
            boolean mirror = Tattoos.mirror(p);
            switch (zone) {
                case Tattoos.RIGHT_ARM, Tattoos.RIGHT_FOREARM -> limb(image, 40, 32, arm, false, zone == Tattoos.RIGHT_FOREARM, design, ink, mirror,
                        true);
                case Tattoos.LEFT_ARM, Tattoos.LEFT_FOREARM -> limb(image, 48, 48, arm, true, zone == Tattoos.LEFT_FOREARM, design, ink, mirror,
                        true);
                case Tattoos.RIGHT_LEG -> limb(image, 0, 32, 4, false, true, design, ink, mirror, false);
                case Tattoos.LEFT_LEG -> limb(image, 0, 48, 4, true, true, design, ink, mirror, false);
                case Tattoos.CHEST -> torso(image, 20, design, ink, mirror, 3, 1, arm);
                case Tattoos.BELLY -> torso(image, 20, design, ink, mirror, 13, 1, arm);
                case Tattoos.BACK -> torso(image, 32, design, ink, mirror, 2, 2, arm);
                case Tattoos.NECK -> torso(image, 32, design, ink, mirror, 0, 1, arm);
                default -> {
                }
            }
        }
    }

    // ---- Una extremidad (caja de la skin en u, v con ancho w y fondo 4). left = es del lado izquierdo (su cara de fuera es la tercera);
    // lower = la parte de abajo (antebrazo, o la pantorrilla en las piernas)
    private static void limb(NativeImage image, int u, int v, int w, boolean left, boolean lower, int design, Ink ink, boolean mirror,
            boolean isArm) {
        int d = 4;
        int top = (v + d) * S;
        int rows = 12 * S;
        if (wraps(design)) {
            // La tira de las cuatro caras de lado: derecha, delante, izquierda y detrás, seguidas (y así rodean la extremidad)
            int x0 = u * S;
            int perimeter = (2 * d + 2 * w) * S;
            // Qué filas: la manga y la enredadera, toda la extremidad; el resto, una banda en su mitad
            int from;
            int to;
            if (design == 6 || design == 30) {
                from = isArm ? 0 : 8;
                to = rows;
            } else {
                int center = lower ? (isArm ? 17 : 14) : 7;
                from = center - 4;
                to = center + 4;
            }
            for (int y = from; y < to; y++) {
                for (int x = 0; x < perimeter; x++) {
                    int ux = mirror ? perimeter - 1 - x : x;
                    float a = wrapInk(design, ux, y - from, to - from, perimeter, y);
                    if (a > 0.0f) {
                        ink.put(image, x0 + x, top + y, a);
                    }
                }
            }
            return;
        }
        String[] tpl = TEMPLATES.get(design);
        if (tpl == null) {
            return;
        }
        // En la cara de fuera (8 de ancho = su fondo), arriba (brazo) o abajo (antebrazo, pantorrilla)
        int faceX = (left ? u + d + w : u) * S;
        int startY = lower ? (isArm ? rows - tpl.length - 2 : rows - tpl.length - 3) : 2;
        boolean flip = mirror ^ left;
        stamp(image, tpl, faceX, top + startY, d * S, 1, flip, ink);
    }

    // ---- El torso (cara de delante en u = 20, de detrás en u = 32): una plantilla centrada a esa fila (scale 2 = el doble de grande). El
    // tribal de pecho y hombro, con su dibujo propio
    private static void torso(NativeImage image, int u, int design, Ink ink, boolean mirror, int row, int scale, int arm) {
        int x0 = u * S;
        int y0 = 36 * S;
        int width = 8 * S;
        if (design == 7) {
            chestShoulder(image, ink, mirror, arm);
            return;
        }
        if (wraps(design)) {
            // (en el torso, un patrón envolvente se pinta como una franja de lado a lado de esa cara)
            for (int y = 0; y < 8; y++) {
                for (int x = 0; x < width; x++) {
                    float a = wrapInk(design, mirror ? width - 1 - x : x, y, 8, width, y);
                    if (a > 0.0f) {
                        ink.put(image, x0 + x, y0 + row * S / 2 + y, a);
                    }
                }
            }
            return;
        }
        String[] tpl = TEMPLATES.get(design);
        if (tpl == null) {
            return;
        }
        int w = 8 * scale;
        int startX = x0 + (width - w) / 2;
        int startY = y0 + row * S / 2 + (row == 0 ? 0 : 1);
        if (row == 0) {
            // La nuca: más pequeño (la mitad de la plantilla, a lo ancho), justo debajo del cuello
            stampHalf(image, tpl, x0 + (width - 4) / 2, y0, mirror, ink);
            return;
        }
        stamp(image, tpl, startX, startY, w, scale, mirror, ink);
    }

    // Pone una plantilla: cada carácter, scale x scale píxeles; limitada al ancho de la cara
    private static void stamp(NativeImage image, String[] tpl, int x0, int y0, int maxW, int scale, boolean flip, Ink ink) {
        for (int ty = 0; ty < tpl.length; ty++) {
            String row = tpl[ty];
            for (int tx = 0; tx < row.length(); tx++) {
                char c = row.charAt(flip ? row.length() - 1 - tx : tx);
                float a = c == '#' ? 1.0f : c == '+' ? 0.5f : 0.0f;
                if (a <= 0.0f) {
                    continue;
                }
                for (int sy = 0; sy < scale; sy++) {
                    for (int sx = 0; sx < scale; sx++) {
                        int px = tx * scale + sx;
                        if (px < maxW) {
                            ink.put(image, x0 + px, y0 + ty * scale + sy, a);
                        }
                    }
                }
            }
        }
    }

    // La plantilla a la mitad de tamaño (cada 2x2 en 1), para la nuca
    private static void stampHalf(NativeImage image, String[] tpl, int x0, int y0, boolean flip, Ink ink) {
        for (int ty = 0; ty + 1 < tpl.length && ty / 2 < 6; ty += 2) {
            for (int tx = 0; tx < 8; tx += 2) {
                int count = 0;
                for (int k = 0; k < 4; k++) {
                    String row = tpl[ty + k / 2];
                    int cx = tx + k % 2;
                    if (cx < row.length() && row.charAt(flip ? row.length() - 1 - cx : cx) != '.') {
                        count++;
                    }
                }
                if (count >= 2) {
                    ink.put(image, x0 + tx / 2, y0 + ty / 2 + 1, count >= 3 ? 1.0f : 0.6f);
                }
            }
        }
    }

    // ---- Los patrones envolventes: cuánta tinta lleva el punto (x a lo largo de la vuelta, y desde arriba de la banda; h = alto de la
    // banda; p = vuelta completa; absY = fila en la extremidad, para los que la recorren entera)
    private static float wrapInk(int design, int x, int y, int h, int p, int absY) {
        switch (design) {
            case 2 -> {
                // Polinesio: dos líneas que la rodean y dientes de sierra entre ellas
                if (y == 0 || y == h - 1) {
                    return 1.0f;
                }
                int k = Math.floorMod(x, 6);
                return y >= 1 && y <= h - 2 && k < (h - 1 - y) && k >= 0 && y > 1 ? 1.0f : 0.0f;
            }
            case 5 -> {
                // Banda celta: dos cordones entrelazados
                double phase = x * Math.PI * 2.0 / 8.0;
                double a = (h - 1) / 2.0 + (h - 2) / 2.0 * Math.sin(phase);
                double b = (h - 1) / 2.0 - (h - 2) / 2.0 * Math.sin(phase);
                boolean onA = Math.abs(y - a) < 0.75;
                boolean onB = Math.abs(y - b) < 0.75;
                // (en cada cruce, uno pasa por encima: el otro deja un hueco)
                boolean over = Math.floorMod(x / 4, 2) == 0;
                if (onA && onB) {
                    return 1.0f;
                }
                if (onA) {
                    return !over && Math.abs(a - b) < 2.0 ? 0.0f : 1.0f;
                }
                return onB ? over && Math.abs(a - b) < 2.0 ? 0.0f : 1.0f : 0.0f;
            }
            case 6 -> {
                // Manga tribal: bandas en espiral con púas que la recorren entera
                // (cada banda engorda y adelgaza a lo largo, y suelta púas triangulares hacia un lado)
                int base = Math.floorMod(x + (int) Math.round(absY * 1.3), 16);
                int thick = 2 + (int) Math.round(1.5 + 1.5 * Math.sin(absY * 0.45 + x * 0.1));
                if (base < thick) {
                    return 1.0f;
                }
                int out = base - thick;
                int barb = Math.floorMod(absY + x / 3, 6);
                return out < 4 && barb < 4 - out ? 1.0f : 0.0f;
            }
            case 9 -> {
                // Líneas paralelas
                return y % 3 == 0 ? 1.0f : 0.0f;
            }
            case 10 -> {
                // Banda fina
                return y == h / 2 - 1 || y == h / 2 ? 1.0f : 0.0f;
            }
            case 11 -> {
                // Banda gruesa con filo fino arriba y abajo
                return y >= 2 && y <= h - 3 ? 1.0f : y == 0 || y == h - 1 ? 0.6f : 0.0f;
            }
            case 12 -> {
                // Zigzag
                int k = Math.floorMod(x, 8);
                int zig = k < 4 ? k : 7 - k;
                return Math.abs(y - (h / 2 - 2 + zig)) < 1 ? 1.0f : 0.0f;
            }
            case 13 -> {
                // Rombos encadenados
                int k = Math.floorMod(x, 8);
                int dist = Math.abs(k - 4) + Math.abs(y - (h - 1) / 2);
                return dist == 3 ? 1.0f : dist == 0 ? 0.6f : 0.0f;
            }
            case 30 -> {
                // Enredadera en espiral con hojas
                int around = Math.floorMod(x - (int) Math.round(absY * 0.9), p);
                if (around < 1 || around == p - 1) {
                    return 1.0f;
                }
                return Math.floorMod(absY, 5) == 0 && (around == 1 || around == 2) ? 0.6f : 0.0f;
            }
            default -> {
                return 0.0f;
            }
        }
    }

    // ---- Tribal de pecho y hombro: curvas con puntas que suben del pecho al hombro y bajan por la parte de arriba del brazo. Se pinta en
    // el lado derecho (o el izquierdo, en espejo): en el pecho, en la tapa del hombro y en la vuelta de la parte de arriba del brazo
    private static void chestShoulder(NativeImage image, Ink ink, boolean left, int arm) {
        // En el pecho (cara de delante del torso: 16 x 24), la mitad del lado del brazo
        int x0 = 20 * S;
        int y0 = 36 * S;
        for (int y = 0; y < 14; y++) {
            for (int x = 0; x < 9; x++) {
                // (x desde el hombro hacia el centro)
                double curve = Math.floorMod(x + (int) Math.round(y * 0.8), 6);
                boolean ink1 = curve < 2 && y < 13 - x;
                boolean tip = y >= 13 - x && y < 14 - x && curve < 1;
                if (ink1 || tip) {
                    // (en la textura, la izquierda de la cara de delante es el lado DERECHO del personaje)
                    ink.put(image, x0 + (left ? 15 - x : x), y0 + y, ink1 ? 1.0f : 0.6f);
                }
            }
        }
        // El hombro y la parte de arriba del brazo: la misma espiral de la manga, solo hasta el codo
        int u = left ? 48 : 40;
        int v = left ? 48 : 32;
        int perimeter = (8 + 2 * arm) * S;
        int top = (v + 4) * S;
        for (int y = 0; y < 10; y++) {
            for (int x = 0; x < perimeter; x++) {
                float a = wrapInk(6, left ? perimeter - 1 - x : x, y, 10, perimeter, y);
                if (a > 0.0f && y < 10 - Math.abs(x - perimeter / 2) / 3) {
                    ink.put(image, u * S + x, top + y, a);
                }
            }
        }
        // La tapa del hombro (cara de arriba del brazo)
        for (int y = 0; y < 4 * S; y++) {
            for (int x = 0; x < arm * S; x++) {
                if (Math.floorMod(x + y, 4) < 2) {
                    ink.put(image, (u + 4) * S + x, v * S + y, 0.9f);
                }
            }
        }
    }

    // ---- La tinta: color, si está desvaída y el tono de la piel (para conservar luz y sombra)
    private static final class Ink {
        final int r;
        final int g;
        final int b;
        final float strength;
        final float toneLum;

        Ink(int rgb, boolean faded, int tone) {
            int rr = rgb >> 16 & 0xFF;
            int gg = rgb >> 8 & 0xFF;
            int bb = rgb & 0xFF;
            if (faded) {
                // (la tinta vieja se aclara y tira a verdoso azulado)
                rr = (int) (rr * 0.8 + 0x50 * 0.2);
                gg = (int) (gg * 0.8 + 0x6A * 0.2);
                bb = (int) (bb * 0.8 + 0x6A * 0.2);
            }
            r = rr;
            g = gg;
            b = bb;
            strength = faded ? 0.55f : 0.88f;
            toneLum = Math.max(1.0f, lum(tone >> 16 & 0xFF, tone >> 8 & 0xFF, tone & 0xFF));
        }

        // Mezcla la tinta en ese píxel (solo si es piel: con algo pintado y que no sea la ropa interior. Antes se miraba si tenía más rojo que azul, y
        // fallaba con las pieles grises o azuladas y con la cinturilla)
        void put(NativeImage image, int x, int y, float amount) {
            if (x < 0 || y < 0 || x >= image.getWidth() || y >= image.getHeight()) {
                return;
            }
            int abgr = image.getPixelRGBA(x, y);
            int alpha = abgr >>> 24;
            int pr = abgr & 0xFF;
            int pg = abgr >> 8 & 0xFF;
            int pb = abgr >> 16 & 0xFF;
            if (alpha == 0 || NakedSkins.isCloth(x, y)) {
                return;
            }
            // La luz que tiene la piel ahí (sombra o claro) también la tiene la tinta
            float shade = Math.max(0.6f, Math.min(1.25f, lum(pr, pg, pb) / toneLum));
            float a = Math.min(1.0f, strength * amount);
            int nr = (int) (pr + (Math.min(255, r * shade) - pr) * a);
            int ng = (int) (pg + (Math.min(255, g * shade) - pg) * a);
            int nb = (int) (pb + (Math.min(255, b * shade) - pb) * a);
            image.setPixelRGBA(x, y, alpha << 24 | (nb & 0xFF) << 16 | (ng & 0xFF) << 8 | (nr & 0xFF));
        }

        private static float lum(int r, int g, int b) {
            return 0.299f * r + 0.587f * g + 0.114f * b;
        }
    }

    // ---- La cara (mejilla): en la cuadrícula de 8x8 de FaceLayer, un dibujo diminuto según la categoría del diseño. left = mejilla izquierda
    static void paintFace(int[] px, Tattoos tattoos) {
        if (tattoos == null) {
            return;
        }
        int p = tattoos.at(Tattoos.FACE);
        int design = Tattoos.design(p);
        if (design == 0) {
            return;
        }
        int rgb = Tattoos.INKS[Tattoos.ink(p)];
        int argb = (Tattoos.faded(p) ? 0xB0000000 : 0xFF000000) | rgb;
        boolean left = Tattoos.mirror(p);
        int category = Tattoos.CATEGORY[design];
        // (las coordenadas, mirando la cara de frente: la mejilla derecha del personaje queda a la izquierda)
        int[][] dots = switch (category) {
            case 0 -> new int[][] { { 1, 5 }, { 2, 6 } };
            case 1 -> new int[][] { { 1, 5 }, { 1, 6 }, { 2, 5 }, { 2, 6 }, { 1, 7 } };
            case 2 -> new int[][] { { 1, 5 }, { 0, 6 }, { 1, 6 }, { 2, 6 }, { 1, 7 } };
            default -> new int[][] { { 2, 5 }, { 2, 6 } };
        };
        for (int[] dot : dots) {
            int x = left ? 7 - dot[0] : dot[0];
            if (x >= 0 && x < 8 && dot[1] >= 0 && dot[1] < 8) {
                px[dot[1] * 8 + x] = argb;
            }
        }
    }

    static boolean hasFaceTattoo(Tattoos tattoos) {
        return tattoos != null && Tattoos.design(tattoos.at(Tattoos.FACE)) != 0;
    }
}
