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
public class GenerarRopaCamino {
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

    // ================================================================ las prendas (ropa de camino y camisas de manga corta)

    // ¿Es esta la caja con su dibujo en (u, v)? (para distinguir las cajas de una misma pieza: copa, ala, visera...)
    static boolean at(P p, int u, int v) {
        return p.box.u() == u && p.box.v() == v;
    }

    // Una franja de "rows" filas de la cara que mira hacia delante (la parte de debajo de la rodilla del faldón, etc.)
    static boolean front(P p) {
        return p.face == Face.FRONT;
    }

    // Remiendo: un cuadrito de otra tela en un sitio fijo de la pieza (sx, sy en coordenadas de la pieza)
    static boolean patch(P p, double sx, double sy, double size) {
        return p.side() && Math.abs(p.x - sx) < size && Math.abs(p.y - sy) < size;
    }

    // Puntadas: el borde del remiendo, a pixeles alternos
    static boolean stitch(P p, double sx, double sy, double size) {
        double dx = Math.abs(p.x - sx);
        double dy = Math.abs(p.y - sy);
        return p.side() && ((Math.abs(dx - size) < 0.55 && dy <= size) || (Math.abs(dy - size) < 0.55 && dx <= size)) && (p.i + p.j) % 2 == 0;
    }

    // ---- Un ABRIGO con sus faldones. long = lleva tramo bajo la rodilla; belt = cinturón; buttons = columna de botones (1 = una, 2 = cruzado);
    // collar = color de solapas y cuello; cuff = puños; trim = ribete del borde; metal = botones y hebilla; gloves = guantes (0 = no)
    static Painter coat(int cloth, int collar, int cuff, int trim, int strap, int metal, int buttons, boolean belt, int gloves, double grain,
            boolean wool) {
        return new Painter() {
            int c(P p) {
                return wool ? knit(cloth, p) : cloth(cloth, p, grain);
            }

            boolean lapel(P p) {
                return front(p) && p.j <= 3 && Math.abs(p.cx()) > 0.5 && Math.abs(p.cx()) < 2.4 - p.j * 0.35;
            }

            boolean opening(P p) {
                return front(p) && Math.abs(p.cx()) < 0.5;
            }

            boolean button(P p) {
                if (!front(p) || buttons == 0 || p.j < 2 || p.j > 10 || (p.j % 2) != 0) {
                    return false;
                }
                return buttons == 1 ? p.cx() > 0.5 && p.cx() < 1.5 : Math.abs(Math.abs(p.cx()) - 1.8) < 0.55;
            }

            boolean beltRow(P p) {
                return belt && p.side() && (p.j == 7 || p.j == 8);
            }

            public int base(P p) {
                if (p.body()) {
                    if (p.face == Face.BOTTOM) {
                        return 0;
                    }
                    if (p.face == Face.TOP) {
                        return shade(c(p), 1.06);
                    }
                    if (beltRow(p)) {
                        return front(p) && Math.abs(p.cx()) < 1.0 ? (p.j == 7 ? shade(metal, 1.08) : shade(metal, 0.86))
                                : (p.j == 7 ? shade(leather(strap, p), 1.1) : leather(strap, p));
                    }
                    if (lapel(p)) {
                        return shade(cloth(collar, p, 0.06), p.j == 0 ? 1.1 : 1.0);
                    }
                    if (opening(p)) {
                        return shade(c(p), 0.72);
                    }
                    if (button(p)) {
                        return metal;
                    }
                    // Bolsillos con su solapa (abajo, delante)
                    if (front(p) && p.j == 9 && Math.abs(p.cx()) > 1.2 && Math.abs(p.cx()) < 3.4) {
                        return shade(c(p), 0.8);
                    }
                    if (sideSeam(p)) {
                        return folds(shade(c(p), 0.9), p);
                    }
                    return folds(c(p), p);
                }
                if (p.arm()) {
                    if (p.face == Face.BOTTOM) {
                        return 0;
                    }
                    // Guantes en la mano (las dos últimas filas)
                    if (gloves != 0 && p.side() && p.j >= 10) {
                        return leather(gloves, p);
                    }
                    if (p.side() && p.j >= 9) {
                        return shade(cloth(cuff, p, 0.07), p.j == 9 ? 1.08 : 0.95);
                    }
                    if (p.face == Face.TOP) {
                        return shade(c(p), 1.06);
                    }
                    // Un pliegue en el codo
                    if (p.side() && p.j == 6 && n(p, 41) > 0.45) {
                        return shade(c(p), 0.85);
                    }
                    return folds(c(p), p);
                }
                // Faldones (sobre los muslos y, si es largo, bajo la rodilla): abiertos por delante en el lado de dentro
                if (p.face == Face.TOP || p.face == Face.BOTTOM) {
                    return p.face == Face.TOP ? 0 : shade(c(p), 0.7);
                }
                boolean right = p.box.part() == Part.RIGHT_LEG;
                boolean inner = right ? p.face == Face.LEFT : p.face == Face.RIGHT;
                if (inner && front(p) == false && p.face != Face.BACK) {
                    return shade(c(p), 0.78);
                }
                if (front(p) && (right ? p.i == 3 : p.i == 0)) {
                    return shade(c(p), 0.74);
                }
                // El dobladillo (la última fila de la caja más baja)
                boolean hem = p.fromBottom() == 0 && (p.box.y() >= 6 || p.box.h() <= 3 || !hasLower());
                if (hem) {
                    return shade(cloth(trim, p, 0.06), 0.9);
                }
                return folds(c(p), p);
            }

            boolean hasLower() {
                return true;
            }

            public int relief(P p) {
                if (p.body()) {
                    // El cuello alto por detrás y los lados, las solapas, los botones y la hebilla
                    if (p.j == 0 && (p.face == Face.BACK || p.face == Face.LEFT || p.face == Face.RIGHT)) {
                        return shade(cloth(collar, p, 0.06), 1.05);
                    }
                    if (lapel(p) && p.j <= 2 && Math.abs(p.cx()) > 1.2) {
                        return shade(cloth(collar, p, 0.06), 1.1);
                    }
                    if (button(p)) {
                        return shade(metal, 1.1);
                    }
                    if (beltRow(p) && front(p) && Math.abs(p.cx()) < 1.0 && p.j == 7) {
                        return shade(metal, 1.15);
                    }
                    return 0;
                }
                if (p.arm()) {
                    return p.side() && p.j == 9 && gloves == 0 ? shade(cloth(cuff, p, 0.07), 1.05) : 0;
                }
                return 0;
            }
        };
    }

