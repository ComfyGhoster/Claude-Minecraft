import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

import javax.imageio.ImageIO;

import com.comfyghoster.comfystales.GarmentShapes;
import com.comfyghoster.comfystales.GarmentShapes.Box;

// Genera las texturas de las prendas de Comfy's Tales (textures/entity/garment/<id>.png, 64x64), sus iconos (textures/item/<id>.png,
// 16x16) y los modelos de los objetos (models/item/<id>.json), a partir de las MISMAS medidas que usa el mod (GarmentShapes).
// Cada píxel de cada cara de cada caja se pinta sabiendo dónde está en 3D: así los estampados (cuadros, trama vaquera, acolchado...)
// siguen de una cara a otra y las costuras, botones y bolsillos caen donde deben. Además pinta la CAPA DE RELIEVE de cada caja que la
// tenga (lo pintado ahí sale del modelo como cubitos: cuellos, puños, hebillas...).
// Uso (desde la carpeta del proyecto):
//   javac -d build-ropa comfys-tales/src/main/java/com/comfyghoster/comfystales/GarmentShapes.java herramientas/GenerarRopa.java
//   java -cp build-ropa GenerarRopa comfys-tales/src/main/resources/assets/comfystales
public class GenerarRopa {
    enum Face {
        TOP, BOTTOM, RIGHT, FRONT, LEFT, BACK
    }

    // Un píxel de una cara: su caja, su cara, su posición 3D (centro del píxel, en el espacio de la pieza), "a" = posición alrededor de la
    // caja (en las caras de los lados: delante, izquierda, detrás, derecha, seguidas), "v" = desde arriba de la caja, y (i, j) en la cara
    record P(Box box, Face face, double x, double y, double z, double a, double v, int i, int j, int cols, int rows) {
        boolean side() {
            return face != Face.TOP && face != Face.BOTTOM;
        }

        // Fila desde abajo (0 = la última)
        int fromBottom() {
            return rows - 1 - j;
        }

        // Columna centrada en la cara de delante (0 = el centro, negativo = a la derecha del personaje)
        double cx() {
            return x - (box.x() + box.w() / 2.0);
        }
    }

    interface Painter {
        int base(P p);

        default int relief(P p) {
            return 0;
        }
    }

    private static final Map<String, Painter> PAINTERS = new HashMap<>();
    private static final Map<String, String[]> ICONS = new HashMap<>();
    private static final Map<String, Map<Character, Integer>> ICON_COLORS = new HashMap<>();
    // Las prendas que ya tenían icono bueno (se deja el suyo)
    private static final java.util.Set<String> KEEP_ICON = java.util.Set.of("straw_hat", "wool_cap", "wool_scarf", "linen_shirt",
            "cloth_trousers", "leather_boots");

    // ---- Colores

    static int rgb(int hex) {
        return 0xFF000000 | hex;
    }

