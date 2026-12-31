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

// Las texturas del personaje creado (pantalla de creación), pintadas al vuelo como el cuerpo de NakedSkins: la de cada apariencia
// (128x128, una skin al doble de detalle; se usa con la medida de una skin normal, 64x64). La CARA ES LA DE SU SKIN: esta es una capa
// TRANSPARENTE que va encima de la cabeza (un pelín más grande) y solo tapa el pelo de la skin (si no, asomaría por debajo del peinado
// elegido): el cuero cabelludo, con la sombra del pelo al nacer, y la frente despejada; también la barba de tres días. Y el PECHO de las
// mujeres (piel de su tono arriba y el top de la ropa interior, del mismo azul marino que el bóxer). El pelo de verdad, con volumen, lo
// dibuja HairRenderer
// Dónde va cada cara de la cabeza (en una skin de 64x64): arriba (8,0), abajo (16,0), lado derecho (0,8), delante (8,8), lado izquierdo
// (16,8) y detrás (24,8), de 8x8 cada una; aquí todo al doble. El pecho, una caja de 7x3x2 en (32,0)
public final class CharacterTextures {
    private static final int S = 2;
    private static final int UNDERWEAR = 0x2F3F66;

    private static final Map<String, ResourceLocation> CACHE = new HashMap<>();
    private static int counter;

    private CharacterTextures() {
    }

    // La capa de esta apariencia, con "tone" (el tono de su piel: el elegido o el de su skin). Solo desde el hilo de dibujo
    public static ResourceLocation of(Appearance a, int tone, ResourceLocation skin) {
        long edges = a.ownHair() ? 0L : NakedSkins.hairEdges(skin);
        int[] beside = edges == 0L ? null : NakedSkins.besideEdges(skin);
        return CACHE.computeIfAbsent(a.textureKey() + "#" + Integer.toHexString(tone) + "#" + edges + (beside == null ? "" : "#" + skin), key -> {
            NativeImage image = paint(a, tone, edges, beside);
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

    // ================================================================ la pintura
    private static NativeImage paint(Appearance a, int tone, long edges, int[] beside) {
        NativeImage image = new NativeImage(64 * S, 64 * S, true);
        // Todo transparente: solo se pinta lo que se eligió
        image.fillRect(0, 0, 64 * S, 64 * S, 0);
        Painter p = new Painter(image, a, tone, edges, new Random(a.textureKey().hashCode()));
        p.top(8, 0);
        p.bottom(16, 0);
        p.side(0, 8, true);
        p.front(8, 8, beside);
        p.side(16, 8, false);
        p.back(24, 8);
        if (a.female()) {
            p.chest(32, 0);
        }
        p.blocks();
        return image;
    }

    private static final class Painter {
        final NativeImage image;
        final Appearance a;
        final Random random;
        final int skin;
        final int hairColor;
        // Qué píxeles de la cara son pelo de la skin (NakedSkins.hairEdges)
        final long edges;
        final String style;
        // Dónde hay barba pintada (en esta textura)
        final boolean[] beard = new boolean[64 * S * 64 * S];

        Painter(NativeImage image, Appearance a, int tone, long edges, Random random) {
            this.edges = edges;
            this.image = image;
            this.a = a;
            this.random = random;
            this.skin = tone;
            this.hairColor = a.hairRgb();
            this.style = Appearance.HAIR_STYLES[a.hairStyle()];
        }

        // ---- qué lleva pintado (en píxeles de cada cara: 16x16)
        boolean mohawk() {
            return style.equals("mohawk") || style.equals("norse");
        }

        boolean fade() {
            return style.equals("undercut");
        }

        // Cuánto color del pelo tiene el cuero cabelludo: casi nada si va rapado; más donde el pelo empieza
        double stubble(int y, int bottom) {
            double fall = Math.max(0.0, Math.min(1.0, (bottom - y) / 5.0));
            return (a.bald() ? 0.08 : mohawk() ? 0.3 : fade() ? 0.5 : 0.75) * (0.35 + 0.65 * fall);
        }

        // Hasta dónde baja por los lados: la patilla llega más abajo y la oreja queda al aire
        int sideLine(int towardFront) {
            return towardFront >= 14 ? 8 : towardFront >= 11 ? 9 : towardFront >= 5 ? 7 : 11;
        }

        // ---- colores
        int skinAt(double light) {
            return shade(skin, light * (1.0 + (random.nextDouble() - 0.5) * 0.035));
        }

        int hairAt(int x, double light) {
            double strand = ((x * 7 + 3) % 5) * 0.025 - 0.05 + (random.nextDouble() - 0.5) * 0.06;
            return shade(hairColor, light + strand);
        }

        // El cuero cabelludo: la piel con algo del color del pelo
        int scalpAt(double light, double amount) {
            return mix(skinAt(light), shade(hairColor, light), amount * (0.85 + random.nextDouble() * 0.3));
        }

        void set(int u, int v, int x, int y, int rgb) {
            image.setPixelRGBA(u * S + x, v * S + y, abgr(rgb));
        }

        void setBeard(int u, int v, int x, int y, int rgb) {
            set(u, v, x, y, rgb);
            beard[(v * S + y) * 64 * S + u * S + x] = true;
        }

        // La piel, con los píxeles del tamaño de los de la cara: cada bloque de SxS, de un solo color. La barba se queda con su detalle
        void blocks() {
            for (int by = 0; by < 64 * S; by += S) {
                for (int bx = 0; bx < 64 * S; bx += S) {
                    boolean whole = true;
                    for (int i = 0; i < S * S && whole; i++) {
                        int x = bx + i % S;
                        int y = by + i / S;
                        whole = !beard[y * 64 * S + x] && image.getPixelRGBA(x, y) != 0;
                    }
                    for (int i = 1; i < S * S && whole; i++) {
                        image.setPixelRGBA(bx + i % S, by + i / S, image.getPixelRGBA(bx, by));
                    }
                }
            }
        }

        // ---- caras
        void top(int u, int v) {
            if (a.ownHair()) {
                return;
            }
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    set(u, v, x, y, scalpAt(1.02, stubble(0, 5)));
                }
            }
        }

        void bottom(int u, int v) {
            if (a.female() || a.beardStyle() < 5) {
                return;
            }
            for (int y = 0; y < 10; y++) {
                for (int x = 0; x < 16; x++) {
                    setBeard(u, v, x, y, hairAt(x, 0.7));
                }
            }
        }

        void back(int u, int v) {
            if (a.ownHair()) {
                return;
            }
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    double light = 0.92 - y * 0.006;
                    set(u, v, x, y, y < 12 ? scalpAt(light, stubble(y, 12)) : skinAt(light));
                }
            }
        }

