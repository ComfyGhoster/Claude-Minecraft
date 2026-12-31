import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.imageio.ImageIO;

import com.comfyghoster.comfystales.GarmentShapes;
import com.comfyghoster.comfystales.GarmentShapes.Box;
import com.comfyghoster.comfystales.GarmentShapes.Part;

// Genera la ROPA DE LOS PERSONAJES DE SIEMPRE de Comfy's Tales: lo que llevan Steve, Alex y los siete personajes nuevos de Minecraft
// (Sunny, Ari, Zuri, Makena, Kai, Efe y Noor). No se copia nada de sus skins: cada prenda está pintada desde cero, con píxeles
// calculados aquí, inspirándose solo en los colores y la forma de su ropa, y con el mismo estilo que el resto de prendas del mod.
// Para cada prenda escribe (como herramientas/GenerarRopa.java, el de las otras prendas):
// - su textura 3D (textures/entity/garment/<id>.png, 64x64), con las MISMAS medidas que usa el mod (GarmentShapes): cada píxel de cada
//   cara se pinta sabiendo dónde está en 3D, así las costuras, botones y cinturones caen donde deben. Y su CAPA DE RELIEVE: lo que se
//   pinta ahí sale del modelo como cubitos (cuellos, puños remangados, hebillas, el lazo de Efe, el fajín de Kai...)
// - su icono (textures/item/<id>.png, 16x16, pintado a mano con letras) y el modelo del objeto (models/item/<id>.json)
// Uso (desde la carpeta comfys-tales):
//   javac -d build/ropa-skins src/main/java/com/comfyghoster/comfystales/GarmentShapes.java herramientas/GenerarRopaSkins.java
//   java -cp build/ropa-skins GenerarRopaSkins src/main/resources/assets/comfystales [carpeta-de-vista-previa]
// Con la carpeta de vista previa guarda además todo ampliado (sobre cuadros grises), para verlo
public class GenerarRopaSkins {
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

        // Posición respecto al centro de la caja (0 = el centro, negativo = a la derecha del personaje)
        double cx() {
            return x - (box.x() + box.w() / 2.0);
        }

        boolean body() {
            return box.part() == Part.BODY;
        }

        boolean arm() {
            return box.part() == Part.RIGHT_ARM || box.part() == Part.LEFT_ARM;
        }

        boolean leg() {
            return box.part() == Part.RIGHT_LEG || box.part() == Part.LEFT_LEG;
        }