    // ---- Una CAMISA de manga corta (las mangas acaban a la fila "sleeve", por encima del codo: más abajo, transparente)
    interface Fabric {
        int at(P p);
    }

    static Painter shortShirt(Fabric fabric, int sleeve, int collar, int buttonColor, int beltStrap, int metal, boolean lacing, boolean rolled) {
        return new Painter() {
            public int base(P p) {
                if (p.arm()) {
                    if (bare(p, sleeve)) {
                        return 0;
                    }
                    if (rolled && p.side() && p.j == sleeve - 1) {
                        return shade(fabric.at(p), 1.12);
                    }
                    return sleeveShade(fabric.at(p), p, sleeve - 1);
                }
                if (p.leg()) {
                    // El faldón de la túnica corta
                    if (p.face == Face.TOP) {
                        return 0;
                    }
                    if (p.face == Face.BOTTOM) {
                        return shade(fabric.at(p), 0.7);
                    }
                    return p.fromBottom() == 0 ? shade(fabric.at(p), 0.82) : folds(fabric.at(p), p);
                }
                if (p.face == Face.BOTTOM) {
                    return 0;
                }
                if (beltStrap != 0 && p.side() && (p.j == 8 || p.j == 9)) {
                    return buckle(p) && p.j == 8 ? metal : (front(p) && Math.abs(p.cx()) < 1.0 ? shade(metal, 0.85) : leather(beltStrap, p));
                }
                if (collar != 0 && (collarPoints(p) || crewNeck(p))) {
                    return collar;
                }
                if (lacing && front(p) && p.j >= 1 && p.j <= 4 && Math.abs(p.cx()) < 0.8) {
                    return (p.j % 2 == 0) ? rgb(0x6B4A2B) : shade(fabric.at(p), 0.8);
                }
                if (buttonColor != 0 && front(p) && p.cx() > 0 && p.cx() < 1 && p.j >= 2 && p.j <= 10) {
                    return p.j % 2 == 0 ? buttonColor : shade(fabric.at(p), 0.9);
                }
                if (sideSeam(p)) {
                    return folds(shade(fabric.at(p), 0.92), p);
                }
                return folds(fabric.at(p), p);
            }

            public int relief(P p) {
                if (p.arm()) {
                    return p.side() && p.j == sleeve - 1 ? shade(fabric.at(p), rolled ? 1.15 : 0.92) : 0;
                }
                if (collar != 0 && collarPoints(p)) {
                    return shade(collar, 1.08);
                }
                if (lacing && front(p) && p.j == 1 && Math.abs(p.cx()) < 0.8) {
                    return rgb(0x7A5634);
                }
                if (beltStrap != 0 && buckle(p) && p.j == 8) {
                    return shade(metal, 1.15);
                }
                return 0;
            }
        };
    }

