package com.comfyghoster.comfystales.client;

import com.comfyghoster.comfystales.Face;
import com.comfyghoster.comfystales.client.ClientFaces.Expression;
import com.comfyghoster.comfystales.client.ClientFaces.Mouth;
import com.comfyghoster.comfystales.client.ClientFaces.MouthPose;

// EL PIXEL ART DE LA CARA: 8x8 píxeles, los mismos que la cara de una skin (1 píxel = 1 píxel de skin). Devuelve el color de cada píxel
// (ARGB; 0 = transparente: se ve la skin debajo). x de 0 a 7 de izquierda a derecha tal como se ve la textura; y de 0 (arriba) a 7.
// Posiciones como en la cara de Steve: cejas en la fila 2, ojos en la 4 (los grandes, también la 5), nariz en la 5 y boca en la 6-7.
//  - Cara de la SKIN: solo párpados (al parpadear) y boca (al hablar), del color de su piel
//  - Cara PROPIA: piel, cejas, ojos (con su estilo, color y pestañas), nariz y boca, y la expresión encima
final class FacePainter {
    private static final int INSIDE = 0xFF3A1214;
    private static final int TEETH = 0xFFEDE6DA;
    private static final int WHITE = 0xFFF4F1EC;
    private static final int LASH = 0xFF231A17;
    private static final int CLOSED = 0xFF3A2A26;

    private FacePainter() {
    }

    static int[] paint(Face face, int tone, int browRgb, Expression expression, boolean blink, MouthPose mouth) {
        int[] px = new int[64];
        int skin = 0xFF000000 | tone;
        int lip = 0xFF000000 | (Face.LIP_COLORS[face.lipColor()] < 0 ? mix(tone, 0x9A4A4A, 0.45) : Face.LIP_COLORS[face.lipColor()]);
        int lipDark = shade(lip, 0.75);
        if (!face.custom()) {
            // La cara de su skin: solo lo que se mueve
            if (blink) {
                set(px, 1, 4, shade(skin, 0.9));
                set(px, 2, 4, shade(skin, 0.9));
                set(px, 5, 4, shade(skin, 0.9));
                set(px, 6, 4, shade(skin, 0.9));
            }
            if (mouth.shape() != Mouth.CLOSED) {
                talking(px, mouth, skin);
            }
            return px;
        }
        Expression e = face.expressions() ? expression : Expression.NEUTRAL;
        // Piel (sin tocar las columnas de los lados, donde muchas skins tienen el pelo)
        for (int y = 3; y <= 7; y++) {
            for (int x = 1; x <= 6; x++) {
                set(px, x, y, skin);
            }
        }
        // Nariz: una sombra suave
        set(px, 3, 5, shade(skin, 0.92));
        set(px, 4, 5, shade(skin, 0.92));
        brows(px, face.brows(), 0xFF000000 | browRgb, e);
        eyes(px, face, e, blink || e == Expression.SLEEPING, skin);
        if (mouth.shape() != Mouth.CLOSED) {
            talking(px, mouth, skin);
        } else {
            restingMouth(px, face.mouthStyle(), e, lip, lipDark, skin);
        }
        return px;
    }

    // ---- Cejas: su estilo, y la expresión las mueve (enfado: lo de dentro baja; miedo y sorpresa: suben; cansancio: lo de fuera baja)
    private static void brows(int[] px, int style, int color, Expression e) {
        if (style == 0) {
            return;
        }
        int row = (e == Expression.FEAR || e == Expression.SURPRISE) ? 1 : 2;
        int innerRow = (e == Expression.ANGRY || e == Expression.PAIN) ? 3 : row;
        int outerRow = e == Expression.TIRED ? Math.min(3, row + 1) : row;
        for (int side = 0; side < 2; side++) {
            int outer = side == 0 ? 1 : 6;
            int inner = side == 0 ? 2 : 5;
            int far = side == 0 ? 0 : 7;
            set(px, outer, outerRow, color);
            set(px, inner, innerRow, color);
            if (style == 2) {
                set(px, far, outerRow, color);
            } else if (style == 3) {
                set(px, far, Math.min(3, outerRow + 1), color);
            }
        }
    }

