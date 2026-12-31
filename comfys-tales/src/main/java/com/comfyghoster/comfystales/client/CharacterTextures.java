package com.comfyghoster.comfystales.client;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import com.comfyghoster.comfystales.Appearance;
import com.comfyghoster.comfystales.ComfysTales;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

// Las texturas del personaje creado (pantalla de creación), pintadas al vuelo como el cuerpo de NakedSkins:
// - la de cada apariencia (128x128, una skin al doble de detalle; se usa con la medida de una skin normal, 64x64). La CARA ES LA DE SU
//   SKIN: esta es una capa TRANSPARENTE que va encima de la cabeza (un pelín más grande) y solo lleva lo que se eligió: el pelo pintado
//   (o la cabeza rapada, o la cresta), el que queda debajo del pelo 3D (para que no se vean huecos) y la barba pintada (la boca queda al
//   aire). Y el PECHO de las mujeres (piel de su tono arriba y el top de la ropa interior, del mismo azul marino que el bóxer)
// - la del pelo y la barba en 3D (64x64, en grises): mechones claros y oscuros que se tiñen del color elegido al dibujarlos
// Dónde va cada cara de la cabeza (en una skin de 64x64): arriba (8,0), abajo (16,0), lado derecho (0,8), delante (8,8), lado izquierdo
// (16,8) y detrás (24,8), de 8x8 cada una; aquí todo al doble. El pecho, una caja de 7x3x2 en (32,0)
public final class CharacterTextures {
    private static final int S = 2;
    private static final int UNDERWEAR = 0x2F3F66;

    private static final Map<String, ResourceLocation> CACHE = new HashMap<>();
    private static ResourceLocation hair;
    private static int counter;

    private CharacterTextures() {
    }

