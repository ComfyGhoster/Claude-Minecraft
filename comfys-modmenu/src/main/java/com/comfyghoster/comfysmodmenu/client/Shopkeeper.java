package com.comfyghoster.comfysmodmenu.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

// EL TENDERO: un aldeano en pixel art asomado detrás del mostrador (el pie de la ventana) en la portada de la tienda. Respira, parpadea y sigue el
// ratón con los ojos; si se pasa el ratón por donde está, se agacha para no tapar nada. Al ir a ver mods da un saltito, levanta los brazos y se tira
// hacia abajo. Todo es un muelle y una gravedad: si se vuelve a Explorar a medio caer, sube desde donde estuviera
final class Shopkeeper {
    // Cada letra es un color (ver color()); el punto, nada
    private static final String[] BODY = {
            "......KKKKKKKKKK......",
            ".....KSSSSSSSSSSK.....",
            ".....KTSSSSSSSSTK.....",
            ".....KTSSSSSSSSTK.....",
            ".....KTBBBBBBBBTK.....",
            ".....KTWWSSSSWWTK.....",
            ".....KTWWSNNSWWTK.....",
            ".....KTSSSNNSSSTK.....",
            ".....KPPSSNNSSPPK.....",
            ".....KTSMMNNMMSTK.....",
            ".....KTTSSnnSSTTK.....",
            "......KKKKnnKKKK......",
            "...KKKRRAWAWAWRRKKK...",
            "..KRRRRRAWAWAWRRRRRK..",
            "..KRRRRRAWAWAWRRRRRK..",
            "..KRCCCCCCCCCCCCCCRK..",
            "..KRCCCCCSSSSCCCCCRK..",
            "..KrCCCCCTTTTCCCCCrK..",
            "...KKKKKKKKKKKKKKKK...",
            "...KRRRRAWAWAWRRRRK...",
            "...KRRRRAWAWAWRRRRK...",
            "...KRRRRAWAWAWRRRRK...",
            "...KrrrrAWAWAWrrrrK..." };
    // Con los brazos arriba: lo que cambia (las filas de los brazos cruzados pasan a ser delantal)
    private static final String APRON = "...KRRRRAWAWAWRRRRK...";
    private static final String[] ARM = { ".KKK", "KSSK", "KTTK", "KCCK", "KCCK", "KCCK", "KCCK", "KCCK", "KRCK", "KRCK", ".KRK" };
    private static final int PIXEL = 2;
    static final int WIDTH = BODY[0].length() * PIXEL;
    private static final int HEIGHT = BODY.length * PIXEL;

    // Cuánto está hundido detrás del mostrador (0 = de pie del todo; HEIGHT = escondido) y a qué velocidad baja (píxeles por segundo)
    private float sunk = HEIGHT + 4.0f;
    private float speed;
    private boolean wasShown;
    private float waiting = 0.35f;