    static int shade(int c, double f) {
        int r = (int) Math.max(0, Math.min(255, ((c >> 16) & 255) * f));
        int g = (int) Math.max(0, Math.min(255, ((c >> 8) & 255) * f));
        int b = (int) Math.max(0, Math.min(255, (c & 255) * f));
        return (c & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    static int mix(int a, int b, double t) {
        t = Math.max(0, Math.min(1, t));
        int r = (int) Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    // Ruido por píxel (0 a 1), fijo para cada posición
    static double n(double x, double y, double z, int seed) {
        long h = (long) Math.floor(x * 7.0 + 1000) * 73856093L ^ (long) Math.floor(y * 7.0 + 1000) * 19349663L
                ^ (long) Math.floor(z * 7.0 + 1000) * 83492791L ^ seed * 2654435761L;
        h ^= h >>> 13;
        h *= 0x5bd1e995L;
        h ^= h >>> 15;
        return (h & 0xFFFF) / 65535.0;
    }

    static double n(P p, int seed) {
        return n(p.x, p.y, p.z, seed + p.face.ordinal() * 31);
    }

    // Tela: el color con un poco de grano y una trama muy suave
    static int cloth(int c, P p, double grain) {
        double weave = ((Math.floor(p.a + p.x) + Math.floor(p.v + p.z)) % 2 == 0) ? 1.0 : 0.965;
        return shade(c, (1.0 - grain / 2 + grain * n(p, 3)) * weave);
    }

    // Sombras de la tela: más oscuro abajo de cada caja (pliegues) y algo más claro arriba
    static int folds(int c, P p) {
        if (!p.side()) {
            return p.face == Face.BOTTOM ? shade(c, 0.8) : shade(c, 1.04);
        }
        double f = 1.0;
        if (p.fromBottom() == 0) {
            f = 0.86;
        } else if (p.j == 0) {
            f = 1.04;
        }
        return shade(c, f);
    }

    // Punto (lana): canalé vertical y pequeñas "v"
    static int knit(int c, P p) {
        int col = (int) Math.floor(p.a + (p.side() ? 0 : p.x));
        int row = (int) Math.floor(p.v + (p.side() ? 0 : p.z));
        double f = (col % 2 == 0) ? 1.05 : 0.9;
        if ((row + col) % 3 == 0) {
            f *= 0.95;
        }
        return shade(c, f * (0.96 + 0.08 * n(p, 7)));
    }

    // Vaquero: sarga en diagonal
    static int denim(int c, P p) {
        int k = (int) Math.floor(p.a + p.v + (p.side() ? 0 : p.x + p.z));
        double f = k % 3 == 0 ? 1.1 : k % 3 == 1 ? 0.97 : 0.92;
        return shade(c, f * (0.95 + 0.1 * n(p, 11)));
    }

    // Cuero: manchas grandes suaves, puntitos oscuros y algo de brillo
    static int leather(int c, P p) {
        double big = n(Math.floor(p.x / 3), Math.floor(p.y / 3), Math.floor(p.z / 3), 21);
        double f = 0.9 + 0.2 * big;
        if (n(p, 5) > 0.92) {
            f *= 0.82;
        }
        if (n(p, 6) > 0.95) {
            f *= 1.15;
        }
        return shade(c, f);
    }

    // Paja trenzada (diagonales alternas)
    static int straw(P p, double u, double w) {
        int a = (int) Math.floor(u);
        int b = (int) Math.floor(w);
        boolean over = ((a / 2) + (b / 2)) % 2 == 0;
        int c = over ? rgb(0xE3C06A) : rgb(0xC79D47);
        if ((a + b) % 2 == 0) {
            c = shade(c, 1.06);
        }
        return shade(c, 0.94 + 0.12 * n(p, 9));
    }

    // Cuadros (franela): dos franjas que se cruzan y unas líneas finas
    static int plaid(P p, int base, int dark, int line) {
        double a = p.side() ? p.a : p.x + 20;
        double v = p.side() ? p.v : p.z + 20;
        boolean bandA = Math.floorMod((int) Math.floor(a), 6) < 2;
        boolean bandV = Math.floorMod((int) Math.floor(v), 6) < 2;
        int c = base;
        if (bandA && bandV) {
            c = shade(dark, 0.8);
        } else if (bandA || bandV) {
            c = mix(base, dark, 0.6);
        }
        if (Math.floorMod((int) Math.floor(a), 6) == 4 || Math.floorMod((int) Math.floor(v), 6) == 4) {
            c = mix(c, line, 0.45);
        }
        return shade(c, 0.95 + 0.08 * n(p, 13));
    }

    // ---- Pintar

    private static BufferedImage img;

    static void put(int u, int v, int color) {
        if (u >= 0 && v >= 0 && u < 64 && v < 64) {
            img.setRGB(u, v, color);
        }
    }

    // Recorre las caras de una caja: para cada píxel, su posición 3D y dónde va en la textura (u0, v0 = el origen de la distribución)
    static void forEachPixel(Box b, int u0, int v0, java.util.function.BiConsumer<P, int[]> action) {
        double x0 = b.x();
        double x1 = b.x() + b.w();
        double y0 = b.y();
        double y1 = b.y() + b.h();
        double z0 = b.z();
        double z1 = b.z() + b.d();
        int w = b.w();
        int h = b.h();
        int d = b.d();
        for (int i = 0; i < w; i++) {
            for (int j = 0; j < d; j++) {
                double x = x0 + i + 0.5;
                double z = z1 - j - 0.5;
                action.accept(new P(b, Face.TOP, x, y0, z, x - x0, -1, i, j, w, d), new int[] { u0 + d + i, v0 + j });
                action.accept(new P(b, Face.BOTTOM, x, y1, z, x - x0, h, i, j, w, d), new int[] { u0 + d + w + i, v0 + j });
            }
        }
        for (int j = 0; j < h; j++) {
            double y = y0 + j + 0.5;
            double v = j + 0.5;
            for (int i = 0; i < d; i++) {
                double z = z1 - i - 0.5;
                action.accept(new P(b, Face.RIGHT, x0, y, z, 2 * w + d + (z1 - z), v, i, j, d, h), new int[] { u0 + i, v0 + d + j });
                double zl = z0 + i + 0.5;
                action.accept(new P(b, Face.LEFT, x1, y, zl, w + (zl - z0), v, i, j, d, h), new int[] { u0 + d + w + i, v0 + d + j });
            }
            for (int i = 0; i < w; i++) {
                double x = x0 + i + 0.5;
                action.accept(new P(b, Face.FRONT, x, y, z0, x - x0, v, i, j, w, h), new int[] { u0 + d + i, v0 + d + j });
                double xb = x1 - i - 0.5;
                action.accept(new P(b, Face.BACK, xb, y, z1, w + d + (x1 - xb), v, i, j, w, h), new int[] { u0 + 2 * d + w + i, v0 + d + j });
            }
        }
    }

    static void paintGarment(String id, File out) throws Exception {
        img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Painter painter = PAINTERS.get(id);
        for (Box b : GarmentShapes.allBoxes(id)) {
            forEachPixel(b, b.u(), b.v(), (p, uv) -> put(uv[0], uv[1], painter.base(p)));
        }
        for (Box b : GarmentShapes.allBoxes(id)) {
            if (b.hasRelief()) {
                forEachPixel(b, b.ru(), b.rv(), (p, uv) -> put(uv[0], uv[1], painter.relief(p)));
            }
        }
        if (id.equals("wool_scarf")) {
            scarfTails();
        }
        ImageIO.write(img, "png", out);
    }

    // ---- Las prendas

    static {
        // Sombrero de paja: copa y ala trenzadas, con la cinta azul; paja suelta en el borde del ala (relieve)
        PAINTERS.put("straw_hat", new Painter() {
            public int base(P p) {
                if (p.box.w() == 9) {
                    // La copa: la cinta azul abajo (con un brillo arriba)
                    if (p.side() && p.j >= 2) {
                        return p.j == 2 ? rgb(0x3D6DBE) : rgb(0x24467F);
                    }
                    return p.side() ? straw(p, p.a, p.v) : straw(p, p.x * 1.3, p.z * 1.3);
                }
                // El ala: en círculos alrededor de la copa; por debajo, más oscura
                double r = Math.sqrt(p.x * p.x + p.z * p.z);
                int c = straw(p, r * 2.0 + Math.atan2(p.z, p.x) * 3, r);
                if (p.face == Face.BOTTOM) {
                    c = shade(c, 0.72);
                } else if (p.side()) {
                    c = shade(c, 0.85);
                }
                return r > 7.0 && p.face == Face.TOP ? shade(c, 0.9) : c;
            }

            public int relief(P p) {
                double r = Math.sqrt(p.x * p.x + p.z * p.z);
                if (p.side() && n(p, 41) < 0.45) {
                    return straw(p, p.a * 3, p.v + 5);
                }
                if (p.face == Face.TOP && r > 7.2 && n(p, 42) < 0.18) {
                    return shade(straw(p, p.x, p.z), 1.05);
                }
                return 0;
            }
        });
        // Gorro de lana: rojo de punto con dos rayas blancas, la vuelta blanca acanalada y el pompón mullido
        PAINTERS.put("wool_cap", new Painter() {
            public int base(P p) {
                if (p.box.w() == 3) {
                    return shade(rgb(0xF2EEE6), 0.88 + 0.16 * n(p, 2));
                }
                if (p.box.h() == 2) {
                    return knit(rgb(0xE9E3D6), p);
                }
                boolean stripe = p.side() && (p.j == 1 || p.j == 3);
                return folds(knit(stripe ? rgb(0xEDE7DA) : rgb(0xB0262E), p), p);
            }

            public int relief(P p) {
                if (p.box.w() == 3) {
                    return n(p, 4) < 0.75 ? shade(rgb(0xF4F1EA), 0.85 + 0.2 * n(p, 5)) : 0;
                }
                // La vuelta: un cordón de punto cada dos columnas
                return p.side() && Math.floorMod((int) Math.floor(p.a), 2) == 0 ? knit(rgb(0xF0EBDF), p) : 0;
            }
        });
        // Sombrero de vaquero: fieltro marrón, la copa con el pellizco arriba, cinta de cuero con una concha de plata
        PAINTERS.put("cowboy_hat", new Painter() {
            int felt(P p) {
                return shade(rgb(0x8B5A33), 0.9 + 0.16 * n(p, 17));
            }

            public int base(P p) {
                if (p.box.w() == 9) {
                    if (p.side() && p.j == 3) {
                        if (p.face == Face.FRONT && Math.abs(p.cx()) < 1.0) {
                            return rgb(0xD9DCE0);
                        }
                        return shade(rgb(0x3A2416), 0.95 + 0.1 * n(p, 2));
                    }
                    int c = felt(p);
                    if (p.face == Face.TOP && Math.abs(p.x) < 1.0) {
                        c = shade(c, 0.78);
                    }
                    return p.side() && p.j == 0 ? shade(c, 1.08) : c;
                }
                int c = felt(p);
                if (p.face == Face.BOTTOM) {
                    return shade(c, 0.72);
                }
                return p.side() ? shade(c, 0.8) : c;
            }

            public int relief(P p) {
                // Los dos lados levantados del pellizco de la copa
                if (p.face == Face.TOP && Math.abs(p.x) > 1.5 && Math.abs(p.x) < 3.6) {
                    return shade(felt(p), 1.08);
                }
                return 0;
            }
        });
        // Sombrero de mago: azul noche con estrellas doradas, cinta dorada en relieve
        PAINTERS.put("wizard_hat", new Painter() {
            int cloth(P p) {
                int c = shade(rgb(0x2E2A7A), 0.88 + 0.18 * n(p, 19));
                // Estrellitas y lunas sueltas
                if (n(Math.floor(p.x), Math.floor(p.y), Math.floor(p.z), 23 + p.face.ordinal()) > 0.93) {
                    return rgb(0xF2CE52);
                }
                return c;
            }

            public int base(P p) {
                if (p.box.w() == 14) {
                    return p.face == Face.BOTTOM ? shade(rgb(0x1E1B55), 0.9) : p.side() ? shade(rgb(0x2E2A7A), 0.8) : cloth(p);
                }
                if (p.box.w() == 9 && p.side() && p.j == 3) {
                    return rgb(0xD9AE3A);
                }
                if (p.box.w() == 1) {
                    return rgb(0xF2CE52);
                }
                return cloth(p);
            }

            public int relief(P p) {
                if (p.side() && p.j == 3) {
                    return p.face == Face.FRONT && Math.abs(p.cx()) < 1.0 ? rgb(0xFFF1B0) : rgb(0xE8BE48);
                }
                return 0;
            }
        });
        // Gorro de aventurero: fieltro verde, la vuelta más oscura y la punta que se oscurece hacia el final
        PAINTERS.put("adventurer_cap", new Painter() {
            public int base(P p) {
                int green = rgb(0x3F9440);
                if (p.box.h() == 1) {
                    return shade(rgb(0x2C6B2D), 0.92 + 0.12 * n(p, 2));
                }
                double tip = p.box.w() <= 2 ? 0.78 : p.box.w() == 4 ? 0.88 : 1.0;
                int c = shade(green, tip * (0.9 + 0.16 * n(p, 29)));
                return p.side() && p.j == 0 ? shade(c, 1.07) : c;
            }

            public int relief(P p) {
                // La costura de la vuelta (algunos puntos)
                return p.side() && Math.floorMod((int) Math.floor(p.a), 3) == 0 ? rgb(0x245724) : 0;
            }
        });
        // Boina de bardo: terciopelo morado, botón dorado y una pluma blanca con la punta roja
        PAINTERS.put("bard_beret", new Painter() {
            public int base(P p) {
                if (p.box.w() == 1) {
                    // La pluma: el cañón en el centro y las barbas blancas; la punta (arriba), roja
                    boolean shaft = p.face == Face.FRONT || p.face == Face.BACK ? false : Math.abs(p.z + 0.0) < 0.6;
                    int c = p.v < 3 ? mix(rgb(0xC8322E), rgb(0xF4F1EA), p.v / 3.0) : rgb(0xF4F1EA);
                    if (shaft) {
                        c = rgb(0xD8D2C4);
                    }
                    return shade(c, 0.9 + 0.12 * n(p, 2));
                }
                if (p.box.w() == 2) {
                    return rgb(0xE0B84A);
                }
                int c = shade(rgb(0x6A2D8E), 0.88 + 0.18 * n(p, 31));
                if (p.face == Face.BOTTOM) {
                    return shade(c, 0.7);
                }
                return p.side() ? shade(c, 0.85) : c;
            }
        });
        // Gorrito de arquero: fieltro verde, las alas algo más oscuras por debajo y una pluma roja con el cañón blanco
        PAINTERS.put("archer_cap", new Painter() {
            public int base(P p) {
                if (p.box.w() == 1) {
                    boolean shaft = (p.face == Face.LEFT || p.face == Face.RIGHT) && p.i == 1;
                    int c = shaft ? rgb(0xEDE6D6) : mix(rgb(0xE04A3A), rgb(0x8E1F1C), p.v / 9.0);
                    return shade(c, 0.9 + 0.14 * n(p, 2));
                }
                int felt = shade(rgb(0x3E7D35), 0.88 + 0.18 * n(p, 47));
                if (p.box.h() == 1) {
                    return p.face == Face.BOTTOM ? shade(rgb(0x2B5A25), 0.9) : p.side() ? shade(felt, 0.85) : shade(felt, 1.05);
                }
                if (p.box.w() == 4) {
                    return shade(felt, 0.93);
                }
                return p.side() && p.fromBottom() == 0 ? shade(felt, 0.86) : felt;
            }
        });
        // Gorra: roja de seis gajos con una estrella blanca delante; la visera, verde por debajo
        PAINTERS.put("baseball_cap", new Painter() {
            public int base(P p) {
                int red = shade(rgb(0xC0302F), 0.93 + 0.1 * n(p, 2));
                if (p.box.w() == 1) {
                    return red;
                }
                if (p.box.d() == 5) {
                    return p.face == Face.BOTTOM ? rgb(0x2F4A2F) : p.side() ? shade(red, 0.8) : red;
                }
                // Los gajos (costuras) y la estrella de delante
                if (p.face == Face.FRONT && p.j >= 1 && p.j <= 3) {
                    double cx = p.cx();
                    if ((Math.abs(cx) < 0.6 && p.j <= 3) || (Math.abs(cx) < 1.6 && p.j == 2)) {
                        return rgb(0xF4F2EE);
                    }
                }
                if (p.face == Face.TOP && (Math.abs(p.x) < 0.6 || Math.abs(p.z) < 0.6)) {
                    return shade(red, 0.78);
                }
                if (p.side() && Math.floorMod((int) Math.floor(p.a), 8) == 0) {
                    return shade(red, 0.82);
                }
                return p.side() && p.fromBottom() == 0 ? shade(red, 0.86) : red;
            }
        });
        // Bufanda: de punto azul con rayas blancas y el nudo delante en relieve
        PAINTERS.put("wool_scarf", new Painter() {
            public int base(P p) {
                boolean stripe = Math.floorMod((int) Math.floor(p.a + (p.side() ? 0 : p.x)), 6) < 2;
                return knit(stripe ? rgb(0xE8E4DA) : rgb(0x2D56A6), p);
            }

            public int relief(P p) {
                // El nudo: delante, algo a la izquierda (donde salen las puntas)
                if (p.face == Face.FRONT && p.cx() > 0.5 && p.cx() < 3.5) {
                    return knit(rgb(0x264A90), p);
                }
                return 0;
            }
        });
        // Camisa de lino: crema, costuras laterales, botones; cuello y puños en relieve
        PAINTERS.put("linen_shirt", new Painter() {
            int linen(P p) {
                return cloth(rgb(0xE6DCC2), p, 0.08);
            }

            public int base(P p) {
                int c = linen(p);
                boolean body = p.box.part() == GarmentShapes.Part.BODY;
                if (body && p.face == Face.FRONT) {
                    if (Math.abs(p.cx()) < 0.6 && p.j > 1) {
                        c = shade(c, 0.9);
                        if (p.j % 3 == 2) {
                            return rgb(0x7A5A3A);
                        }
                    }
                }
                if (p.side() && (p.face == Face.LEFT || p.face == Face.RIGHT) && Math.floorMod(p.i, 4) == 3) {
                    c = shade(c, 0.94);
                }
                if (!body && p.side() && p.fromBottom() <= 1) {
                    c = shade(c, 0.93);
                }
                return folds(c, p);
            }

            public int relief(P p) {
                boolean body = p.box.part() == GarmentShapes.Part.BODY;
                if (body) {
                    // El cuello: dos picos delante y la tira por detrás
                    if (p.face == Face.FRONT && p.j <= 1 && Math.abs(p.cx()) > 0.8 && Math.abs(p.cx()) < 2.6 - p.j) {
                        return shade(linen(p), 1.06);
                    }
                    if (p.face == Face.BACK && p.j == 0) {
                        return shade(linen(p), 1.02);
                    }
                    return 0;
                }
                // Los puños
                return p.side() && p.fromBottom() == 1 ? shade(linen(p), 0.97) : 0;
            }
        });
        // Túnica medieval: verde musgo, ribetes bordados, cinturón con bolsa; faldón hasta medio muslo
        PAINTERS.put("tunic", new Painter() {
            int wool(P p) {
                return cloth(rgb(0x4E6E3C), p, 0.1);
            }

            int trim(P p) {
                return Math.floorMod((int) Math.floor(p.a), 2) == 0 ? rgb(0xC9A04A) : rgb(0x8E6B2C);
            }

            public int base(P p) {
                GarmentShapes.Part part = p.box.part();
                if (part == GarmentShapes.Part.RIGHT_LEG || part == GarmentShapes.Part.LEFT_LEG) {
                    if (p.side() && p.fromBottom() == 0) {
                        return trim(p);
                    }
                    return p.face == Face.TOP ? 0 : folds(wool(p), p);
                }
                if (part == GarmentShapes.Part.BODY) {
                    if (p.side() && (p.j == 8 || p.j == 9)) {
                        if (p.face == Face.FRONT && Math.abs(p.cx()) < 1.0) {
                            return rgb(0xBFA05A);
                        }
                        return shade(rgb(0x4A2E1A), 0.95 + 0.1 * n(p, 4));
                    }
                    // El escote con sus cordones
                    if (p.face == Face.FRONT && p.j <= 3 && Math.abs(p.cx()) < 1.0 + p.j * 0.3) {
                        return p.j % 2 == 0 && Math.abs(p.cx()) < 0.6 ? rgb(0xA3824C) : rgb(0x2B3B22);
                    }
                    return folds(wool(p), p);
                }
                // Mangas, con el ribete en el puño
                return p.side() && p.fromBottom() == 0 ? trim(p) : folds(wool(p), p);
            }

            public int relief(P p) {
                if (p.box.part() == GarmentShapes.Part.BODY) {
                    if (p.side() && p.j == 8) {
                        return p.face == Face.FRONT && Math.abs(p.cx()) < 1.0 ? rgb(0xD8B868) : shade(rgb(0x4A2E1A), 1.05);
                    }
                    // La bolsa de cuero, en la cadera derecha
                    if (p.face == Face.FRONT && p.j >= 9 && p.j <= 10 && p.cx() < -1.5 && p.cx() > -3.6) {
                        return leather(rgb(0x6B4426), p);
                    }
                }
                return 0;
            }
        });
        // Gambesón: acolchado de lino crudo con pespuntes en rombo y franjas mullidas (relieve), cuello alto
        PAINTERS.put("gambeson", new Painter() {
            int pad(P p) {
                return cloth(rgb(0xC6B086), p, 0.08);
            }

            public int base(P p) {
                int c = pad(p);
                if (p.side()) {
                    int a = (int) Math.floor(p.a);
                    int v = (int) Math.floor(p.v);
                    if (Math.floorMod(a + v, 4) == 0 || Math.floorMod(a - v, 4) == 0) {
                        c = shade(c, 0.84);
                    }
                }
                if (p.box.part() == GarmentShapes.Part.BODY && p.face == Face.FRONT && Math.abs(p.cx()) < 0.6) {
                    return p.j % 2 == 0 ? rgb(0x5A3D24) : shade(c, 0.86);
                }
                if (p.face == Face.TOP && (p.box.part() == GarmentShapes.Part.RIGHT_LEG || p.box.part() == GarmentShapes.Part.LEFT_LEG)) {
                    return 0;
                }
                return folds(c, p);
            }

            public int relief(P p) {
                if (!p.side()) {
                    return 0;
                }
                if (p.box.part() == GarmentShapes.Part.BODY && p.j == 0) {
                    return shade(pad(p), 1.05);
                }
                // Franjas acolchadas
                return Math.floorMod((int) Math.floor(p.v), 3) == 1 ? shade(pad(p), 1.06) : 0;
            }
        });
        // Sudadera con capucha: gris jaspeado, bolsillo, cordones blancos, puños y bajo acanalados; la capucha sobre la espalda
        PAINTERS.put("hoodie", new Painter() {
            int fleece(P p) {
                return shade(rgb(0x52575F), 0.86 + 0.24 * n(p, 37));
            }

            public int base(P p) {
                if (p.box.w() == 7) {
                    // La capucha: por fuera gris, por dentro (delante) oscura
                    return p.face == Face.FRONT ? rgb(0x26292E) : folds(fleece(p), p);
                }
                int c = fleece(p);
                boolean body = p.box.part() == GarmentShapes.Part.BODY;
                if (body && p.face == Face.FRONT && p.j >= 7 && p.j <= 10 && Math.abs(p.cx()) < 3.0) {
                    c = shade(c, 0.88);
                }
                if (p.side() && p.fromBottom() <= 1) {
                    c = knit(shade(rgb(0x464B52), 1.0), p);
                }
                return folds(c, p);
            }

            public int relief(P p) {
                if (p.box.w() == 7) {
                    // Pliegues de la capucha caída
                    return (p.face == Face.TOP || p.face == Face.BACK) && n(p, 43) < 0.35 ? shade(fleece(p), 1.05) : 0;
                }
                boolean body = p.box.part() == GarmentShapes.Part.BODY;
                if (body && p.face == Face.FRONT) {
                    // Los cordones
                    if (p.j <= 4 && (Math.abs(p.cx() - 1.0) < 0.5 || Math.abs(p.cx() + 1.0) < 0.5)) {
                        return p.j == 4 ? rgb(0xBFC3C8) : rgb(0xEDEFF2);
                    }
                    // El borde del bolsillo
                    if (p.j == 7 && Math.abs(p.cx()) < 2.6) {
                        return shade(fleece(p), 0.95);
                    }
                    return 0;
                }
                // Puños acanalados
                return !body && p.side() && p.fromBottom() == 1 ? knit(rgb(0x4A4F57), p) : 0;
            }
        });
        // Chaqueta de cuero: negra con brillos, cremallera, solapas y hombreras en relieve
        PAINTERS.put("leather_jacket", new Painter() {
            int hide(P p) {
                return leather(rgb(0x232022), p);
            }

            public int base(P p) {
                int c = hide(p);
                boolean body = p.box.part() == GarmentShapes.Part.BODY;
                if (body && p.face == Face.FRONT && Math.abs(p.cx() - 0.5) < 0.5) {
                    return p.j % 2 == 0 ? rgb(0xB8BCC2) : rgb(0x8D9196);
                }
                if (p.side() && p.j == 0) {
                    c = shade(c, 1.3);
                }
                if (!body && p.side() && p.fromBottom() == 0) {
                    return rgb(0x8D9196);
                }
                return folds(c, p);
            }

            public int relief(P p) {
                boolean body = p.box.part() == GarmentShapes.Part.BODY;
                if (body) {
                    // Las solapas en V y el cuello de detrás
                    if (p.face == Face.FRONT && p.j <= 3 && Math.abs(p.cx()) > 0.6 + p.j * 0.5 && Math.abs(p.cx()) < 2.4 + p.j * 0.5) {
                        return shade(hide(p), 1.25);
                    }
                    return p.face == Face.BACK && p.j == 0 ? shade(hide(p), 1.2) : 0;
                }
                // Hombreras (encima del hombro)
                return p.face == Face.TOP && p.j >= 1 && p.j <= 2 ? shade(hide(p), 1.3) : 0;
            }
        });
        // Camisa de franela: cuadros rojos y negros; mangas remangadas (debajo se ve el brazo) con la vuelta en relieve
        PAINTERS.put("flannel_shirt", new Painter() {
            int flannel(P p) {
                return plaid(p, rgb(0xB32B30), rgb(0x2A1416), rgb(0xE8C35A));
            }

            public int base(P p) {
                boolean body = p.box.part() == GarmentShapes.Part.BODY;
                if (!body && p.side() && p.j >= 8) {
                    return 0;
                }
                if (!body && p.face == Face.BOTTOM) {
                    return 0;
                }
                int c = flannel(p);
                if (body && p.face == Face.FRONT && Math.abs(p.cx()) < 0.6 && p.j > 1 && p.j % 3 == 2) {
                    return rgb(0xEDE6D6);
                }
                return folds(c, p);
            }

            public int relief(P p) {
                boolean body = p.box.part() == GarmentShapes.Part.BODY;
                if (body) {
                    if (p.face == Face.FRONT && p.j <= 1 && Math.abs(p.cx()) > 0.8 && Math.abs(p.cx()) < 2.6 - p.j) {
                        return shade(flannel(p), 1.08);
                    }
                    return p.face == Face.BACK && p.j == 0 ? flannel(p) : 0;
                }
                // La manga remangada: dos vueltas
                return p.side() && (p.j == 6 || p.j == 7) ? shade(flannel(p), p.j == 7 ? 0.92 : 1.05) : 0;
            }
        });
        // Pantalones de tela: lana marrón, cinturón con hebilla dorada, un parche en la rodilla
        PAINTERS.put("cloth_trousers", new Painter() {
            int wool(P p) {
                return cloth(rgb(0x6B4E36), p, 0.1);
            }

            public int base(P p) {
                if (p.box.part() == GarmentShapes.Part.BODY) {
                    if (p.side() && p.j <= 1) {
                        if (p.face == Face.FRONT && Math.abs(p.cx()) < 1.0) {
                            return rgb(0xD6AE48);
                        }
                        return shade(rgb(0x2F1F14), 0.95 + 0.1 * n(p, 4));
                    }
                    return p.face == Face.TOP ? 0 : folds(wool(p), p);
                }
                int c = wool(p);
                // Un parche más claro en la rodilla derecha
                if (p.box.part() == GarmentShapes.Part.RIGHT_LEG && p.face == Face.FRONT && p.j >= 4 && p.j <= 6 && p.i >= 1 && p.i <= 2) {
                    c = cloth(rgb(0x8A6A4A), p, 0.08);
                }
                if ((p.face == Face.LEFT || p.face == Face.RIGHT) && p.i == 1) {
                    c = shade(c, 0.9);
                }
                return folds(c, p);
            }

            public int relief(P p) {
                if (p.box.part() == GarmentShapes.Part.BODY) {
                    if (p.face == Face.FRONT && p.j <= 1 && Math.abs(p.cx()) < 1.0) {
                        return rgb(0xE8C25C);
                    }
                    return 0;
                }
                // El bajo doblado
                return p.side() && p.fromBottom() == 0 ? shade(wool(p), 0.92) : 0;
            }
        });
        // Vaqueros: azul gastado más claro en muslos y rodillas, costuras doradas, cinturón; bolsillos de atrás y bajos vueltos
        PAINTERS.put("jeans", new Painter() {
            int jean(P p) {
                int c = denim(rgb(0x3A5A8C), p);
                if (p.box.part() != GarmentShapes.Part.BODY && p.face == Face.FRONT && p.j >= 2 && p.j <= 7) {
                    c = mix(c, rgb(0x7E9CC6), 0.25 + 0.1 * Math.sin(p.j));
                }
                return c;
            }

            public int base(P p) {
                if (p.box.part() == GarmentShapes.Part.BODY) {
                    if (p.side() && p.j <= 1) {
                        if (p.face == Face.FRONT && Math.abs(p.cx()) < 1.0) {
                            return rgb(0xC9CDD2);
                        }
                        return shade(rgb(0x3E2A1C), 0.95 + 0.1 * n(p, 4));
                    }
                    return p.face == Face.TOP ? 0 : folds(jean(p), p);
                }
                int c = jean(p);
                // Costuras laterales doradas, a puntos
                if ((p.face == Face.LEFT || p.face == Face.RIGHT) && p.i == 2 && p.j % 2 == 0) {
                    return rgb(0xC7893A);
                }
                // Rodilla rota (hilos blancos) en la izquierda
                if (p.box.part() == GarmentShapes.Part.LEFT_LEG && p.face == Face.FRONT && p.j == 5 && p.i >= 1 && p.i <= 2) {
                    return rgb(0xDCE3EC);
                }
                return folds(c, p);
            }

            public int relief(P p) {
                if (p.box.part() == GarmentShapes.Part.BODY) {
                    if (p.face == Face.FRONT && p.j <= 1 && Math.abs(p.cx()) < 1.0) {
                        return rgb(0xDADDE2);
                    }
                    // Trabillas
                    return p.side() && p.j <= 1 && Math.floorMod((int) Math.floor(p.a), 5) == 2 ? jean(p) : 0;
                }
                // Bolsillos de atrás
                if (p.face == Face.BACK && p.j >= 1 && p.j <= 3 && p.i >= 0 && p.i <= 3 && !(p.j == 3 && (p.i == 0 || p.i == 3))) {
                    return shade(jean(p), 0.93);
                }
                // Bajos vueltos
                return p.side() && p.fromBottom() == 0 ? shade(rgb(0x5C7BAA), 0.95 + 0.1 * n(p, 2)) : 0;
            }
        });
        // Peto vaquero: azul claro, el peto con un parche de girasol en el bolsillo y los tirantes cruzados por detrás; el resto del torso es
        // transparente (se ve lo que lleves debajo)
        PAINTERS.put("overalls", new Painter() {
            int jean(P p) {
                return denim(rgb(0x4E7DB4), p);
            }

            boolean onBody(P p) {
                if (p.j >= 8 && p.side()) {
                    return true;
                }
                double cx = p.cx();
                return switch (p.face) {
                    case FRONT -> (p.j >= 2 && Math.abs(cx) < 3.1) || (Math.abs(Math.abs(cx) - 2.5) < 0.9);
                    case BACK -> Math.abs(Math.abs(cx) - (2.5 - p.j * 0.3)) < 0.9;
                    case TOP -> Math.abs(Math.abs(p.x) - 2.5) < 0.9;
                    default -> false;
                };
            }

            public int base(P p) {
                if (p.box.part() == GarmentShapes.Part.BODY) {
                    if (!onBody(p)) {
                        return 0;
                    }
                    // El parche del girasol en el bolsillo del peto
                    if (p.face == Face.FRONT && p.j >= 4 && p.j <= 6 && Math.abs(p.cx()) < 1.6) {
                        boolean center = p.j == 5 && Math.abs(p.cx()) < 0.6;
                        return center ? rgb(0x5A3A1E) : rgb(0xF0C232);
                    }
                    return folds(jean(p), p);
                }
                return folds(jean(p), p);
            }

            public int relief(P p) {
                if (p.box.part() == GarmentShapes.Part.BODY) {
                    // Los botones dorados de los tirantes
                    if (p.face == Face.FRONT && p.j == 2 && Math.abs(Math.abs(p.cx()) - 2.5) < 0.6) {
                        return rgb(0xE0B84A);
                    }
                    // El borde del bolsillo
                    if (p.face == Face.FRONT && p.j == 3 && Math.abs(p.cx()) < 2.1) {
                        return shade(jean(p), 0.92);
                    }
                    return 0;
                }
                return p.side() && p.fromBottom() == 0 ? shade(jean(p), 1.05) : 0;
            }
        });
        // Botas de cuero: marrón con cordones y suela oscura; la vuelta de arriba en relieve
        PAINTERS.put("leather_boots", new Painter() {
            public int base(P p) {
                int c = leather(rgb(0x7A4A28), p);
                if (p.side() && p.fromBottom() == 0 || p.face == Face.BOTTOM) {
                    return shade(rgb(0x2E1D12), 0.95 + 0.1 * n(p, 2));
                }
                // Los cordones: cruzados, solo en el centro
                if (p.face == Face.FRONT && p.j >= 1 && p.j <= 4 && (p.i == 1 || p.i == 2) && (p.i + p.j) % 2 == 0) {
                    return rgb(0xC9B48A);
                }
                return p.face == Face.TOP ? 0 : folds(c, p);
            }

            public int relief(P p) {
                return p.side() && p.j == 0 ? leather(rgb(0xA0703F), p) : 0;
            }
        });
        // Botas altas: cuero oscuro hasta la rodilla, dos correas con hebilla, la vuelta de arriba en relieve
        PAINTERS.put("tall_boots", new Painter() {
            public int base(P p) {
                if (p.side() && p.fromBottom() == 0 || p.face == Face.BOTTOM) {
                    return shade(rgb(0x221510), 0.95 + 0.1 * n(p, 2));
                }
                if (p.side() && (p.j == 4 || p.j == 7)) {
                    return p.face == Face.LEFT || p.face == Face.RIGHT ? rgb(0xB5B9BE) : shade(rgb(0x2E1D12), 1.0);
                }
                return p.face == Face.TOP ? 0 : folds(leather(rgb(0x4A2D1C), p), p);
            }

            public int relief(P p) {
                if (p.side() && p.j <= 1) {
                    return leather(rgb(0x6B4429), p);
                }
                return (p.face == Face.LEFT || p.face == Face.RIGHT) && (p.j == 4 || p.j == 7) && p.i == 1 ? rgb(0xD7DBE0) : 0;
            }
        });
        // Zapatillas: lona blanca con una franja roja a los lados, cordones; la suela gruesa en relieve
        PAINTERS.put("sneakers", new Painter() {
            public int base(P p) {
                int white = shade(rgb(0xEEEEEC), 0.95 + 0.07 * n(p, 2));
                if (p.face == Face.BOTTOM || p.side() && p.fromBottom() == 0) {
                    return rgb(0xD9D2C2);
                }
                if ((p.face == Face.LEFT || p.face == Face.RIGHT) && p.j == 2 && p.i >= 1) {
                    return rgb(0xD23A35);
                }
                if (p.face == Face.FRONT && p.j <= 1) {
                    return p.i % 2 == 0 ? rgb(0x2C2F36) : white;
                }
                return p.face == Face.TOP ? 0 : white;
            }

            public int relief(P p) {
                if (p.side() && p.fromBottom() == 0) {
                    return shade(rgb(0xF2EFE8), 0.97);
                }
                return p.face == Face.FRONT && p.j == 0 && (p.i == 1 || p.i == 2) ? rgb(0x2C2F36) : 0;
            }
        });
    }

    // Las puntas de la bufanda (tela simulada): de punto azul con rayas blancas y flecos abajo
    static void scarfTails() {
        int[][] tails = { { 32, 0, 4, 14 }, { 40, 0, 4, 12 } };
        for (int[] t : tails) {
            for (int j = 0; j < t[3]; j++) {
                for (int i = 0; i < t[2]; i++) {
                    int c;
                    if (j >= t[3] - 2) {
                        // Flecos: hilos sueltos alternos
                        c = (i + j) % 2 == 0 ? rgb(0xE8E4DA) : 0;
                    } else {
                        boolean stripe = Math.floorMod(j, 6) < 2;
                        int base = stripe ? rgb(0xE8E4DA) : rgb(0x2D56A6);
                        c = shade(base, (i % 2 == 0 ? 1.04 : 0.92) * (0.96 + 0.08 * n(i, j, 0, 77)));
                    }
                    put(t[0] + i, t[1] + j, c);
                }
            }
        }
    }

    // ---- Iconos (16x16, pintados a mano: cada letra es un color de su paleta; "." transparente)

    static void icon(String id, Map<Character, Integer> colors, String... rows) {
        ICONS.put(id, rows);
        ICON_COLORS.put(id, colors);
    }

    static Map<Character, Integer> palette(Object... pairs) {
        Map<Character, Integer> map = new HashMap<>();
        for (int k = 0; k < pairs.length; k += 2) {
            map.put((Character) pairs[k], rgb((Integer) pairs[k + 1]));
        }
        map.put('#', rgb(0x1E1A16));
        return map;
    }

    static {
        icon("cowboy_hat", palette('a', 0xA06A3C, 'b', 0x8B5A33, 'c', 0x6A4224, 'k', 0x3A2416, 's', 0xD9DCE0),
                "................",
                "................",
                "................",
                ".....######.....",
                "....#aaaaaa#....",
                "....#ab##ba#....",
                "....#bbbbbb#....",
                "#...#bbbbbb#...#",
                "#a..#kkskkk#..a#",
                "#ab##########ba#",
                ".#abbbbbbbbbbbc#",
                "..##ccccccccc##.",
                "....#########...",
                "................",
                "................",
                "................");
        icon("wizard_hat", palette('a', 0x4A44A8, 'b', 0x2E2A7A, 'c', 0x1E1B55, 'y', 0xF2CE52, 'g', 0xD9AE3A),
                "................",
                "...........##...",
                "..........#ay#..",
                ".........#ab#...",
                "........#abb#...",
                ".......#aybb#...",
                "......#abbb#....",
                ".....#abbbbb#...",
                ".....#bbybbb#...",
                "....#abbbbbbb#..",
                "....#gggyggggg#.",
                "..##bbbbbbbbbb##",
                ".#cbbbbbbbbbbbc#",
                "..##cccccccccc##",
                "....##########..",
                "................");
        icon("adventurer_cap", palette('a', 0x5BB55A, 'b', 0x3F9440, 'c', 0x2C6B2D),
                "................",
                "................",
                "....######......",
                "...#aaaaab#.....",
                "..#aabbbbbb#....",
                "..#abbbbbbbb#...",
                "..#bbbbbbbbbb#..",
                "..#cccccccbbbb#.",
                "..#cccccccc#bbb#",
                "...########.#bb#",
                ".............#b#",
                "..............#c",
                "...............#",
                "................",
                "................",
                "................");
        icon("bard_beret", palette('a', 0x8A44B0, 'b', 0x6A2D8E, 'c', 0x4A1E66, 'w', 0xF4F1EA, 'r', 0xC8322E, 'g', 0xE0B84A),
                "...........rr...",
                "..........rww...",
                ".........ww#....",
                "........ww#.....",
                ".......ww#......",
                "...#####w###....",
                "..#aaaaaaaaa#...",
                ".#aabbbgbbbbb#..",
                "#abbbbbbbbbbbb#.",
                "#bbbbbbbbbbbbbc#",
                ".#ccbbbbbbbbcc#.",
                "..#cccccccccc#..",
                "...##########...",
                "................",
                "................",
                "................");
        icon("archer_cap", palette('a', 0x5BA34E, 'b', 0x3E7D35, 'c', 0x2B5A25, 'r', 0xE04A3A, 'd', 0x8E1F1C, 'w', 0xEDE6D6),
                "..........rr....",
                ".........rrd....",
                "........rrd.....",
                ".......rrd......",
                "......#wd.......",
                ".....#a#bb#.....",
                "....#aabbbb##...",
                "...#aabbbbbbbb#.",
                "..#abbbbbbbbcc#.",
                ".#abbbbbbbbbbc#.",
                "#aabbbbbbbbbbbc#",
                "#cccbbbbbbbbbcc#",
                ".#ccc######ccc#.",
                "..###......###..",
                "................",
                "................");
        icon("baseball_cap", palette('a', 0xD8443F, 'b', 0xC0302F, 'c', 0x8E2221, 'w', 0xF4F2EE, 'g', 0x2F4A2F),
                "................",
                "................",
                "................",
                ".......##.......",
                ".....##bb##.....",
                "....#aaaaab#....",
                "...#aawwaabb#...",
                "...#awwwwabb#...",
                "...#aawwabbb#...",
                "...#bbbbbbbb#...",
                "...#cccccccccc#.",
                "....##########g#",
                "............###.",
                "................",
                "................",
                "................");
        icon("tunic", palette('a', 0x62884C, 'b', 0x4E6E3C, 'c', 0x3A5230, 'y', 0xC9A04A, 'l', 0x4A2E1A, 'g', 0xBFA05A),
                "................",
                "...###....###...",
                "..#aab#..#baa#..",
                ".#aabbb##bbbaa#.",
                "#aabbbb#cbbbbaa#",
                "#abbbbbbbbbbbba#",
                "#yy#bbbbbbbb#yy#",
                ".##.#bbbbbbb#.##",
                "....#bbbbbbb#...",
                "....#llllgll#...",
                "....#bbbbbbb#...",
                "...#bbbbbbbbb#..",
                "...#cbbbbbbbc#..",
                "...#yyyyyyyyy#..",
                "...###########..",
                "................");
        icon("gambeson", palette('a', 0xDCC79C, 'b', 0xC6B086, 'c', 0xA48F68, 'l', 0x5A3D24),
                "................",
                "...####..####...",
                "..#aabb##bbaa#..",
                ".#aacbbllbbcaa#.",
                "#abbbbblbbbbbba#",
                "#acccccllccccca#",
                "#bbb#bblbbb#bbb#",
                "#ccc#cclccc#ccc#",
                ".###.bblbbb#.##.",
                "....#cclcccc#...",
                "....#bblbbbb#...",
                "....#cclcccc#...",
                "...#bbblbbbbb#..",
                "...#ccccccccc#..",
                "...###########..",
                "................");
        icon("tall_boots", palette('a', 0x6B4429, 'b', 0x4A2D1C, 'c', 0x2E1D12, 's', 0xB5B9BE),
                "................",
                "..#####..#####..",
                "..#aaaa#.#aaaa#.",
                "..#aaaa#.#aaaa#.",
                "..#bbbb#.#bbbb#.",
                "..#bbbs#.#bbbs#.",
                "..#bbbb#.#bbbb#.",
                "..#bbbb#.#bbbb#.",
                "..#bbbs#.#bbbs#.",
                "..#bbbb#.#bbbb#.",
                "..#bbbbb##bbbbb#",
                "..#bbbbbb#bbbbbb",
                "..#cccccc#cccccc",
                "..########.#####",
                "................",
                "................");
        icon("hoodie", palette('a', 0x6A7079, 'b', 0x52575F, 'c', 0x3E4249, 'w', 0xEDEFF2, 'k', 0x26292E),
                "................",
                ".....######.....",
                "....#bbkkbb#....",
                "...#bbkkkkbb#...",
                ".##bbbwkkwbbb##.",
                "#aabbbwbbwbbbaa#",
                "#abbbbbbbbbbbba#",
                "#bbb#bbbbbb#bbb#",
                "#bbb#bccccb#bbb#",
                "#ccc#bcbbcb#ccc#",
                ".###.cccccc#.##.",
                "....#bbbbbb#....",
                "....#cccccc#....",
                "....########....",
                "................",
                "................");
        icon("leather_jacket", palette('a', 0x4A4548, 'b', 0x2A2628, 'c', 0x171516, 's', 0xB8BCC2),
                "................",
                "...###....###...",
                "..#aab#..#baa#..",
                ".#aaaab##baaaa#.",
                "#abbbaabsaabbba#",
                "#abbbbabsbabbba#",
                "#bbb#bbbsbbb#bbb",
                "#bbb#bbbsbbb#bbb",
                "#sss#bbbsbbb#sss",
                ".###.bbbsbbb#.##",
                "....#bbbsbbb#...",
                "....#cccscccc#..",
                "....##########..",
                "................",
                "................",
                "................");
        icon("flannel_shirt", palette('r', 0xB32B30, 'd', 0x6E1C1F, 'k', 0x2A1416, 'y', 0xE8C35A, 'w', 0xEDE6D6),
                "................",
                "...###....###...",
                "..#rrk#..#krr#..",
                ".#rkrrr##rrrkr#.",
                "#rkkdrrrwrrdkkr#",
                "#rrrdrrrrrrdrrr#",
                "#kkk#kkkwkk#kkk#",
                "#rrr#rrrrrr#rrr#",
                ".###.dddwdd#.##.",
                "....#rrrrrr#....",
                "....#kkkwkk#....",
                "....#rrrrrr#....",
                "....#dddddd#....",
                "....########....",
                "................",
                "................");
        icon("jeans", palette('a', 0x7E9CC6, 'b', 0x3A5A8C, 'c', 0x2A4368, 'l', 0x3E2A1C, 's', 0xC9CDD2, 'o', 0xC7893A),
                "................",
                "...##########...",
                "...#llllslll#...",
                "...#bbbbbbbb#...",
                "...#bbbbbbbb#...",
                "...#abbb#bbba#..",
                "...#abbo#obba#..",
                "...#aabb#bbaa#..",
                "...#abbb#bbba#..",
                "...#bbbo#obbb#..",
                "...#bbbb#bbbb#..",
                "...#bbbb#bbbb#..",
                "...#cccc#cccc#..",
                "...######.####..",
                "................",
                "................");
        icon("overalls", palette('a', 0x7AA3D4, 'b', 0x4E7DB4, 'c', 0x355C8A, 'y', 0xF0C232, 'k', 0x5A3A1E, 'g', 0xE0B84A),
                "................",
                "...##......##...",
                "...#b#....#b#...",
                "...#g######g#...",
                "...#bbbbbbbb#...",
                "...#bbyyyybb#...",
                "...#bbykkybb#...",
                "...#bbyyyybb#...",
                "...#bbbbbbbb#...",
                "...#abbb#bbba#..",
                "...#abbb#bbba#..",
                "...#bbbb#bbbb#..",
                "...#cccc#cccc#..",
                "...######.####..",
                "................",
                "................");
        icon("sneakers", palette('w', 0xEEEEEC, 'g', 0xC9C9C6, 'r', 0xD23A35, 'k', 0x2C2F36, 's', 0xD9D2C2),
                "................",
                "................",
                "................",
                "................",
                "...####.........",
                "..#wkkw#........",
                "..#wwkw######...",
                "..#wwwwwkkwww#..",
                "..#wrrwwwkwwww#.",
                "..#wwrrrrwwwwww#",
                "..#gggggggggggg#",
                "..#ssssssssssss#",
                "...############.",
                "................",
                "................",
                "................");
    }

    static void paintIcon(String id, File out) throws Exception {
        String[] rows = ICONS.get(id);
        Map<Character, Integer> colors = ICON_COLORS.get(id);
        BufferedImage icon = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            String row = y < rows.length ? rows[y] : "";
            for (int x = 0; x < 16 && x < row.length(); x++) {
                char ch = row.charAt(x);
                Integer c = colors.get(ch);
                icon.setRGB(x, y, ch == '.' || ch == ' ' || c == null ? 0 : c);
            }
        }
        ImageIO.write(icon, "png", out);
    }

    public static void main(String[] args) throws Exception {
        File assets = new File(args[0]);
        File garments = new File(assets, "textures/entity/garment");
        File items = new File(assets, "textures/item");
        File models = new File(assets, "models/item");
        garments.mkdirs();
        for (String id : GarmentShapes.all().keySet()) {
            if (!PAINTERS.containsKey(id)) {
                System.out.println("SIN PINTOR: " + id);
                continue;
            }
            paintGarment(id, new File(garments, id + ".png"));
            if (!KEEP_ICON.contains(id) && ICONS.containsKey(id)) {
                paintIcon(id, new File(items, id + ".png"));
                Files.writeString(new File(models, id + ".json").toPath(), """
                        {
                          "parent": "minecraft:item/generated",
                          "textures": {
                            "layer0": "comfystales:item/%s"
                          },
                          "display": {
                            "head": { "rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0, 0, 0] }
                          }
                        }
                        """.formatted(id));
            }
            System.out.println("ok " + id);
        }
    }
}