    // La capa de esta apariencia, con "tone" (el tono de su piel: el elegido o el de su skin). Solo desde el hilo de dibujo
    public static ResourceLocation of(Appearance a, int tone) {
        return CACHE.computeIfAbsent(a.textureKey() + "#" + Integer.toHexString(tone), key -> {
            NativeImage image = paint(a, tone);
            ResourceLocation location = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "character/" + (counter++));
            Minecraft.getInstance().getTextureManager().register(location, new DynamicTexture(image));
            return location;
        });
    }

    // Suelta las pintadas (ver NakedSkins.clear)
    static void clear() {
        for (ResourceLocation location : CACHE.values()) {
            Minecraft.getInstance().getTextureManager().release(location);
        }
        CACHE.clear();
    }

    // ¿Hay algo que pintar encima de la cabeza? (con el pelo de su skin y sin barba pintada, no)
    public static boolean paintsHead(Appearance a) {
        return !a.ownHair() || (!a.female() && a.beardStyle() > 0);
    }

    // La de los mechones en grises (pelo y barba 3D)
    public static ResourceLocation hair() {
        if (hair == null) {
            NativeImage image = new NativeImage(64, 64, true);
            Random random = new Random(77);
            for (int x = 0; x < 64; x++) {
                // Cada columna, un mechón con su tono; de vez en cuando uno más oscuro o un brillo
                double strand = 0.78 + random.nextDouble() * 0.14 + (random.nextInt(7) == 0 ? -0.18 : 0.0);
                for (int y = 0; y < 64; y++) {
                    if (y % (3 + random.nextInt(3)) == 0) {
                        strand = Mth.clamp(strand + (random.nextDouble() - 0.5) * 0.08, 0.55, 0.95);
                    }
                    double v = strand + (random.nextDouble() - 0.5) * 0.05 + (random.nextInt(19) == 0 ? 0.12 : 0.0);
                    int g = Mth.clamp((int) (v * 255), 0, 255);
                    image.setPixelRGBA(x, y, 0xFF000000 | g << 16 | g << 8 | g);
                }
            }
            hair = ResourceLocation.fromNamespaceAndPath(ComfysTales.MODID, "character/hair");
            Minecraft.getInstance().getTextureManager().register(hair, new DynamicTexture(image));
        }
        return hair;
    }

    // ================================================================ la pintura
    private static NativeImage paint(Appearance a, int tone) {
        NativeImage image = new NativeImage(64 * S, 64 * S, true);
        // Todo transparente: solo se pinta lo que se eligió
        image.fillRect(0, 0, 64 * S, 64 * S, 0);
        Painter p = new Painter(image, a, tone, new Random(a.textureKey().hashCode()));
        p.top(8, 0);
        p.bottom(16, 0);
        p.side(0, 8, true);
        p.front(8, 8);
        p.side(16, 8, false);
        p.back(24, 8);
        if (a.female()) {
            p.chest(32, 0);
        }
        return image;
    }

    private static final class Painter {
        final NativeImage image;
        final Appearance a;
        final Random random;
        final int skin;
        final int hairColor;
        final String style;

        Painter(NativeImage image, Appearance a, int tone, Random random) {
            this.image = image;
            this.a = a;
            this.random = random;
            this.skin = tone;
            this.hairColor = a.hairRgb();
            this.style = Appearance.HAIR_STYLES[a.hairStyle()];
        }

        // ---- qué lleva pintado (en píxeles de cada cara: 16x16)
        boolean longHair() {
            return style.equals("painted_long") || style.equals("long") || style.equals("bob") || style.equals("braids")
                    || style.equals("curly");
        }

        boolean mohawk() {
            return style.equals("mohawk");
        }

        // La cara: el nacimiento del pelo (sin tapar nunca los ojos: de la fila 6 hacia abajo es la cara de su skin)
        boolean frontHair(int x, int y) {
            if (a.ownHair() || a.bald()) {
                return false;
            }
            if (mohawk()) {
                return y < 2 && x >= 6 && x <= 9;
            }
            if (style.equals("painted_fringe")) {
                // Flequillo: hasta casi las cejas, con las puntas desiguales
                int tip = (x / 2) % 2 == 0 ? 5 : 4;
                return y < tip || ((x <= 1 || x >= 14) && y < 8);
            }
            if (style.equals("painted_long") && (x <= 1 || x >= 14)) {
                return true;
            }
            // (con pelo 3D, solo una franja fina: el resto lo tapa el pelo de encima)
            int line = a.hair3d() ? 2 : (x <= 1 || x >= 14) ? 4 : 3;
            return y < line;
        }

        // Cabeza rapada (calvo y los lados de la cresta): la piel de su tono, encima de su pelo
        boolean frontScalp(int x, int y) {
            return (a.bald() || (mohawk() && !(x >= 6 && x <= 9))) && y < 2;
        }

        boolean sideHair(int x, int y, boolean frontEdgeRight) {
            if (a.ownHair() || a.bald() || mohawk()) {
                return false;
            }
            if (longHair()) {
                return true;
            }
            int towardFront = frontEdgeRight ? x : 15 - x;
            int line = towardFront >= 12 ? 8 : towardFront >= 6 ? 6 : 10;
            return y < line;
        }

        boolean sideScalp(int y) {
            return (a.bald() || mohawk()) && y < 7;
        }

        boolean backHair(int x, int y) {
            if (a.ownHair() || a.bald()) {
                return false;
            }
            if (mohawk()) {
                return x >= 6 && x <= 9;
            }
            return longHair() || y < 12;
        }

        boolean backScalp(int x, int y) {
            return (a.bald() || (mohawk() && !(x >= 6 && x <= 9))) && y < 11;
        }

        // ---- colores
        int skinAt(double light) {
            return shade(skin, light * (1.0 + (random.nextDouble() - 0.5) * 0.035));
        }

        int hairAt(int x, double light) {
            double strand = ((x * 7 + 3) % 5) * 0.025 - 0.05 + (random.nextDouble() - 0.5) * 0.06;
            return shade(hairColor, light + strand);
        }

        // Cabeza rapada: la piel con un poco del color del pelo (el de la cresta, o una sombra si es calvo)
        int scalpAt(double light) {
            return mix(skinAt(light), shade(hairColor, light), mohawk() ? 0.22 : 0.08);
        }

        void set(int u, int v, int x, int y, int rgb) {
            image.setPixelRGBA(u * S + x, v * S + y, abgr(rgb));
        }

        // ---- caras
        void top(int u, int v) {
            if (a.ownHair()) {
                return;
            }
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    boolean strip = x >= 6 && x <= 9;
                    set(u, v, x, y, a.bald() || (mohawk() && !strip) ? scalpAt(1.05) : hairAt(x, 1.05));
                }
            }
        }

        void bottom(int u, int v) {
            if (a.female() || a.beardStyle() < 5) {
                return;
            }
            for (int y = 0; y < 10; y++) {
                for (int x = 0; x < 16; x++) {
                    set(u, v, x, y, hairAt(x, 0.7));
                }
            }
        }

        void back(int u, int v) {
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    double light = 0.9 - y * 0.008;
                    if (backHair(x, y)) {
                        set(u, v, x, y, hairAt(x, light));
                    } else if (backScalp(x, y)) {
                        set(u, v, x, y, scalpAt(light));
                    }
                }
            }
        }

        void side(int u, int v, boolean frontEdgeRight) {
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    double light = 0.93 - y * 0.008;
                    int towardFront = frontEdgeRight ? x : 15 - x;
                    if (beardAt(towardFront, y, true)) {
                        set(u, v, x, y, beardColor(x, light));
                    } else if (sideHair(x, y, frontEdgeRight)) {
                        set(u, v, x, y, hairAt(x, light));
                    } else if (sideScalp(y)) {
                        set(u, v, x, y, scalpAt(light));
                    }
                }
            }
        }

        void front(int u, int v) {
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    double light = 1.0 - Math.max(0, y - 11) * 0.015;
                    if (frontHair(x, y)) {
                        set(u, v, x, y, hairAt(x, light * 0.98));
                    } else if (frontScalp(x, y)) {
                        set(u, v, x, y, scalpAt(light));
                    } else if (beardAt(x, y, false)) {
                        set(u, v, x, y, beardColor(x, light));
                    }
                }
            }
        }

        // ¿Barba pintada en este píxel? (en la cara; en los lados, "x" cuenta desde atrás). La boca, al aire
        boolean beardAt(int x, int y, boolean onSide) {
            int beard = a.beardStyle();
            if (beard == 0 || a.female()) {
                return false;
            }
            if (onSide) {
                return beard != 2 && beard != 3 && x >= 9 && y >= (beard == 1 ? 9 : 8);
            }
            boolean mouth = y >= 12 && y <= 13 && x >= 6 && x <= 9;
            return switch (beard) {
                case 1 -> y >= 11 && !mouth && random.nextInt(3) != 0;
                case 2 -> (y == 11 && x >= 4 && x <= 11) || (y == 12 && (x == 4 || x == 5 || x == 10 || x == 11));
                case 3 -> (y == 11 && x >= 5 && x <= 10) || (y >= 14 && x >= 5 && x <= 10);
                default -> y >= 10 && !mouth && !(y == 10 && x >= 5 && x <= 10);
            };
        }

        int beardColor(int x, double light) {
            // (la de tres días, más clara: puntitos sobre la piel)
            return a.beardStyle() == 1 ? mix(skinAt(light), shade(hairColor, light * 0.9), 0.6) : hairAt(x, light * 0.95);
        }

        // El pecho (mujeres): arriba piel, el resto el top
        void chest(int u, int v) {
            int w = 7;
            int h = 3;
            int d = 2;
            fill(u + d, v, w, d, (x, y) -> skinAt(1.0));
            fill(u + d + w, v, w, d, (x, y) -> shade(UNDERWEAR, 0.55));
            fill(u, v + d, d, h, (x, y) -> y < 2 ? skinAt(0.88) : shade(UNDERWEAR, 0.75));
            fill(u + d, v + d, w, h, (x, y) -> {
                if (y < 2) {
                    return skinAt(y == 0 ? 1.04 : 0.96);
                }
                if (x == 6 || x == 7) {
                    return shade(UNDERWEAR, 0.68);
                }
                return shade(UNDERWEAR, y == 2 ? 1.12 : 0.95 - (y - 2) * 0.02);
            });
            fill(u + d + w, v + d, d, h, (x, y) -> y < 2 ? skinAt(0.88) : shade(UNDERWEAR, 0.75));
            fill(u + d + w + d, v + d, w, h, (x, y) -> shade(UNDERWEAR, 0.6));
        }

        interface Pixel {
            int at(int x, int y);
        }

        void fill(int u, int v, int w, int h, Pixel pixel) {
            for (int y = 0; y < h * S; y++) {
                for (int x = 0; x < w * S; x++) {
                    image.setPixelRGBA(u * S + x, v * S + y, abgr(pixel.at(x, y)));
                }
            }
        }
    }

    // ================================================================ colores
    static int shade(int rgb, double v) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        if (v >= 1.0) {
            double t = Math.min(1.0, (v - 1.0) * 1.6);
            r += (int) ((255 - r) * t * 0.5);
            g += (int) ((255 - g) * t * 0.5);
            b += (int) ((255 - b) * t * 0.5);
        } else {
            r = (int) (r * v);
            g = (int) (g * (v * 0.97));
            b = (int) (b * (v * 0.94));
        }
        return Mth.clamp(r, 0, 255) << 16 | Mth.clamp(g, 0, 255) << 8 | Mth.clamp(b, 0, 255);
    }

    static int mix(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
        int g = (int) Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
        int bl = (int) Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
        return r << 16 | g << 8 | bl;
    }

    private static int abgr(int rgb) {
        return 0xFF000000 | (rgb & 0xFF) << 16 | (rgb & 0xFF00) | (rgb >> 16) & 0xFF;
    }
}