    // ---- Ojos
    private static void eyes(int[] px, Face face, Expression e, boolean closed, int skin) {
        int iris = 0xFF000000 | face.eyeRgb();
        int pupil = shade(iris, 0.6);
        int style = face.eyeStyle();
        boolean tall = style == 1 || style == 3;
        for (int side = 0; side < 2; side++) {
            int outer = side == 0 ? 1 : 6;
            int inner = side == 0 ? 2 : 5;
            if (closed) {
                set(px, outer, 4, CLOSED);
                set(px, inner, 4, CLOSED);
                continue;
            }
            switch (e) {
                case HAPPY -> {
                    // Ojos sonrientes: un arco cerrado
                    set(px, outer, 3, CLOSED);
                    set(px, inner, 3, CLOSED);
                    set(px, outer, 4, shade(skin, 0.94));
                    set(px, inner, 4, shade(skin, 0.94));
                    continue;
                }
                case PAIN -> {
                    // Apretados: > <
                    set(px, outer, 3, CLOSED);
                    set(px, inner, 4, CLOSED);
                    set(px, outer, 5, CLOSED);
                    continue;
                }
                case FEAR -> {
                    // Muy abiertos, pupila pequeña
                    set(px, outer, 3, WHITE);
                    set(px, inner, 3, WHITE);
                    set(px, outer, 4, WHITE);
                    set(px, inner, 4, 0xFF1A1414);
                    continue;
                }
                case SURPRISE -> {
                    set(px, outer, 3, WHITE);
                    set(px, inner, 3, WHITE);
                    set(px, outer, 4, WHITE);
                    set(px, inner, 4, iris);
                    continue;
                }
                default -> {
                }
            }
            // El estilo del ojo
            switch (style) {
                case 1 -> { // grandes
                    set(px, outer, 4, WHITE);
                    set(px, inner, 4, iris);
                    set(px, outer, 5, WHITE);
                    set(px, inner, 5, pupil);
                }
                case 2 -> { // pequeños
                    set(px, inner, 4, iris);
                }
                case 3 -> { // redondos, con brillo
                    set(px, outer, 4, iris);
                    set(px, inner, 4, WHITE);
                    set(px, outer, 5, pupil);
                    set(px, inner, 5, pupil);
                }
                case 4 -> { // almendrados, con raya
                    set(px, outer, 4, WHITE);
                    set(px, inner, 4, iris);
                    set(px, outer, 3, LASH);
                    set(px, inner, 3, LASH);
                }
                default -> { // clásicos
                    set(px, outer, 4, WHITE);
                    set(px, inner, 4, iris);
                }
            }
            // Pestañas: un píxel oscuro encima del blanco del ojo (el lado de fuera)
            if (face.lashes() && style != 4) {
                set(px, outer, 3, LASH);
            }
            // Enfado: el párpado de dentro baja; cansancio: párpados caídos
            if (e == Expression.ANGRY) {
                set(px, inner, 3, CLOSED);
            } else if (e == Expression.TIRED) {
                set(px, outer, 4, shade(skin, 0.85));
                if (tall) {
                    set(px, outer, 5, shade(skin, 0.85));
                }
                set(px, inner, 3, shade(skin, 0.8));
            }
        }
    }

    // ---- Boca en reposo: su estilo o la de la expresión
    private static void restingMouth(int[] px, int style, Expression e, int lip, int lipDark, int skin) {
        switch (e) {
            case HAPPY -> {
                set(px, 2, 5, lipDark);
                set(px, 5, 5, lipDark);
                set(px, 2, 6, lip);
                set(px, 3, 6, INSIDE);
                set(px, 4, 6, INSIDE);
                set(px, 5, 6, lip);
                return;
            }
            case ANGRY -> {
                set(px, 3, 6, lipDark);
                set(px, 4, 6, lipDark);
                set(px, 2, 7, lipDark);
                set(px, 5, 7, lipDark);
                return;
            }
            case FEAR -> {
                set(px, 3, 6, INSIDE);
                set(px, 4, 6, INSIDE);
                set(px, 3, 7, INSIDE);
                set(px, 4, 7, INSIDE);
                return;
            }
            case SURPRISE -> {
                set(px, 2, 6, lip);
                set(px, 3, 6, INSIDE);
                set(px, 4, 6, INSIDE);
                set(px, 5, 6, lip);
                set(px, 3, 7, INSIDE);
                set(px, 4, 7, INSIDE);
                return;
            }
            case PAIN -> {
                set(px, 2, 6, lipDark);
                set(px, 3, 6, TEETH);
                set(px, 4, 6, TEETH);
                set(px, 5, 6, lipDark);
                return;
            }
            default -> {
            }
        }
        switch (style) {
            case 1 -> { // sonrisa
                set(px, 2, 5, lipDark);
                set(px, 5, 5, lipDark);
                set(px, 3, 6, lipDark);
                set(px, 4, 6, lipDark);
            }
            case 2 -> { // pequeña
                set(px, 3, 6, lip);
                set(px, 4, 6, lip);
            }
            case 3 -> { // labios
                set(px, 2, 6, lipDark);
                set(px, 3, 6, lipDark);
                set(px, 4, 6, lipDark);
                set(px, 5, 6, lipDark);
                set(px, 3, 7, lip);
                set(px, 4, 7, lip);
            }
            default -> { // línea
                set(px, 3, 6, lipDark);
                set(px, 4, 6, lipDark);
            }
        }
    }

    // ---- Boca hablando (igual con cara propia o de la skin): DISCRETA, del tono de la piel (más oscuro dentro), sin dientes blancos ni
    // labios: una rendija de 2 píxeles en el centro que se abre un poco (una fila más, más clara) solo al abrir mucho la boca
    private static void talking(int[] px, MouthPose mouth, int skin) {
        float open = mouth.open();
        int dark = shade(skin, 0.6);
        int soft = shade(skin, 0.74);
        switch (mouth.shape()) {
            case WIDE, ROUND, TEETH -> {
                set(px, 3, 6, dark);
                set(px, 4, 6, dark);
                if (open > 0.65f && mouth.shape() != Mouth.TEETH) {
                    set(px, 3, 7, soft);
                    set(px, 4, 7, soft);
                }
            }
            case NARROW -> {
                set(px, 3, 6, soft);
                set(px, 4, 6, soft);
            }
            default -> {
            }
        }
    }

    private static void set(int[] px, int x, int y, int argb) {
        if (x >= 0 && x < 8 && y >= 0 && y < 8) {
            px[y * 8 + x] = argb;
        }
    }

    static int shade(int argb, double v) {
        int r = (int) Math.min(255, ((argb >> 16) & 0xFF) * v);
        int g = (int) Math.min(255, ((argb >> 8) & 0xFF) * v);
        int b = (int) Math.min(255, (argb & 0xFF) * v);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    static int mix(int a, int b, double t) {
        int r = (int) (((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = (int) (((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = (int) ((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return (r << 16) | (g << 8) | bl;
    }
}