    // ---- Un SOMBRERO: "crown" = el color de la copa/tela, "band" = la cinta (0 = sin cinta). Lo que distingue cada caja lo deciden
    // las funciones de cada prenda
    static int hatCloth(int c, P p, boolean felt) {
        return felt ? shade(c, 0.93 + 0.12 * n(p, 61)) : knit(c, p);
    }

    // Formas de los iconos: a = luz, b = tela, c = sombra, d = detalle, k = acento, # = contorno
    static final String[] CAP = {
            "................",
            "................",
            "................",
            ".........k......",
            "........kk......",
            ".....####k###...",
            "...##aaaabbbb#..",
            "..#aaabbbbbbbc#.",
            "..#abbbbbbbbbc#.",
            "..#dddddddddddd#",
            "..#bbbbbbbbbbcc#",
            ".#bbbbbbbbbbbc#.",
            "#cccccccc######.",
            ".########.......",
            "................",
            "................" };
    static final String[] WIDE_HAT = {
            "................",
            "................",
            "................",
            "................",
            ".....######.....",
            "....#aabbbb#....",
            "....#abbbbc#....",
            "....#bbbbbc#....",
            "....#dddddd#....",
            ".###bbbbbbbc###.",
            "#aaabbbbbbbbbcc#",
            ".##cccccccccc##.",
            "...##########...",
            "................",
            "................",
            "................" };
    static final String[] HOOD = {
            "................",
            ".....######.....",
            "....#aabbbb#....",
            "...#abbbbbbc#...",
            "..#abb####bbc#..",
            "..#ab#....#bc#..",
            "..#ab#....#bc#..",
            "..#ab#....#bc#..",
            "..#abb#..#bbc#..",
            "..#abbb##bbbc#..",
            ".#aabbbbbbbbcc#.",
            ".#abbbbbbbbbbc#.",
            ".#bbbbbbbbbbbc#.",
            "..############..",
            "................",
            "................" };
    static final String[] BEANIE = {
            "................",
            "................",
            "................",
            "......####......",
            "....##abbb##....",
            "...#aabbbbbc#...",
            "..#abbbbbbbbc#..",
            "..#abbbbbbbbc#..",
            "..#bbbbbbbbbc#..",
            "..#dddddddddd#..",
            "..#dcdcdcdcdc#..",
            "..############..",
            "................",
            "................",
            "................",
            "................" };
    static final String[] COAT = {
            "................",
            "....###..###....",
            "...#ddb##bdd#...",
            "..#abbdbbdbbc#..",
            ".#aabbbkbbbbcc#.",
            "#aabbbbbbbbbbcc#",
            "#abbbbbkbbbbbbc#",
            "#abb#bbbbbb#bbc#",
            "#abb#dddkdd#bbc#",
            "#ddd#bbbbbb#ddd#",
            ".###abbbkbbbc##.",
            "....abbbbbbbc...",
            "...#abbbbbbbbc#.",
            "...#abbb#bbbbc#.",
            "...#ccc#.#cccc#.",
            "...####...####.." };
    static final String[] PONCHO = {
            "................",
            "................",
            "......####......",
            ".....#c..c#.....",
            "...##aaaaaa##...",
            "..#bbbbbbbbbbb#.",
            ".#cccccccccccccc",
            "#aaaaaaaaaaaaaa#",
            "#bbbbbbbbbbbbbb#",
            "#cccccccccccccc#",
            ".#aaaaaaaaaaaa#.",
            "..#bbbbbbbbbb#..",
            "...a.a.a.a.a.a..",
            "................",
            "................",
            "................" };
    static final String[] SHIRT = {
            "................",
            "................",
            "....###..###....",
            "..##abd##dba##..",
            ".#aabbbkkbbbac#.",
            "#aabbbbkbbbbbcc#",
            "#abbbbbkbbbbbbc#",
            "#ccc#bbkbbbb#cc#",
            ".###.#bkbbbb###.",
            ".....#bbbbbc#...",
            ".....#bbbbbc#...",
            ".....#bbbbbc#...",
            ".....#bbbbbc#...",
            ".....########...",
            "................",
            "................" };
    static final String[] STRIPED = {
            "................",
            "................",
            "....###..###....",
            "..##aab##baa##..",
            ".#bbbbbbbbbbbb#.",
            "#aaaaaaaaaaaaaa#",
            "#bbbbbbbbbbbbbb#",
            "#aaa#aaaaaa#aaa#",
            ".###.#bbbbbb###.",
            ".....#aaaaaa#...",
            ".....#bbbbbb#...",
            ".....#aaaaaa#...",
            ".....#bbbbbb#...",
            ".....########...",
            "................",
            "................" };
    static final String[] TROUSERS = {
            "................",
            "................",
            "....########....",
            "....#dddkdd#....",
            "....#abbbbc#....",
            "....#abb#bc#....",
            "....#abb#bc#....",
            "....#abd#bc#....",
            "....#add#bc#....",
            "....#abb#kc#....",
            "....#abb#bc#....",
            "....#abb#bc#....",
            "....#cc##cc#....",
            "....###..###....",
            "................",
            "................" };
    static final String[] BOOTS = {
            "................",
            "................",
            "................",
            "...####..####...",
            "...#aa#..#aa#...",
            "...#ab#..#ab#...",
            "...#db#..#db#...",
            "...#bd#..#bd#...",
            "...#ab#..#ab#...",
            "..#abb#.#abb#...",
            ".#abbb#.#abbb#..",
            ".#aabbc##aabbc#.",
            ".#kkkkk##kkkkk#.",
            "..#####..#####..",
            "................",
            "................" };