        void side(int u, int v, boolean frontEdgeRight) {
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    double light = 0.95 - y * 0.006;
                    int towardFront = frontEdgeRight ? x : 15 - x;
                    int line = sideLine(towardFront);
                    if (beardAt(towardFront, y, true)) {
                        setBeard(u, v, x, y, beardColor(x, light));
                    } else if (!a.ownHair() && y < line) {
                        set(u, v, x, y, scalpAt(light, stubble(y, line)));
                    } else if (!a.ownHair()) {
                        // (la piel, por si el pelo de la skin bajaba más)
                        set(u, v, x, y, skinAt(light));
                    }
                }
            }
        }

        // La cara: la frente despejada (sin tapar nunca los ojos ni las cejas: de la fila 6 hacia abajo es la cara de su skin)
        void front(int u, int v, int[] beside) {
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    double light = 1.0 - Math.max(0, y - 11) * 0.015;
                    if (!a.ownHair() && y < 6) {
                        set(u, v, x, y, y < 2 ? scalpAt(light, stubble(y, 3)) : skinAt(light));
                    } else if (hair(x / 2, y / 2) && !beardAt(x, y, false)) {
                        // (el pelo de la skin que enmarca la cara: patillas, melena... No va con el peinado nuevo)
                        set(u, v, x, y, skinAt(light));
                    } else if (beardAt(x, y, false)) {
                        setBeard(u, v, x, y, beardColor(x, light));
                    } else if (beside != null && (hair(x / 2 - 1, y / 2) || hair(x / 2 + 1, y / 2) || hair(x / 2, y / 2 - 1) || hair(x / 2, y / 2 + 1))) {
                        image.setPixelRGBA(u * S + x, v * S + y, beside[y * 16 + x]);
                    }
                }
            }
        }

        // ¿Es pelo de la skin este píxel de la cara (de 8x8)?
        boolean hair(int x, int y) {
            return x >= 0 && x < 8 && y >= 0 && y < 8 && (edges >>> (y * 8 + x) & 1L) != 0L;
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