    // shown: ¿estamos en Explorar? (x, floor): su esquina de abajo a la izquierda, donde empieza el mostrador
    void draw(GuiGraphics g, boolean shown, int x, int floor, int mouseX, int mouseY, float dt, long now, float night) {
        if (wasShown && !shown) {
            // El saltito antes de tirarse
            speed = Math.min(speed, 0.0f) - 130.0f;
        }
        wasShown = shown;
        boolean near = mouseX >= x - 6 && mouseX < x + WIDTH + 6 && mouseY >= floor - HEIGHT - 4 && mouseY < floor;
        if (shown && waiting > 0.0f) {
            waiting -= dt;
            return;
        }
        for (float left = dt; left > 0.0f; left -= 0.008f) {
            float h = Math.min(left, 0.008f);
            if (shown) {
                float rest = near ? HEIGHT - 13.0f : 0.0f;
                speed += ((rest - sunk) * 170.0f - speed * 15.0f) * h;
            } else {
                speed += 1150.0f * h;
            }
            sunk += speed * h;
        }
        if (!shown && sunk > HEIGHT + 4.0f) {
            sunk = HEIGHT + 4.0f;
            speed = 0.0f;
            return;
        }
        int y = floor - HEIGHT + Math.round(sunk);
        float shade = 1.0f - 0.2f * night;
        // (parpadea cada pocos segundos; asustado al tirarse, no)
        boolean blink = shown && now % 3700L < 130L;
        int look = mouseX < x ? 0 : mouseX >= x + WIDTH ? 1 : -1;
        int breath = shown && Math.sin(now / 520.0) > 0.0 ? 1 : 0;
        ModMenuScreen.clip(g, x - 12, floor - HEIGHT - 30, x + WIDTH + 12, floor);
        g.drawManaged(() -> {
            for (int row = 0; row < BODY.length; row++) {
                String line = !shown && row >= 15 && row <= 18 ? APRON : BODY[row];
                // (al respirar, la cabeza sube un poco)
                int ry = y + row * PIXEL - (row < 12 ? breath : 0);
                row(g, line, x, ry, shade, blink && (row == 5 || row == 6));
            }
            // (al saltar sube por encima del mostrador: la túnica sigue hacia abajo)
            for (int i = 0; i < 8; i++) {
                row(g, BODY[BODY.length - 1], x, y + HEIGHT + i * PIXEL, shade, false);
            }
            if (breath > 0) {
                row(g, BODY[11], x, y + 11 * PIXEL + 1, shade, false);
            }
            if (!blink) {
                // Las pupilas: hacia donde está el ratón; de frente, juntas hacia la nariz
                int ry = y + 5 * PIXEL - breath;
                int a = look == 0 ? 7 : 8;
                int b = look == 1 ? 14 : 13;
                int green = tint(0x2F7D4C, shade);
                g.fill(x + a * PIXEL, ry, x + (a + 1) * PIXEL, ry + 2 * PIXEL, green);
                g.fill(x + b * PIXEL, ry, x + (b + 1) * PIXEL, ry + 2 * PIXEL, green);
            }
            if (!shown) {
                // ¡Brazos arriba!
                int wave = now / 60L % 2L == 0L ? 1 : 0;
                for (int i = 0; i < ARM.length; i++) {
                    row(g, ARM[i], x + PIXEL, y + (3 + i) * PIXEL - wave, shade, false);
                    row(g, new StringBuilder(ARM[i]).reverse().toString(), x + 17 * PIXEL, y + (3 + i) * PIXEL - 1 + wave, shade, false);
                }
            }
        });
        g.disableScissor();
    }

    // Una fila de píxeles (los seguidos del mismo color, de una vez)
    private static void row(GuiGraphics g, String line, int x, int y, float shade, boolean closed) {
        for (int i = 0; i < line.length();) {
            char c = line.charAt(i);
            int end = i + 1;
            while (end < line.length() && line.charAt(end) == c) {
                end++;
            }
            if (c != '.') {
                g.fill(x + i * PIXEL, y, x + end * PIXEL, y + PIXEL, tint(color(closed && c == 'W' ? 'T' : c), shade));
            }
            i = end;
        }
    }

    private static int color(char c) {
        return switch (c) {
            case 'K' -> 0x3B2519;
            case 'S' -> 0xD2A083;
            case 'T' -> 0xB98468;
            case 'B' -> 0x4A2D1D;
            case 'W' -> 0xFFFFFF;
            case 'N' -> 0xBF8467;
            case 'n' -> 0xA56C52;
            case 'P' -> 0xE0907F;
            case 'M' -> 0x7C4535;
            case 'R' -> 0x7A5340;
            case 'r' -> 0x614031;
            case 'C' -> 0x8D624C;
            // (el delantal, a rayas como la carpa)
            case 'A' -> 0xC23A2E;
            default -> 0xFF00FF;
        };
    }

    private static int tint(int color, float shade) {
        return 0xFF000000 | Mth.floor((color >> 16 & 255) * shade) << 16 | Mth.floor((color >> 8 & 255) * shade) << 8 | Mth.floor((color & 255) * shade);
    }
}