    static {
        // ======== VAGABUNDO DEL CAMINO: gorra plana con pluma roja, gabardina verde oscura larga con cinturón, pantalón remendado y botas
        PAINTERS.put("tramp_cap", new Painter() {
            public int base(P p) {
                int cap = rgb(0x2E3328);
                if (at(p, 40, 0)) {
                    // La pluma: roja, con el cañón más claro en el centro
                    int red = rgb(0xB8302B);
                    return p.side() && (p.face == Face.FRONT || p.face == Face.BACK) && p.i == 0 ? shade(red, 1.25) : shade(red, 0.9 + 0.2 * n(p, 4));
                }
                if (at(p, 0, 28)) {
                    return shade(hatCloth(cap, p, true), p.face == Face.BOTTOM ? 0.7 : 0.95);
                }
                if (at(p, 0, 16)) {
                    // La copa blanda: cuadrícula de tweed muy suave y una costura central
                    int c = hatCloth(cap, p, true);
                    if (p.face == Face.TOP && Math.abs(p.x) < 0.6) {
                        return shade(c, 0.8);
                    }
                    return ((int) Math.floor(p.x + 9) + (int) Math.floor(p.z + 9)) % 3 == 0 ? shade(c, 1.07) : c;
                }
                // La banda ajustada a la cabeza, con una cinta marrón
                if (p.face == Face.TOP || p.face == Face.BOTTOM) {
                    return 0;
                }
                return p.j == 1 ? shade(rgb(0x5A3B24), 0.95 + 0.1 * n(p, 2)) : hatCloth(cap, p, true);
            }
        });
        PAINTERS.put("wayfarer_coat", coat(rgb(0x2F3F2C), rgb(0x3E5236), rgb(0x283522), rgb(0x22301E), rgb(0x6A4527), rgb(0xA8894E), 1, true,
                0, 0.12, false));
        PAINTERS.put("patched_trousers", new Painter() {
            int c(P p) {
                return twill(rgb(0x3F3A35), p);
            }

            public int base(P p) {
                if (p.body()) {
                    if (p.face == Face.TOP) {
                        return 0;
                    }
                    if (p.side() && p.j <= 1) {
                        return belt(p, rgb(0x4E3420), rgb(0x8E8A80));
                    }
                    return fly(p) ? shade(c(p), 0.82) : folds(c(p), p);
                }
                if (p.face == Face.BOTTOM) {
                    return 0;
                }
                // Remiendos: uno en la rodilla derecha y otro en el muslo izquierdo, de telas distintas, con sus puntadas
                boolean right = p.box.part() == Part.RIGHT_LEG;
                double sx = 0.0;
                double sy = right ? 6.5 : 3.0;
                if (stitch(p, sx, sy, 1.6)) {
                    return rgb(0xC9B98F);
                }
                if (patch(p, sx, sy, 1.6) && (p.face == Face.FRONT)) {
                    return right ? cloth(rgb(0x6B5533), p, 0.1) : cloth(rgb(0x4A5A4C), p, 0.1);
                }
                // Bajos deshilachados
                if (p.fromBottom() == 0) {
                    return n(p, 13) > 0.5 ? shade(c(p), 0.75) : shade(c(p), 0.9);
                }
                return folds(c(p), p);
            }

            // (sin relieve: los remiendos y la hebilla asomaban a través de los abrigos largos)
        });
        PAINTERS.put("worn_boots", new Painter() {
            public int base(P p) {
                int c = leather(rgb(0x4B3422), p);
                if (p.face == Face.TOP) {
                    return 0;
                }
                if (p.face == Face.BOTTOM || p.side() && p.fromBottom() == 0) {
                    return shade(rgb(0x2A1F18), 0.95 + 0.1 * n(p, 2));
                }
                // Rozaduras claras en la puntera y la vuelta de arriba
                if (front(p) && p.fromBottom() == 1 && n(p, 31) > 0.45) {
                    return shade(c, 1.3);
                }
                if (p.j == 0) {
                    return shade(c, 1.15);
                }
                // Los cordones
                if (front(p) && (p.i == 1 || p.i == 2) && p.j >= 1 && p.j <= 4 && (p.i + p.j) % 2 == 0) {
                    return rgb(0x8C7A5A);
                }
                return c;
            }

            public int relief(P p) {
                if (p.side() && p.j == 0) {
                    return shade(leather(rgb(0x5A4029), p), 1.1);
                }
                return p.side() && p.fromBottom() == 0 ? rgb(0x241A14) : 0;
            }
        });

        // ======== CAZADOR DE PÁRAMOS: sombrero de ala ancha y poncho ocre a franjas con flecos
        PAINTERS.put("moor_hat", new Painter() {
            public int base(P p) {
                int felt = rgb(0x5B4632);
                if (at(p, 0, 16)) {
                    if (p.face == Face.TOP && Math.abs(p.x) < 4.6 && Math.abs(p.z) < 4.6) {
                        return 0;
                    }
                    return shade(hatCloth(felt, p, true), p.face == Face.BOTTOM ? 0.72 : 1.0);
                }
                if (p.face == Face.BOTTOM) {
                    return 0;
                }
                if (p.face == Face.TOP) {
                    // La copa hundida por el centro
                    return Math.abs(p.x) < 1.2 ? shade(hatCloth(felt, p, true), 0.8) : hatCloth(felt, p, true);
                }
                return p.fromBottom() == 0 ? shade(rgb(0x2B211A), 1.0 + 0.1 * n(p, 9)) : hatCloth(felt, p, true);
            }
        });
        PAINTERS.put("moor_poncho", new Painter() {
            int stripes(P p) {
                // Franjas horizontales: ocre, granate y crema
                int band = (int) Math.floor((p.y + 20) / 2.0) % 4;
                int c = switch (band) {
                    case 0 -> rgb(0xB0823E);
                    case 1 -> rgb(0x8A3A2E);
                    case 2 -> rgb(0xB0823E);
                    default -> rgb(0xD8C49A);
                };
                return knit(c, p);
            }

            public int base(P p) {
                if (p.arm()) {
                    return bare(p, 5) ? 0 : sleeveShade(stripes(p), p, 4);
                }
                if (p.leg()) {
                    if (p.face == Face.TOP) {
                        return 0;
                    }
                    // Flecos: píxeles alternos en la última fila
                    if (p.fromBottom() == 0) {
                        return (p.i % 2 == 0) ? rgb(0xD8C49A) : 0;
                    }
                    return p.face == Face.BOTTOM ? 0 : stripes(p);
                }
                if (p.face == Face.BOTTOM) {
                    return 0;
                }
                // La abertura del cuello
                if (front(p) && p.j <= 1 && Math.abs(p.cx()) < 1.0) {
                    return shade(stripes(p), 0.6);
                }
                return folds(stripes(p), p);
            }

            public int relief(P p) {
                if (p.body()) {
                    return p.j == 0 && (front(p) && Math.abs(p.cx()) >= 1.0 && Math.abs(p.cx()) < 2.5) ? rgb(0x6E2E25) : 0;
                }
                if (p.arm()) {
                    return p.side() && p.j == 4 && p.i % 2 == 0 ? rgb(0xD8C49A) : 0;
                }
                return 0;
            }
        });

        // ======== FAROLERO: bombín y abrigo corto gris marengo con botones dorados y guantes negros
        PAINTERS.put("bowler_hat", new Painter() {
            public int base(P p) {
                int black = rgb(0x1E1D22);
                if (at(p, 0, 16)) {
                    if (p.face == Face.TOP && Math.abs(p.x) < 4.4 && Math.abs(p.z) < 4.4) {
                        return 0;
                    }
                    return shade(black, p.face == Face.BOTTOM ? 0.8 : 1.15);
                }
                if (p.face == Face.BOTTOM) {
                    return 0;
                }
                // Brillo de fieltro arriba a la izquierda
                double light = p.face == Face.TOP ? 1.3 : 1.0 + 0.15 * (p.j == 0 ? 1 : 0);
                return shade(black, light * (0.95 + 0.1 * n(p, 3)));
            }

            public int relief(P p) {
                return p.side() && p.fromBottom() == 0 ? rgb(0x4A3D2A) : 0;
            }
        });
        PAINTERS.put("lamplighter_coat", coat(rgb(0x34363F), rgb(0x2A2B33), rgb(0x2A2B33), rgb(0x24252C), rgb(0x2A2B33), rgb(0xD9B44A), 1, false,
                rgb(0x1B1A1E), 0.08, false));

        // ======== PEREGRINO: capucha y manto de lana parda, con un cordón por cinturón y bolsitas
        PAINTERS.put("pilgrim_hood", new Painter() {
            public int base(P p) {
                int wool = rgb(0x6E5C46);
                if (at(p, 0, 0)) {
                    if (p.face == Face.BOTTOM) {
                        return 0;
                    }
                    // La cara al aire (con el borde de la capucha más oscuro alrededor)
                    if (front(p) && p.j >= 2 && p.i >= 1 && p.i <= 6) {
                        return 0;
                    }
                    if (front(p) && (p.j == 1 || p.i == 0 || p.i == 7)) {
                        return shade(cloth(wool, p, 0.1), 0.78);
                    }
                }
                return folds(cloth(wool, p, 0.12), p);
            }
        });
        PAINTERS.put("pilgrim_cloak", new Painter() {
            final Painter base = coat(rgb(0x6E5C46), rgb(0x5F4F3C), rgb(0x5F4F3C), rgb(0x564734), rgb(0x8C7550), rgb(0x8C7550), 0, false, 0,
                    0.12, false);

            public int base(P p) {
                // El cordón trenzado a la cintura y una bolsita de cuero a cada lado
                if (p.body() && p.side() && p.j == 8) {
                    return (p.i % 2 == 0) ? rgb(0xA88C5C) : rgb(0x7E6640);
                }
                if (p.body() && p.side() && (p.j == 9 || p.j == 10) && (p.face == Face.LEFT || p.face == Face.RIGHT) && p.i >= 1 && p.i <= 2) {
                    return leather(rgb(0x6A4527), p);
                }
                return base.base(p);
            }

            public int relief(P p) {
                if (p.body() && p.side() && (p.j == 9 || p.j == 10) && (p.face == Face.LEFT || p.face == Face.RIGHT) && p.i >= 1 && p.i <= 2) {
                    return leather(rgb(0x7A532F), p);
                }
                if (p.body() && p.side() && p.j == 8 && front(p) && Math.abs(p.cx()) < 1.0) {
                    return rgb(0xB89A66);
                }
                return base.relief(p);
            }
        });

        // ======== MARINERO DE PUERTO: gorro de lana y chaquetón cruzado azul marino con botones
        PAINTERS.put("sailor_beanie", new Painter() {
            public int base(P p) {
                int navy = rgb(0x22304C);
                if (p.face == Face.BOTTOM) {
                    return 0;
                }
                if (at(p, 0, 16) && p.face == Face.TOP) {
                    return 0;
                }
                return knit(at(p, 0, 16) ? shade(navy, 1.08) : navy, p);
            }

            public int relief(P p) {
                return p.side() ? knit(rgb(0x2A3A5C), p) : 0;
            }
        });
        PAINTERS.put("pea_coat", coat(rgb(0x1F2B45), rgb(0x1A2439), rgb(0x1A2439), rgb(0x18213A), rgb(0x1A2439), rgb(0x2B2B2E), 2, false, 0,
                0.07, true));

        // ======== CAMISAS DE MANGA CORTA
        PAINTERS.put("button_shirt", shortShirt(p -> cloth(rgb(0xE6DCC3), p, 0.1), 4, rgb(0xF1E8D2), rgb(0xA08B63), 0, 0, false, false));
        PAINTERS.put("striped_tee", shortShirt(p -> {
            boolean stripe = Math.floorMod((int) Math.floor(p.y + 20), 2) == 0;
            return cloth(stripe ? rgb(0x22304C) : rgb(0xEDEAE2), p, 0.06);
        }, 4, 0, 0, 0, 0, false, false));
        PAINTERS.put("peasant_blouse", shortShirt(p -> cloth(rgb(0xEFE6D6), p, 0.08), 3, 0, 0, 0, 0, true, true));
        PAINTERS.put("lumberjack_shirt", shortShirt(p -> {
            boolean a = Math.floorMod((int) Math.floor(p.a / 2.0), 2) == 0;
            boolean b = Math.floorMod((int) Math.floor((p.side() ? p.v : p.z) / 2.0), 2) == 0;
            int c = a && b ? rgb(0x8E2A24) : (a || b) ? rgb(0x5A1E1B) : rgb(0x231A1A);
            return cloth(c, p, 0.06);
        }, 4, rgb(0x5A1E1B), rgb(0x2A201C), 0, 0, false, false));
        PAINTERS.put("work_shirt", shortShirt(p -> cloth(rgb(0x6F8EA8), p, 0.1), 4, rgb(0x5C7A93), rgb(0xD9D4C7), 0, 0, false, true));
        PAINTERS.put("short_tunic", shortShirt(p -> cloth(rgb(0x7A6A3E), p, 0.12), 4, 0, 0, rgb(0x4E3420), rgb(0xA8894E), true, false));

        // ---- Iconos (16x16): formas comunes con la paleta de cada prenda
        icon("tramp_cap", palette('a', 0x4A5143, 'b', 0x2E3328, 'c', 0x1F231B, 'd', 0x5A3B24, 'k', 0xB8302B), CAP);
        icon("moor_hat", palette('a', 0x7A6146, 'b', 0x5B4632, 'c', 0x3E3022, 'd', 0x2B211A, 'k', 0x5B4632), WIDE_HAT);
        icon("bowler_hat", palette('a', 0x4A4950, 'b', 0x1E1D22, 'c', 0x121114, 'd', 0x4A3D2A, 'k', 0x1E1D22), WIDE_HAT);
        icon("pilgrim_hood", palette('a', 0x8A7559, 'b', 0x6E5C46, 'c', 0x4E4132, 'd', 0x3A3026, 'k', 0x6E5C46), HOOD);
        icon("sailor_beanie", palette('a', 0x34466B, 'b', 0x22304C, 'c', 0x172136, 'd', 0x2A3A5C, 'k', 0x22304C), BEANIE);
        icon("wayfarer_coat", palette('a', 0x40553C, 'b', 0x2F3F2C, 'c', 0x1F2A1D, 'd', 0x6A4527, 'k', 0xA8894E), COAT);
        icon("pilgrim_cloak", palette('a', 0x8A7559, 'b', 0x6E5C46, 'c', 0x4E4132, 'd', 0xA88C5C, 'k', 0x6A4527), COAT);
        icon("lamplighter_coat", palette('a', 0x4A4D59, 'b', 0x34363F, 'c', 0x22232A, 'd', 0x2A2B33, 'k', 0xD9B44A), COAT);
        icon("pea_coat", palette('a', 0x2E3D5F, 'b', 0x1F2B45, 'c', 0x141C2E, 'd', 0x1A2439, 'k', 0x4A4A50), COAT);
        icon("moor_poncho", palette('a', 0xD8C49A, 'b', 0xB0823E, 'c', 0x8A3A2E, 'd', 0x8A3A2E, 'k', 0xD8C49A), PONCHO);
        icon("button_shirt", palette('a', 0xF5EEDC, 'b', 0xE6DCC3, 'c', 0xC4B89C, 'd', 0xF1E8D2, 'k', 0xA08B63), SHIRT);
        icon("striped_tee", palette('a', 0xEDEAE2, 'b', 0x22304C, 'c', 0xEDEAE2, 'd', 0x22304C, 'k', 0x22304C), STRIPED);
        icon("peasant_blouse", palette('a', 0xFAF4E8, 'b', 0xEFE6D6, 'c', 0xCFC4AF, 'd', 0xEFE6D6, 'k', 0x6B4A2B), SHIRT);
        icon("lumberjack_shirt", palette('a', 0x8E2A24, 'b', 0x5A1E1B, 'c', 0x231A1A, 'd', 0x5A1E1B, 'k', 0x2A201C), STRIPED);
        icon("work_shirt", palette('a', 0x89A6BE, 'b', 0x6F8EA8, 'c', 0x52708A, 'd', 0x5C7A93, 'k', 0xD9D4C7), SHIRT);
        icon("short_tunic", palette('a', 0x958454, 'b', 0x7A6A3E, 'c', 0x5A4D2C, 'd', 0x4E3420, 'k', 0xA8894E), SHIRT);
        icon("patched_trousers", palette('a', 0x58524B, 'b', 0x3F3A35, 'c', 0x2A2622, 'd', 0x6B5533, 'k', 0x4A5A4C), TROUSERS);
        icon("worn_boots", palette('a', 0x6A4C33, 'b', 0x4B3422, 'c', 0x2A1F18, 'd', 0x8C7A5A, 'k', 0x2A1F18), BOOTS);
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
        System.out.println("Ropa de camino generada: " + PAINTERS.size() + " prendas");
    }
}