        // ¿Es la cara de fuera de un brazo o una pierna (la que no da al cuerpo)?
        boolean outer() {
            return switch (box.part()) {
                case RIGHT_ARM, RIGHT_LEG -> face == Face.RIGHT;
                case LEFT_ARM, LEFT_LEG -> face == Face.LEFT;
                default -> false;
            };
        }
    }

    // Lo que pinta una prenda: el color de cada píxel de su dibujo (base) y de su capa de relieve (0 = nada, transparente)
    interface Painter {
        int base(P p);

        default int relief(P p) {
            return 0;
        }
    }

    private static final Map<String, Painter> PAINTERS = new LinkedHashMap<>();
    private static final Map<String, String[]> ICONS = new HashMap<>();
    private static final Map<String, Map<Character, Integer>> ICON_COLORS = new HashMap<>();
    private static File preview;

    // ================================================================ colores y telas

    static int rgb(int hex) {
        return 0xFF000000 | hex;
    }

    static int shade(int c, double f) {
        int r = (int) Math.max(0, Math.min(255, ((c >> 16) & 255) * f));
        int g = (int) Math.max(0, Math.min(255, ((c >> 8) & 255) * f));
        int b = (int) Math.max(0, Math.min(255, (c & 255) * f));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    static int mix(int a, int b, double t) {
        t = Math.max(0, Math.min(1, t));
        int r = (int) Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    // Ruido por píxel (0 a 1), siempre igual para cada posición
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

    // Punto (cuellos y puños de canalé): columnas claras y oscuras
    static int knit(int c, P p) {
        int col = (int) Math.floor(p.a + (p.side() ? 0 : p.x));
        double f = (Math.floorMod(col, 2) == 0) ? 1.05 : 0.9;
        return shade(c, f * (0.96 + 0.08 * n(p, 7)));
    }

    // Vaquero: sarga en diagonal bien marcada
    static int denim(int c, P p) {
        int k = (int) Math.floor(p.a + p.v + (p.side() ? 0 : p.x + p.z) + 100);
        double f = k % 3 == 0 ? 1.1 : k % 3 == 1 ? 0.97 : 0.92;
        return shade(c, f * (0.95 + 0.1 * n(p, 11)));
    }

    // Sarga fina (los pantalones caqui): diagonales suaves
    static int twill(int c, P p) {
        int k = (int) Math.floor(p.a - p.v + (p.side() ? 0 : p.x - p.z) + 100);
        double f = Math.floorMod(k, 3) == 0 ? 1.07 : 0.98;
        return shade(c, f * (0.96 + 0.07 * n(p, 17)));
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

    // Cuero liso (botas y zapatos grises): solo un poco de grano, sin las manchas del cuero viejo (en gris parecerían piedra)
    static int smoothLeather(int c, P p) {
        double big = n(Math.floor(p.x / 3), Math.floor(p.y / 3), Math.floor(p.z / 3), 23);
        return shade(c, (0.95 + 0.08 * big) * (0.97 + 0.05 * n(p, 9)));
    }

    // ---- Trozos que se repiten

    // Manga corta de "rows" filas (desde el hombro): más abajo no hay tela (se ve el brazo), y por debajo (la mano) tampoco
    static boolean bare(P p, int rows) {
        return p.face == Face.BOTTOM || (p.side() && p.j >= rows);
    }

    // La sombra de una manga: el hombro algo más claro y la fila "last" (la del borde) más oscura
    static int sleeveShade(int c, P p, int last) {
        if (p.face == Face.TOP || p.j == 0) {
            return shade(c, 1.04);
        }
        return p.j == last ? shade(c, 0.88) : c;
    }

    // El cuello redondo de una camiseta: la tira de arriba, delante y detrás
    static boolean crewNeck(P p) {
        return (p.face == Face.FRONT || p.face == Face.BACK) && p.j == 0 && Math.abs(p.cx()) < 2.6;
    }

    // El cuello de picos de una camisa (dos picos delante, en las dos primeras filas)
    static boolean collarPoints(P p) {
        return p.face == Face.FRONT && p.j <= 1 && Math.abs(p.cx()) > 0.9 && Math.abs(p.cx()) < 2.6 - p.j;
    }

    // Las costuras de los costados (una línea un poco más oscura)
    static boolean sideSeam(P p) {
        return (p.face == Face.LEFT || p.face == Face.RIGHT) && p.i == 2;
    }

    // La hebilla de un cinturón: delante, en el centro de las dos primeras filas de la cintura
    static boolean buckle(P p) {
        return p.face == Face.FRONT && p.j <= 1 && Math.abs(p.cx()) < 1.0;
    }

    // Un cinturón en las dos primeras filas de la cintura: el cuero (con el borde de arriba más claro) y la hebilla de metal
    static int belt(P p, int strap, int metal) {
        if (buckle(p)) {
            return p.j == 0 ? shade(metal, 1.08) : shade(metal, 0.9);
        }
        int c = leather(strap, p);
        return p.j == 0 ? shade(c, 1.12) : c;
    }

    // La bragueta: una costura vertical delante, justo a la izquierda del centro
    static boolean fly(P p) {
        return p.face == Face.FRONT && p.cx() > 0 && p.cx() < 1;
    }

    // Unas zapatillas (4 filas: el borde de arriba, los cordones, la puntera y la suela): la pala de un color, la suela gruesa en relieve
    static Painter sneaker(int upper, int upperTop, int sole, int lace, int toe, int accent) {
        return new Painter() {
            public int base(P p) {
                if (p.face == Face.TOP) {
                    return 0;
                }
                if (p.face == Face.BOTTOM || p.side() && p.fromBottom() == 0) {
                    return shade(sole, 0.96 + 0.06 * n(p, 2));
                }
                double grain = 0.95 + 0.08 * n(p, 5);
                if (p.face == Face.FRONT) {
                    // Los cordones (cruzados, en el centro) y la puntera
                    if (p.j <= 1) {
                        return (p.i == 1 || p.i == 2) && (p.i + p.j) % 2 == 0 ? lace : shade(p.j == 0 ? upperTop : upper, grain);
                    }
                    return shade(toe, grain);
                }
                // Una franja por los lados y el talón
                if ((p.face == Face.LEFT || p.face == Face.RIGHT) && p.j == 2 && p.i >= 1) {
                    return accent;
                }
                if (p.face == Face.BACK && p.j <= 1 && (p.i == 1 || p.i == 2)) {
                    return accent;
                }
                return shade(p.j == 0 ? upperTop : upper, grain);
            }

            public int relief(P p) {
                if (p.side() && p.fromBottom() == 0) {
                    return shade(sole, 0.97);
                }
                // La lengüeta, que asoma por arriba
                return p.face == Face.FRONT && p.j == 0 && (p.i == 1 || p.i == 2) ? shade(upperTop, 1.05) : 0;
            }
        };
    }

    // ================================================================ las prendas
    static {
        // ---------------- STEVE: camiseta turquesa, vaqueros añil y zapatos grises

        // Camiseta de Steve: turquesa lisa, cuello redondo de canalé (en relieve) y mangas cortas con su borde
        PAINTERS.put("steve_tshirt", new Painter() {
            int tee(P p) {
                return cloth(rgb(0x1FA3A9), p, 0.09);
            }

            public int base(P p) {
                if (p.arm()) {
                    return bare(p, 5) ? 0 : sleeveShade(tee(p), p, 4);
                }
                if (crewNeck(p)) {
                    return knit(rgb(0x157C81), p);
                }
                if (sideSeam(p)) {
                    return folds(shade(tee(p), 0.92), p);
                }
                return folds(tee(p), p);
            }

            public int relief(P p) {
                if (p.arm()) {
                    return p.side() && p.j == 4 ? shade(tee(p), 0.9) : 0;
                }
                return crewNeck(p) ? knit(rgb(0x178A8F), p) : 0;
            }
        });
        // Vaqueros de Steve: añil (azul tirando a morado), más gastados en muslos y rodillas, cinturilla baja con un botón de cobre y
        // los bolsillos de atrás en relieve
        PAINTERS.put("steve_jeans", new Painter() {
            int jean(P p) {
                int c = denim(rgb(0x433C9C), p);
                if (p.leg() && p.face == Face.FRONT && p.j >= 1 && p.j <= 7) {
                    c = mix(c, rgb(0x6B66C2), 0.12 + 0.08 * Math.sin(p.j * 0.8));
                }
                return c;
            }

            public int base(P p) {
                if (p.body()) {
                    if (p.face == Face.TOP) {
                        return 0;
                    }
                    if (p.side() && p.j == 0) {
                        return fly(p) ? rgb(0xB57A3C) : shade(jean(p), 0.84);
                    }
                    return fly(p) ? shade(jean(p), 0.84) : folds(jean(p), p);
                }
                if (p.face == Face.BOTTOM) {
                    return 0;
                }
                // La costura de fuera, más clara
                if (p.outer() && p.i == 2) {
                    return shade(jean(p), 1.14);
                }
                return folds(jean(p), p);
            }

            public int relief(P p) {
                if (p.body()) {
                    return 0;
                }
                // Los bolsillos de atrás (con las esquinas de abajo redondeadas)
                return p.face == Face.BACK && p.j <= 2 && !(p.j == 2 && (p.i == 0 || p.i == 3)) ? shade(jean(p), 0.92) : 0;
            }
        });
        // Zapatos de Steve: grises, bajos, con la puntera más clara, cordones y la suela oscura (en relieve)
        PAINTERS.put("steve_shoes", new Painter() {
            int upper(P p) {
                return smoothLeather(rgb(0x6E6F73), p);
            }

            public int base(P p) {
                if (p.face == Face.TOP) {
                    return 0;
                }
                if (p.face == Face.BOTTOM || p.side() && p.fromBottom() == 0) {
                    return shade(rgb(0x3D3D41), 0.95 + 0.1 * n(p, 2));
                }
                if (p.face == Face.FRONT) {
                    if (p.j == 0 && (p.i == 1 || p.i == 2)) {
                        return rgb(0xD0D0D2);
                    }
                    if (p.j == 1) {
                        return shade(upper(p), 1.15);
                    }
                }
                return p.j == 0 ? shade(upper(p), 0.88) : upper(p);
            }

            public int relief(P p) {
                return p.side() && p.fromBottom() == 0 ? shade(rgb(0x48484C), 0.95 + 0.1 * n(p, 3)) : 0;
            }
        });

        // ---------------- ALEX: camisa verde con el cuello claro, pantalones marrones con cinturón y botas altas grises

        // Camisa de Alex: verde claro, cuello de picos crema (en relieve), escote en pico con la camiseta crema de debajo y un cordón
        // cruzado; las mangas remangadas hasta el codo (la vuelta, más clara, en relieve)
        PAINTERS.put("alex_shirt", new Painter() {
            int green(P p) {
                return cloth(rgb(0x73AD47), p, 0.09);
            }

            int cream(P p) {
                return cloth(rgb(0xEEE3BF), p, 0.06);
            }

            int lining(P p) {
                return cloth(rgb(0x9BCB6C), p, 0.07);
            }

            public int base(P p) {
                if (p.arm()) {
                    if (bare(p, 8)) {
                        return 0;
                    }
                    if (p.side() && p.j >= 6) {
                        return shade(lining(p), p.j == 7 ? 0.9 : 1.0);
                    }
                    return sleeveShade(green(p), p, 5);
                }
                if (collarPoints(p)) {
                    return cream(p);
                }
                if (p.face == Face.FRONT && Math.abs(p.cx()) < 1.0) {
                    if (p.j <= 2) {
                        return (p.i + p.j) % 2 == 0 ? rgb(0x7A5232) : cream(p);
                    }
                    if (p.j == 3) {
                        return shade(green(p), 0.8);
                    }
                }
                if (p.face == Face.BACK && p.j == 0) {
                    return cream(p);
                }
                if (sideSeam(p)) {
                    return folds(shade(green(p), 0.92), p);
                }
                return folds(green(p), p);
            }

            public int relief(P p) {
                if (p.arm()) {
                    return p.side() && (p.j == 6 || p.j == 7) ? shade(lining(p), p.j == 7 ? 0.9 : 1.05) : 0;
                }
                if (collarPoints(p)) {
                    return shade(cream(p), 1.04);
                }
                return p.face == Face.BACK && p.j == 0 && Math.abs(p.cx()) < 3 ? cream(p) : 0;
            }
        });
        // Pantalones de Alex: lana marrón, cinturón de cuero oscuro con la hebilla de peltre (en relieve), costura y rodillas gastadas
        PAINTERS.put("alex_trousers", new Painter() {
            int wool(P p) {
                return cloth(rgb(0x6C4A2F), p, 0.1);
            }

            public int base(P p) {
                if (p.body()) {
                    if (p.face == Face.TOP) {
                        return 0;
                    }
                    if (p.side() && p.j <= 1) {
                        return belt(p, rgb(0x3A2616), rgb(0xCFC7AF));
                    }
                    return fly(p) ? shade(wool(p), 0.86) : folds(wool(p), p);
                }
                if (p.face == Face.BOTTOM) {
                    return 0;
                }
                int c = wool(p);
                if (p.outer() && p.i == 2) {
                    c = shade(c, 0.86);
                }
                if (p.face == Face.FRONT && p.j >= 4 && p.j <= 6) {
                    c = shade(c, 1.07);
                }
                return folds(c, p);
            }

            public int relief(P p) {
                return p.body() && buckle(p) ? (p.j == 0 ? rgb(0xE2DBC4) : rgb(0xBDB59C)) : 0;
            }
        });
        // Botas de Alex: grises, casi hasta la rodilla, con la vuelta de arriba (en relieve), cordones, puntera clara y suela oscura
        PAINTERS.put("alex_boots", new Painter() {
            int grey(P p) {
                return smoothLeather(rgb(0x76767B), p);
            }

            public int base(P p) {
                if (p.face == Face.TOP) {
                    return 0;
                }
                if (p.face == Face.BOTTOM || p.side() && p.fromBottom() == 0) {
                    return shade(rgb(0x37373B), 0.95 + 0.1 * n(p, 2));
                }
                if (p.side() && p.j <= 1) {
                    return shade(smoothLeather(rgb(0x9A9AA0), p), p.j == 0 ? 1.08 : 0.94);
                }
                // Los cordones: una línea clara en zigzag, de un lado a otro
                if (p.face == Face.FRONT && p.j >= 2 && p.j <= 5 && (p.i == 1 || p.i == 2) && (p.i + p.j) % 2 == 0) {
                    return rgb(0xBDBDC3);
                }
                if (p.face == Face.FRONT && p.fromBottom() == 1) {
                    return shade(grey(p), 1.12);
                }
                return folds(grey(p), p);
            }

            public int relief(P p) {
                if (p.side() && p.j <= 1) {
                    return shade(smoothLeather(rgb(0xA4A4AA), p), p.j == 0 ? 1.06 : 0.95);
                }
                return p.side() && p.fromBottom() == 0 ? rgb(0x404045) : 0;
            }
        });

        // ---------------- SUNNY: camiseta verde remangada, peto vaquero con un tirante suelto y zapatillas (las SNEAKERS de siempre)

        // Camiseta de Sunny: verde esmeralda, con las mangas remangadas (dos vueltas en relieve) y un solecito bordado en la manga izquierda
        PAINTERS.put("sunny_tshirt", new Painter() {
            int tee(P p) {
                return cloth(rgb(0x2E9A52), p, 0.09);
            }

            int roll(P p) {
                return cloth(rgb(0x4CB86E), p, 0.08);
            }

            public int base(P p) {
                if (p.arm()) {
                    if (bare(p, 5)) {
                        return 0;
                    }
                    if (p.side() && p.j >= 3) {
                        return shade(roll(p), p.j == 4 ? 0.9 : 1.0);
                    }
                    if (p.box.part() == Part.LEFT_ARM && p.outer() && p.j >= 1 && p.j <= 2 && p.i >= 1 && p.i <= 2) {
                        return (p.i + p.j) % 2 == 0 ? rgb(0xF8D85C) : rgb(0xEFB431);
                    }
                    return sleeveShade(tee(p), p, 2);
                }
                if (crewNeck(p)) {
                    return knit(rgb(0x217A3F), p);
                }
                if (sideSeam(p)) {
                    return folds(shade(tee(p), 0.92), p);
                }
                return folds(tee(p), p);
            }

            public int relief(P p) {
                if (p.arm()) {
                    return p.side() && (p.j == 3 || p.j == 4) ? shade(roll(p), p.j == 4 ? 0.88 : 1.04) : 0;
                }
                return crewNeck(p) ? knit(rgb(0x258646), p) : 0;
            }
        });
        // Peto de Sunny: vaquero azul, el peto con su bolsillo y UN tirante abrochado (el derecho, por encima del hombro y bajando por la
        // espalda). El otro está desabrochado: cuelga por detrás, de la cintura sobre la cadera izquierda, con la hebilla al final (en
        // relieve). Los bajos, remangados (la vuelta más clara, en relieve); el resto del torso es transparente (se ve la camiseta)
        PAINTERS.put("sunny_overalls", new Painter() {
            int jean(P p) {
                return denim(rgb(0x3C6CAD), p);
            }

            int strap(P p) {
                return denim(rgb(0x31598F), p);
            }

            int inside(P p) {
                return denim(rgb(0x86A9D6), p);
            }

            // El tirante abrochado (sobre el hombro derecho, en la x negativa)
            boolean strapAt(P p) {
                return switch (p.face) {
                    case FRONT -> p.j < 3 && Math.abs(p.x + 2.0) < 1.0;
                    case TOP -> Math.abs(p.x + 2.0) < 1.0;
                    case BACK -> p.j < 8 && Math.abs(p.x - (-2.0 + p.j * 0.28)) < 1.0;
                    default -> false;
                };
            }

            boolean bib(P p) {
                return p.face == Face.FRONT && p.j >= 3 && Math.abs(p.x) < 3.1;
            }

            // El tirante suelto: por detrás, desde la cintura, sobre la cadera izquierda (y sigue por la pierna izquierda)
            boolean loose(P p) {
                if (p.body()) {
                    return p.face == Face.BACK && p.j >= 8 && Math.abs(p.x - 2.0) < 1.0;
                }
                return p.box.part() == Part.LEFT_LEG && p.face == Face.BACK && p.j <= 4 && Math.abs(p.x - 0.1) < 1.0;
            }

            // Los dos botones de las esquinas del peto
            boolean button(P p) {
                return p.face == Face.FRONT && p.j == 3 && Math.abs(Math.abs(p.x) - 2.5) < 0.5;
            }

            public int base(P p) {
                if (p.body()) {
                    if (loose(p)) {
                        return shade(strap(p), 0.78);
                    }
                    boolean waist = p.side() && p.j >= 8;
                    if (!(waist || bib(p) || strapAt(p))) {
                        return 0;
                    }
                    if (button(p)) {
                        return rgb(0xD9AE3E);
                    }
                    // El bolsillo del peto, con su pespunte claro
                    if (p.face == Face.FRONT && p.j >= 4 && p.j <= 6 && Math.abs(p.x) < 1.6) {
                        return p.j == 4 || Math.abs(p.x) > 1.0 ? shade(jean(p), 1.2) : shade(jean(p), 0.95);
                    }
                    if (strapAt(p)) {
                        return strap(p);
                    }
                    return folds(jean(p), p);
                }
                // Las perneras
                if (loose(p)) {
                    return p.j == 4 ? rgb(0xB9BDC2) : shade(strap(p), 0.78);
                }
                if (p.face == Face.BOTTOM || (p.side() && p.j >= 9)) {
                    return 0;
                }
                if (p.side() && p.j >= 7) {
                    return shade(inside(p), p.j == 8 ? 0.9 : 1.0);
                }
                int c = jean(p);
                if (p.face == Face.FRONT && p.j >= 2 && p.j <= 5) {
                    c = mix(c, rgb(0x7E9DC8), 0.2);
                }
                // La costura de fuera, a puntadas doradas
                if (p.outer() && p.i == 2 && p.j % 2 == 0) {
                    return rgb(0xC98F3E);
                }
                return p.j == 6 ? shade(c, 0.88) : c;
            }

            public int relief(P p) {
                if (p.body()) {
                    if (button(p)) {
                        return rgb(0xE8C25A);
                    }
                    // El tirante suelto se separa de la tela (cuelga)
                    if (loose(p)) {
                        return shade(strap(p), 0.85);
                    }
                    return p.face == Face.FRONT && p.j == 4 && Math.abs(p.x) < 1.6 ? shade(jean(p), 0.92) : 0;
                }
                if (loose(p)) {
                    return p.j == 4 ? rgb(0xCDD1D6) : shade(strap(p), 0.85);
                }
                return p.side() && (p.j == 7 || p.j == 8) ? shade(inside(p), p.j == 8 ? 0.88 : 1.04) : 0;
            }
        });

        // ---------------- ARI: blusa amarilla (ámbar), vaqueros con cinturón marrón (los JEANS de siempre) y zapatillas negras

        // Blusa de Ari: amarillo ámbar, con el canesú más claro (y su pespunte), dos botoncitos, el ribete del cuello en relieve y las mangas
        // cortas con un volante (fruncido, en relieve)
        PAINTERS.put("ari_top", new Painter() {
            int top(P p) {
                return cloth(rgb(0xEDA42C), p, 0.08);
            }

            boolean ruffle(P p) {
                return Math.floorMod((int) Math.floor(p.a), 2) == 0;
            }

            public int base(P p) {
                if (p.arm()) {
                    if (bare(p, 4)) {
                        return 0;
                    }
                    if (p.side() && p.j == 3) {
                        return shade(top(p), ruffle(p) ? 1.08 : 0.84);
                    }
                    return sleeveShade(top(p), p, 2);
                }
                if (p.face == Face.FRONT || p.face == Face.BACK) {
                    if (p.j == 0 && Math.abs(p.cx()) < 2.6) {
                        return shade(top(p), 0.82);
                    }
                    if (p.j <= 2) {
                        if (p.face == Face.FRONT && fly(p) && p.j >= 1) {
                            return rgb(0xFFF2D6);
                        }
                        return shade(top(p), 1.09);
                    }
                    if (p.j == 3) {
                        return Math.floorMod(p.i, 2) == 0 ? shade(top(p), 0.8) : top(p);
                    }
                }
                if (sideSeam(p)) {
                    return folds(shade(top(p), 0.93), p);
                }
                return folds(top(p), p);
            }

            public int relief(P p) {
                if (p.arm()) {
                    return p.side() && p.j == 3 && ruffle(p) ? shade(top(p), 1.05) : 0;
                }
                return p.face == Face.FRONT && p.j == 0 && Math.abs(p.cx()) < 2.6 ? shade(top(p), 0.86) : 0;
            }
        });
        // Zapatillas negras (de Ari y de Noor): negras, con la suela, la franja de los lados y el talón blancos
        PAINTERS.put("black_sneakers", sneaker(rgb(0x29292E), rgb(0x45454C), rgb(0xEBE8E1), rgb(0xBFC0C6), rgb(0x34343A), rgb(0xEBE8E1)));

        // ---------------- ZURI: camiseta roja con el cuello y los puños blancos, pantalones caqui con cinturón marrón (y las botas de cuero)

        PAINTERS.put("zuri_tshirt", new Painter() {
            int tee(P p) {
                return cloth(rgb(0xC3372E), p, 0.09);
            }

            int trim(P p) {
                return knit(rgb(0xEEEBE3), p);
            }

            public int base(P p) {
                if (p.arm()) {
                    if (bare(p, 5)) {
                        return 0;
                    }
                    return p.side() && p.j == 4 ? trim(p) : sleeveShade(tee(p), p, 3);
                }
                if (crewNeck(p)) {
                    return trim(p);
                }
                if (sideSeam(p)) {
                    return folds(shade(tee(p), 0.92), p);
                }
                return folds(tee(p), p);
            }

            public int relief(P p) {
                if (p.arm()) {
                    return p.side() && p.j == 4 ? shade(trim(p), 0.96) : 0;
                }
                return crewNeck(p) ? trim(p) : 0;
            }
        });
        // Caquis de Zuri: sarga caqui con la raya planchada, bolsillos sesgados, cinturón marrón con hebilla plateada y trabillas (en
        // relieve) y los bolsillos de atrás
        PAINTERS.put("zuri_khakis", new Painter() {
            int khaki(P p) {
                return twill(rgb(0xB49C6B), p);
            }

            public int base(P p) {
                if (p.body()) {
                    if (p.face == Face.TOP) {
                        return 0;
                    }
                    if (p.side() && p.j <= 1) {
                        return belt(p, rgb(0x5B3A21), rgb(0xCDD1D6));
                    }
                    if (p.face == Face.FRONT) {
                        double ax = Math.abs(p.cx());
                        if (ax > 1.8 && Math.abs(ax - (1.2 + p.j * 0.55)) < 0.6) {
                            return shade(khaki(p), 0.78);
                        }
                        if (fly(p)) {
                            return shade(khaki(p), 0.88);
                        }
                    }
                    return folds(khaki(p), p);
                }
                if (p.face == Face.BOTTOM) {
                    return 0;
                }
                int c = khaki(p);
                if (p.face == Face.FRONT && p.i == 1) {
                    c = shade(c, 1.08);
                }
                if (p.outer() && p.i == 2) {
                    c = shade(c, 0.88);
                }
                return folds(c, p);
            }

            public int relief(P p) {
                if (p.body()) {
                    if (buckle(p)) {
                        return p.j == 0 ? rgb(0xE6E9EC) : rgb(0xB9BDC2);
                    }
                    // Las trabillas (solo delante y detrás: a los lados chocarían con los brazos)
                    boolean loop = (p.face == Face.FRONT || p.face == Face.BACK) && (p.i == 1 || p.i == 6);
                    return loop && p.j <= 1 ? khaki(p) : 0;
                }
                return p.face == Face.BACK && p.j <= 1 && p.i >= 1 && p.i <= 2 ? shade(khaki(p), p.j == 0 ? 0.86 : 0.97) : 0;
            }
        });

        // ---------------- MAKENA: camisa amarillo limón, pantalones rojo suave remangados y zapatillas marrones y blancas

        PAINTERS.put("makena_shirt", new Painter() {
            int shirt(P p) {
                return cloth(rgb(0xF2D64A), p, 0.08);
            }

            int light(P p) {
                return cloth(rgb(0xFAEB98), p, 0.06);
            }

            public int base(P p) {
                if (p.arm()) {
                    if (bare(p, 5)) {
                        return 0;
                    }
                    return p.side() && p.j == 4 ? shade(light(p), 0.95) : sleeveShade(shirt(p), p, 3);
                }
                if (collarPoints(p)) {
                    return light(p);
                }
                if (p.face == Face.FRONT) {
                    double cx = p.cx();
                    // El cuello abierto (se ve el cuello del personaje)
                    if (p.j == 0 && Math.abs(cx) < 1) {
                        return 0;
                    }
                    // La tapeta con los botones blancos
                    if (fly(p)) {
                        return p.j % 3 == 2 ? rgb(0xF7F4EA) : shade(shirt(p), 0.9);
                    }
                    // El bolsillo del pecho (a la izquierda)
                    if (p.j >= 3 && p.j <= 4 && cx > 1.0 && cx < 3.0) {
                        return shade(shirt(p), p.j == 3 ? 0.84 : 0.95);
                    }
                }
                if (p.face == Face.BACK && p.j == 2) {
                    return shade(shirt(p), 0.88);
                }
                if (sideSeam(p)) {
                    return folds(shade(shirt(p), 0.93), p);
                }
                return folds(shirt(p), p);
            }

            public int relief(P p) {
                if (p.arm()) {
                    return p.side() && p.j == 4 ? light(p) : 0;
                }
                if (collarPoints(p)) {
                    return shade(light(p), 1.03);
                }
                return p.face == Face.BACK && p.j == 0 && Math.abs(p.cx()) < 3 ? light(p) : 0;
            }
        });
        // Pantalones de Makena: rojo suave, cinturilla elástica fruncida con un cordón blanco (sus puntas cuelgan, en relieve) y los bajos
        // remangados por encima del tobillo (la vuelta, más clara por dentro, gruesa y en relieve)
        PAINTERS.put("makena_trousers", new Painter() {
            int red(P p) {
                return cloth(rgb(0xC85A51), p, 0.1);
            }

            int inside(P p) {
                return cloth(rgb(0xE28F85), p, 0.08);
            }

            // El nudo del cordón (en relieve) y sus dos puntas, que caen planas hacia los lados (como una "v" al revés)
            boolean knot(P p) {
                return p.face == Face.FRONT && p.j == 1 && Math.abs(p.cx()) < 1;
            }

            boolean cordEnd(P p) {
                return p.face == Face.FRONT && p.j == 2 && Math.abs(Math.abs(p.cx()) - 1.5) < 0.5;
            }

            public int base(P p) {
                if (p.body()) {
                    if (p.face == Face.TOP) {
                        return 0;
                    }
                    if (knot(p)) {
                        return rgb(0xF3EFE6);
                    }
                    if (cordEnd(p)) {
                        return rgb(0xE2DCCF);
                    }
                    if (p.side() && p.j <= 1) {
                        return knit(rgb(0xB04E46), p);
                    }
                    return folds(red(p), p);
                }
                if (p.face == Face.BOTTOM || (p.side() && p.j >= 8)) {
                    return 0;
                }
                if (p.side() && p.j >= 6) {
                    return shade(inside(p), p.j == 7 ? 0.9 : 1.0);
                }
                int c = red(p);
                if (p.outer() && p.i == 2) {
                    c = shade(c, 0.88);
                }
                return p.j == 5 ? shade(c, 0.86) : p.j == 0 ? shade(c, 1.04) : c;
            }

            public int relief(P p) {
                if (p.body()) {
                    return knot(p) ? rgb(0xF6F2EA) : 0;
                }
                return p.side() && (p.j == 6 || p.j == 7) ? shade(inside(p), p.j == 7 ? 0.88 : 1.04) : 0;
            }
        });
        PAINTERS.put("makena_sneakers", sneaker(rgb(0x7D5130), rgb(0x9C6C45), rgb(0xF1EDE4), rgb(0xF1EDE4), rgb(0xF1EDE4), rgb(0xF1EDE4)));

        // ---------------- KAI: túnica morada larga (puños lilas, capucha y fajín), pantalones morado oscuro y zapatillas moradas y blancas

        PAINTERS.put("kai_robe", new Painter() {
            int robe(P p) {
                return cloth(rgb(0x6A3EA4), p, 0.1);
            }

            int lavender(P p) {
                return cloth(rgb(0xBBA3E4), p, 0.07);
            }

            int sash(P p) {
                return cloth(rgb(0x3E2168), p, 0.08);
            }

            // El borde cruzado de la túnica: baja en diagonal desde el cuello (a la derecha del personaje) hasta el fajín (a la izquierda)
            double edge(P p) {
                return -1.6 + p.j * 0.62;
            }

            boolean collar(P p) {
                if (p.face != Face.FRONT) {
                    return false;
                }
                return (p.j <= 6 && Math.abs(p.x - edge(p)) < 0.6) || (p.j == 0 && Math.abs(p.cx()) < 2.6);
            }

            boolean sashRow(P p) {
                return p.j >= 7 && p.j <= 9;
            }

            // El nudo del fajín, delante a la izquierda
            boolean knot(P p) {
                return p.face == Face.FRONT && sashRow(p) && p.cx() > 1.0 && p.cx() < 3.0;
            }

            public int base(P p) {
                if (p.box.w() == 7) {
                    // La capucha caída sobre la espalda: por dentro oscura, con el borde lila
                    if (p.face == Face.FRONT) {
                        return rgb(0x2B1847);
                    }
                    if (p.face == Face.TOP) {
                        return p.j == 1 ? lavender(p) : robe(p);
                    }
                    return p.face == Face.BOTTOM ? shade(robe(p), 0.75) : folds(robe(p), p);
                }
                if (p.leg()) {
                    // El faldón: abierto por arriba y por abajo, con el ribete lila en el bajo
                    if (!p.side()) {
                        return 0;
                    }
                    return p.fromBottom() == 0 ? lavender(p) : folds(robe(p), p);
                }
                if (p.arm()) {
                    if (p.face == Face.BOTTOM) {
                        return 0;
                    }
                    if (p.side() && p.j >= 10) {
                        return shade(lavender(p), p.j == 11 ? 0.92 : 1.0);
                    }
                    return p.side() && p.j == 9 ? shade(robe(p), 0.88) : folds(robe(p), p);
                }
                // El torso
                if (p.side() && sashRow(p)) {
                    return knot(p) ? shade(sash(p), 1.35) : shade(sash(p), p.j == 8 ? 1.12 : 1.0);
                }
                if (collar(p)) {
                    return lavender(p);
                }
                // La sombra que hace el borde cruzado sobre la tela de debajo
                if (p.face == Face.FRONT && p.j <= 6 && p.x > edge(p) + 0.6 && p.x < edge(p) + 1.6) {
                    return shade(robe(p), 0.84);
                }
                if (p.face == Face.BACK && p.x > 0 && p.x < 1 && p.j > 3) {
                    return shade(robe(p), 0.88);
                }
                return folds(robe(p), p);
            }

            public int relief(P p) {
                if (p.box.w() == 7) {
                    if (p.face == Face.TOP && p.j == 1) {
                        return lavender(p);
                    }
                    return p.face == Face.BACK && n(p, 43) < 0.3 ? shade(robe(p), 1.05) : 0;
                }
                if (p.arm()) {
                    return p.side() && p.j >= 10 ? shade(lavender(p), p.j == 11 ? 0.9 : 1.04) : 0;
                }
                // El fajín ancho (solo delante y detrás: a los lados chocaría con los brazos) y el cuello cruzado
                if ((p.face == Face.FRONT || p.face == Face.BACK) && sashRow(p)) {
                    return knot(p) ? shade(sash(p), 1.45) : shade(sash(p), p.j == 8 ? 1.15 : 1.02);
                }
                return collar(p) ? shade(lavender(p), 1.04) : 0;
            }
        });
        // Pantalones morado oscuro (de Kai y de Efe): con la raya planchada y un cinturón negro con la hebilla de oro (en relieve; con la
        // túnica de Kai queda tapado por el fajín)
        PAINTERS.put("purple_trousers", new Painter() {
            int purple(P p) {
                return cloth(rgb(0x432A60), p, 0.1);
            }

            public int base(P p) {
                if (p.body()) {
                    if (p.face == Face.TOP) {
                        return 0;
                    }
                    if (p.side() && p.j <= 1) {
                        return belt(p, rgb(0x1E1825), rgb(0xE4B642));
                    }
                    return folds(purple(p), p);
                }
                if (p.face == Face.BOTTOM) {
                    return 0;
                }
                int c = purple(p);
                if (p.face == Face.FRONT && p.i == 1) {
                    c = shade(c, 1.12);
                }
                if (p.outer() && p.i == 2) {
                    c = shade(c, 0.86);
                }
                return folds(c, p);
            }

            public int relief(P p) {
                return p.body() && buckle(p) ? (p.j == 0 ? rgb(0xF6D374) : rgb(0xD9A631)) : 0;
            }
        });
        PAINTERS.put("kai_shoes", sneaker(rgb(0x7B4EB4), rgb(0x9C74D0), rgb(0xF1EEF6), rgb(0xF1EEF6), rgb(0xF1EEF6), rgb(0xF1EEF6)));

        // ---------------- EFE: blusa verde agua muy clara con un lazo morado, pulsera de oro y zapatos oscuros con ribete dorado (y los
        // pantalones morados de Kai)

        PAINTERS.put("efe_blouse", new Painter() {
            int mint(P p) {
                return cloth(rgb(0xC3E6D3), p, 0.07);
            }

            int bow(P p) {
                return cloth(rgb(0x4C2468), p, 0.06);
            }

            int gold(P p) {
                return shade(rgb(0xE6B53A), 0.92 + 0.16 * n(p, 61));
            }

            // El lazo del cuello: 1 = las lazadas, 2 = el nudo, 3 = las cintas que caen (y se meten en la blusa)
            int bowAt(P p) {
                if (p.face != Face.FRONT) {
                    return 0;
                }
                double ax = Math.abs(p.cx());
                if (p.j == 1) {
                    return ax < 1 ? 2 : ax < 2.6 ? 1 : 0;
                }
                if (p.j == 2) {
                    return ax < 1 ? 2 : ax < 2 ? 1 : 0;
                }
                if (p.j == 3 || p.j == 4) {
                    return ax < 1 ? 3 : 0;
                }
                return p.j == 5 && p.cx() < 0 && ax < 1 ? 3 : 0;
            }

            // La pulsera: en la muñeca izquierda
            boolean bracelet(P p) {
                return p.box.part() == Part.LEFT_ARM && p.side() && p.j == 9;
            }

            public int base(P p) {
                if (p.arm()) {
                    if (bracelet(p)) {
                        return gold(p);
                    }
                    if (bare(p, 5)) {
                        return 0;
                    }
                    // La manga abullonada, fruncida en el borde
                    return p.side() && p.j == 4 ? shade(mint(p), 0.85) : sleeveShade(mint(p), p, 3);
                }
                int b = bowAt(p);
                if (b == 1) {
                    return shade(bow(p), p.j == 1 ? 1.12 : 0.92);
                }
                if (b == 2) {
                    return shade(bow(p), 0.75);
                }
                if (b == 3) {
                    return bow(p);
                }
                if (crewNeck(p)) {
                    return shade(mint(p), 0.88);
                }
                if (sideSeam(p)) {
                    return folds(shade(mint(p), 0.93), p);
                }
                return folds(mint(p), p);
            }

            public int relief(P p) {
                if (p.arm()) {
                    // (la pulsera va pintada, sin relieve: con él parecería un aro enorme)
                    return p.side() && p.j == 4 ? shade(mint(p), 0.95) : 0;
                }
                int b = bowAt(p);
                if (b == 1) {
                    return shade(bow(p), p.j == 1 ? 1.18 : 0.95);
                }
                return b == 2 ? shade(bow(p), 0.8) : 0;
            }
        });
        // Zapatos de Efe: bajos, casi negros (con un toque morado), el ribete de oro arriba y un adorno dorado delante (en relieve)
        PAINTERS.put("efe_shoes", new Painter() {
            int upper(P p) {
                return leather(rgb(0x2E2338), p);
            }

            int gold(P p) {
                return shade(rgb(0xE3B23B), 0.92 + 0.16 * n(p, 62));
            }

            boolean ornament(P p) {
                return p.face == Face.FRONT && p.j == 1 && (p.i == 1 || p.i == 2);
            }

            public int base(P p) {
                if (p.face == Face.TOP) {
                    return 0;
                }
                if (p.face == Face.BOTTOM || p.side() && p.fromBottom() == 0) {
                    return shade(rgb(0x17121D), 0.95 + 0.1 * n(p, 2));
                }
                if (p.side() && p.j == 0) {
                    return gold(p);
                }
                return ornament(p) ? shade(gold(p), 1.08) : upper(p);
            }

            public int relief(P p) {
                if (ornament(p)) {
                    return shade(gold(p), 1.1);
                }
                return p.side() && p.fromBottom() == 0 ? rgb(0x1E1826) : 0;
            }
        });

        // ---------------- NOOR: chaqueta rojiza abierta sobre una camiseta negra, pantalones verde azulado y zapatillas negras

        PAINTERS.put("noor_jacket", new Painter() {
            int red(P p) {
                return cloth(rgb(0xAE4236), p, 0.1);
            }

            int rib(P p) {
                return knit(rgb(0x7E2C24), p);
            }

            int tee(P p) {
                return knit(rgb(0x252528), p);
            }

            // La chaqueta va abierta: en el centro de delante se ve la camiseta negra
            boolean open(P p) {
                return p.face == Face.FRONT && Math.abs(p.cx()) < 1.0;
            }

            boolean lapel(P p) {
                return p.face == Face.FRONT && p.j <= 2 && Math.abs(p.cx()) > 1.0 && Math.abs(p.cx()) < 2.6 - p.j * 0.5;
            }

            public int base(P p) {
                if (p.arm()) {
                    if (p.face == Face.BOTTOM) {
                        return 0;
                    }
                    return p.side() && p.j >= 10 ? rib(p) : folds(red(p), p);
                }
                if (open(p)) {
                    return p.j == 0 ? shade(tee(p), 1.35) : tee(p);
                }
                if (p.side() && p.j >= 10) {
                    return rib(p);
                }
                if (lapel(p)) {
                    return shade(red(p), 1.12);
                }
                if (p.face == Face.FRONT) {
                    double ax = Math.abs(p.cx());
                    // Los bordes de la cremallera abierta (los dientes de metal) y los bolsillos
                    if (ax < 2.0 && p.j >= 3) {
                        return p.j % 2 == 0 ? rgb(0xA9ADB3) : shade(red(p), 0.8);
                    }
                    if (p.j == 7 && ax > 2.0) {
                        return shade(red(p), 0.68);
                    }
                }
                if (p.face == Face.BACK && p.j == 3) {
                    return shade(red(p), 0.86);
                }
                return folds(red(p), p);
            }

            public int relief(P p) {
                if (p.arm()) {
                    // (los puños de canalé van ceñidos: sin relieve)
                    return 0;
                }
                if (lapel(p)) {
                    return shade(red(p), 1.2);
                }
                if (p.face == Face.BACK && p.j == 0 && Math.abs(p.cx()) < 3) {
                    return shade(red(p), 1.1);
                }
                // La cinturilla de canalé (solo delante y detrás)
                return (p.face == Face.FRONT || p.face == Face.BACK) && p.j >= 10 && !open(p) ? rib(p) : 0;
            }
        });
        // Pantalones de Noor: verde azulado, cinturilla con un botón plateado, raya planchada y los bolsillos de atrás (en relieve)
        PAINTERS.put("noor_trousers", new Painter() {
            int teal(P p) {
                return cloth(rgb(0x2A8682), p, 0.1);
            }

            public int base(P p) {
                if (p.body()) {
                    if (p.face == Face.TOP) {
                        return 0;
                    }
                    if (p.side() && p.j <= 1) {
                        if (fly(p) && p.j == 0) {
                            return rgb(0xC4C8CC);
                        }
                        return shade(teal(p), p.j == 0 ? 0.94 : 0.8);
                    }
                    return fly(p) ? shade(teal(p), 0.86) : folds(teal(p), p);
                }
                if (p.face == Face.BOTTOM) {
                    return 0;
                }
                int c = teal(p);
                if (p.face == Face.FRONT && p.i == 1) {
                    c = shade(c, 1.1);
                }
                if (p.outer() && p.i == 2) {
                    c = shade(c, 0.88);
                }
                return folds(c, p);
            }

            public int relief(P p) {
                // (el botón va pintado, sin relieve: si no, asomaría por la abertura de la chaqueta de Noor). Los bolsillos de atrás
                if (p.body()) {
                    return 0;
                }
                return p.face == Face.BACK && p.j >= 1 && p.j <= 2 && p.i >= 1 && p.i <= 2 ? shade(teal(p), 0.9) : 0;
            }
        });
    }

    // ================================================================ pintar

    private static BufferedImage img;

    static void put(int u, int v, int color) {
        if (u >= 0 && v >= 0 && u < 64 && v < 64) {
            img.setRGB(u, v, color);
        }
    }

    // Recorre las caras de una caja: para cada píxel, su posición 3D y dónde va en la textura (u0, v0 = el origen de la distribución,
    // la de siempre de Minecraft: arriba y abajo en la primera fila; derecha, delante, izquierda y detrás en la segunda)
    static void forEachPixel(Box b, int u0, int v0, java.util.function.BiConsumer<P, int[]> action) {
        double x0 = b.x();
        double x1 = b.x() + b.w();
        double y0 = b.y();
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
                action.accept(new P(b, Face.BOTTOM, x, y0 + h, z, x - x0, h, i, j, w, d), new int[] { u0 + d + w + i, v0 + j });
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

    static BufferedImage paintGarment(String id) {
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
        return img;
    }

    // ================================================================ iconos (16x16, pintados a mano: cada letra es un color de su paleta;
    // "#" es el contorno y "." es transparente)

    static void icon(String id, Map<Character, Integer> colors, String... rows) {
        for (int y = 0; y < rows.length; y++) {
            if (rows[y].length() != 16) {
                throw new IllegalStateException("El icono " + id + " tiene la fila " + y + " con " + rows[y].length() + " píxeles (deben ser 16)");
            }
        }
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

    // ---- Las formas de los iconos (cada prenda cambia los colores y algún detalle)

    // Camiseta de manga corta: a = luz, b = tela, c = sombra, k = cuello, h = borde de las mangas
    static final String[] TEE = {
            "................",
            "................",
            "....###..###....",
            "..##abb##bba##..",
            ".#aabbbkkbbbac#.",
            "#aabbbbbbbbbbcc#",
            "#abbbbbbbbbbbbc#",
            "#hhh#bbbbbb#hhh#",
            ".####bbbbbb####.",
            "....#abbbbc#....",
            "....#abbbbc#....",
            "....#abbbbc#....",
            "....#abbbbc#....",
            "....#cccccc#....",
            "....########....",
            "................" };

    // Pantalones: B = cinturón, X = hebilla
    static final String[] TROUSERS = {
            "................",
            "...##########...",
            "...#BBBXXBBB#...",
            "...#bbbbbbbb#...",
            "...#abbbbbbc#...",
            "...#abbb#bbbc#..",
            "...#abbb#bbbc#..",
            "...#abbb#bbbc#..",
            "...#abbb#bbbc#..",
            "...#abbb#bbbc#..",
            "...#abbb#bbbc#..",
            "...#abbb#bbbc#..",
            "...#cccc#cccc#..",
            "...#####.#####..",
            "................",
            "................" };

    // Zapatilla de lado (el talón a la izquierda): U/u = la pala, L = cordones, T = puntera, S/s = suela
    static final String[] SNEAKER = {
            "................",
            "................",
            "................",
            "................",
            "...####.........",
            "..#UuuU#........",
            "..#uuuuL#####...",
            "..#uuuuLLuuuu#..",
            "..#uuuuuLuuuTT#.",
            "..#uuuuuuuuTTTT#",
            "..#SSSSSSSSSSSS#",
            "..#ssssssssssss#",
            "...############.",
            "................",
            "................",
            "................" };

    // Zapato bajo de lado: K/k = el borde de arriba, u = la pala, L = cordones o adorno, T = puntera, S = suela
    static final String[] LOW_SHOE = {
            "................",
            "................",
            "................",
            "................",
            "................",
            "................",
            "...#####........",
            "..#KkkkK#####...",
            "..#uuuuuLLuuu#..",
            "..#uuuuuuuuuuu#.",
            "..#uuuuuuuuTTTT#",
            "..#SSSSSSSSSSSS#",
            "...############.",
            "................",
            "................",
            "................" };

    // Bota alta de lado: C/c = la vuelta, u = la caña, L = cordones, T = puntera, S = suela
    static final String[] TALL_BOOT = {
            "................",
            "....######......",
            "....#CCCC#......",
            "....#cccc#......",
            "....#uuuu#......",
            "....#uuLu#......",
            "....#uLuu#......",
            "....#uuLu#......",
            "....#uLuu#......",
            "....#uuuuu#####.",
            "....#uuuuuuuuTT#",
            "....#uuuuuuuTTT#",
            "....#SSSSSSSSSS#",
            ".....##########.",
            "................",
            "................" };

    // Cambia una fila de una forma (para los detalles de cada prenda)
    static String[] with(String[] shape, Object... rowsAndTexts) {
        String[] copy = shape.clone();
        for (int k = 0; k < rowsAndTexts.length; k += 2) {
            copy[(Integer) rowsAndTexts[k]] = (String) rowsAndTexts[k + 1];
        }
        return copy;
    }

    static {
        // -- Camisetas y camisas
        icon("steve_tshirt", palette('a', 0x3BC2C7, 'b', 0x1FA3A9, 'c', 0x157A7F, 'k', 0x10666A, 'h', 0x178C91), TEE);
        icon("sunny_tshirt", palette('a', 0x4CC072, 'b', 0x2E9A52, 'c', 0x1F713B, 'k', 0x1A6633, 'h', 0x5FC47F, 'y', 0xF4C63D),
                with(TEE, 6, "#aybbbbbbbbbbbc#"));
        icon("zuri_tshirt", palette('a', 0xE0564B, 'b', 0xC3372E, 'c', 0x8E2620, 'k', 0xF0EDE6, 'h', 0xF0EDE6), TEE);
        icon("ari_top", palette('a', 0xF6BE55, 'b', 0xEDA42C, 'c', 0xB57A1C, 'k', 0xC88A22, 'h', 0xF7C45E, 'd', 0xB57A1C, 'w', 0xFFF2D6),
                with(TEE, 5, "#aabbbbbwbbbbcc#", 6, "#abbbbbbwbbbbbc#", 7, "#hdh#bbbbbb#hdh#", 8, ".####dbdbdb####."));
        icon("makena_shirt", palette('a', 0xF8E57A, 'b', 0xF2D64A, 'c', 0xBFA52C, 'w', 0xFAEB98, 'o', 0xF7F4EA, 'p', 0xD4B83A, 'h', 0xFAEB98),
                "................",
                "................",
                "....###..###....",
                "..##abw##wba##..",
                ".#aabbww#wwbac#.",
                "#aabbbbbobbbbcc#",
                "#abbbbbbpbbbbbc#",
                "#hhh#bbbobb#hhh#",
                ".####bbbpbb####.",
                "....#abbobc#....",
                "....#abbpbc#....",
                "....#abbobc#....",
                "....#abbpbc#....",
                "....#cccccc#....",
                "....########....",
                "................");
        icon("alex_shirt", palette('a', 0x8CC45E, 'b', 0x73AD47, 'c', 0x55852F, 'w', 0xEEE3BF, 'u', 0xEEE3BF, 'l', 0x7A5232, 'r', 0xA8D27C),
                "................",
                "................",
                "....###..###....",
                "..##abw##wba##..",
                ".#aabwwulwwbac#.",
                "#aabbbbblubbbcc#",
                "#abbbbbbbbbbbbc#",
                "#abb#bbbbbb#bbc#",
                "#rrr#bbbbbb#rrr#",
                ".####bbbbbb####.",
                "....#abbbbc#....",
                "....#abbbbc#....",
                "....#abbbbc#....",
                "....#cccccc#....",
                "....########....",
                "................");
        icon("kai_robe", palette('a', 0x8A60C4, 'b', 0x6A3EA4, 'c', 0x4A2A7A, 'l', 0xBBA3E4, 's', 0x3E2168, 'k', 0x7A54B4),
                "................",
                "....###..###....",
                "..##abb##bba##..",
                ".#aablbbbbbbac#.",
                "#aabbblbbbbbbcc#",
                "#abbbbbblbbbbbc#",
                "#abb#bbbblb#bbc#",
                "#abb#ssssks#bbc#",
                "#lll#ssssss#lll#",
                ".####bbbbbb####.",
                "....#abbbbc#....",
                "...#abbbbbbc#...",
                "...#abbbbbbc#...",
                "...#llllllll#...",
                "...##########...",
                "................");
        icon("efe_blouse", palette('a', 0xDDF3E8, 'b', 0xC3E6D3, 'c', 0x8FBFA8, 'k', 0xA9D3BF, 'h', 0xA9D3BF, 'p', 0x5A2D7A, 'P', 0x3A1A52),
                with(TEE, 4, ".#aabbpPPpbbac#.", 5, "#aabbbbPPbbbbcc#", 6, "#abbbbbpbbbbbbc#"));
        icon("noor_jacket", palette('a', 0xCB5A4C, 'b', 0xAE4236, 'c', 0x7E2C24, 'l', 0xC75346, 't', 0x2C2C30, 'z', 0xA9ADB3, 'r', 0x7E2C24),
                "................",
                "....###..###....",
                "..##abb##bba##..",
                ".#aabblttlbbac#.",
                "#aabbblttlbbbcc#",
                "#abbbbzttzbbbbc#",
                "#abb#bzttzb#bbc#",
                "#abb#bzttzb#bbc#",
                "#rrr#bzttzb#rrr#",
                ".####bzttzb####.",
                "....#azttzc#....",
                "....#azttzc#....",
                "....#rrrrrr#....",
                "....########....",
                "................",
                "................");
        // -- Pantalones
        icon("steve_jeans", palette('a', 0x5C57B8, 'b', 0x433C9C, 'c', 0x2E2970, 'k', 0x352F82, 'o', 0xB57A3C),
                with(TROUSERS, 2, "...#kkkkokkk#..."));
        icon("alex_trousers", palette('a', 0x86603F, 'b', 0x6C4A2F, 'c', 0x4C331F, 'B', 0x3A2616, 'X', 0xCFC7AF), TROUSERS);
        icon("zuri_khakis", palette('a', 0xCAB485, 'b', 0xB49C6B, 'c', 0x88744C, 'B', 0x5B3A21, 'X', 0xCDD1D6), TROUSERS);
        icon("purple_trousers", palette('a', 0x5B3D80, 'b', 0x432A60, 'c', 0x2D1B42, 'B', 0x1E1825, 'X', 0xE4B642), TROUSERS);
        icon("noor_trousers", palette('a', 0x3AA39E, 'b', 0x2A8682, 'c', 0x1C5E5B, 'k', 0x237370, 'o', 0xC4C8CC),
                with(TROUSERS, 2, "...#kkkkokkk#..."));
        icon("makena_trousers", palette('a', 0xDE7A70, 'b', 0xC85A51, 'c', 0x96403A, 'k', 0xB04E46, 'w', 0xF3EFE6, 'r', 0xE8A097, 'R', 0xC57066),
                "................",
                "...##########...",
                "...#kkkwwkkk#...",
                "...#bbbbwbbb#...",
                "...#abbbbbbc#...",
                "...#abbb#bbbc#..",
                "...#abbb#bbbc#..",
                "...#abbb#bbbc#..",
                "...#abbb#bbbc#..",
                "...#rrrr#rrrr#..",
                "...#RRRR#RRRR#..",
                "...#####.#####..",
                "................",
                "................",
                "................",
                "................");
        icon("sunny_overalls", palette('a', 0x6A92C8, 'b', 0x3C6CAD, 'c', 0x2A4F82, 's', 0x31598F, 'g', 0xD9AE3E, 'p', 0x6E95CB, 'r', 0x86A9D6),
                "................",
                "....##..........",
                "....#s#.........",
                "....#g######....",
                "....#bbbbbbg#...",
                "....#bbppbbb#...",
                "....#bbppbbb#...",
                "...#bbbbbbbbb#..",
                "...#abbb#bbbbc#.",
                "...#abbb#bbbbc#.",
                "...#abbb#bbbbc#.",
                "...#rrrr#rrrrr#.",
                "...#####.######.",
                "................",
                "................",
                "................");
        // -- Calzado
        icon("steve_shoes", palette('K', 0x55555A, 'k', 0x47474C, 'u', 0x6E6F73, 'L', 0xD0D0D2, 'T', 0x8A8B90, 'S', 0x3D3D41), LOW_SHOE);
        icon("efe_shoes", palette('K', 0xE3B23B, 'k', 0xC99A2E, 'u', 0x2E2338, 'L', 0xF2CD62, 'T', 0x3E3149, 'S', 0x17121D), LOW_SHOE);
        icon("alex_boots", palette('C', 0xA4A4AA, 'c', 0x8A8A90, 'u', 0x76767B, 'L', 0x4B4B50, 'T', 0x8C8C92, 'S', 0x37373B), TALL_BOOT);
        icon("black_sneakers", palette('U', 0x45454C, 'u', 0x29292E, 'L', 0xBFC0C6, 'T', 0x34343A, 'S', 0xEBE8E1, 's', 0xC9C6BF), SNEAKER);
        icon("makena_sneakers", palette('U', 0x9C6C45, 'u', 0x7D5130, 'L', 0xF1EDE4, 'T', 0xF1EDE4, 'S', 0xF1EDE4, 's', 0xCFC9BD), SNEAKER);
        icon("kai_shoes", palette('U', 0x9C74D0, 'u', 0x7B4EB4, 'L', 0xF1EEF6, 'T', 0xF1EEF6, 'S', 0xF1EEF6, 's', 0xCAC4D6), SNEAKER);
    }

    static BufferedImage paintIcon(String id) {
        String[] rows = ICONS.get(id);
        Map<Character, Integer> colors = ICON_COLORS.get(id);
        BufferedImage icon = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                char ch = rows[y].charAt(x);
                Integer c = colors.get(ch);
                if (ch != '.' && c == null) {
                    throw new IllegalStateException("El icono " + id + " usa la letra '" + ch + "' sin color en su paleta");
                }
                icon.setRGB(x, y, ch == '.' ? 0 : c);
            }
        }
        return icon;
    }

    // ================================================================ guardar

    static void save(BufferedImage image, File file, int previewScale) throws Exception {
        file.getParentFile().mkdirs();
        ImageIO.write(image, "png", file);
        if (preview != null) {
            BufferedImage big = new BufferedImage(image.getWidth() * previewScale, image.getHeight() * previewScale, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < big.getHeight(); y++) {
                for (int x = 0; x < big.getWidth(); x++) {
                    int c = image.getRGB(x / previewScale, y / previewScale);
                    boolean check = ((x / previewScale) + (y / previewScale)) % 2 == 0;
                    big.setRGB(x, y, (c >>> 24) == 0 ? (check ? 0xFF303036 : 0xFF3A3A42) : c);
                }
            }
            ImageIO.write(big, "png", new File(preview, file.getParentFile().getName() + "-" + file.getName()));
        }
    }

    public static void main(String[] args) throws Exception {
        File assets = new File(args[0]);
        if (args.length > 1) {
            preview = new File(args[1]);
            preview.mkdirs();
        }
        File garments = new File(assets, "textures/entity/garment");
        File items = new File(assets, "textures/item");
        File models = new File(assets, "models/item");
        for (String id : PAINTERS.keySet()) {
            if (GarmentShapes.of(id) == null) {
                throw new IllegalStateException("La prenda " + id + " no tiene forma en GarmentShapes");
            }
            if (!ICONS.containsKey(id)) {
                throw new IllegalStateException("La prenda " + id + " no tiene icono");
            }
            save(paintGarment(id), new File(garments, id + ".png"), 8);
            save(paintIcon(id), new File(items, id + ".png"), 16);
            // El modelo del objeto (en la cabeza no se dibuja: eso lo hace el modelo 3D de la prenda)
            models.mkdirs();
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
            System.out.println("ok " + id);
        }
        System.out.println("Ropa de los personajes de siempre generada: " + PAINTERS.size() + " prendas");
    }
}
