import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.imageio.ImageIO;

// Genera todo lo que se ve del Guardarropa y de las prendas de Comfy's Tales. Se ejecuta desde la carpeta del mod, sin compilar:
//
//     java herramientas/GenerarGuardarropa.java [carpeta-de-vista-previa]
//
// Escribe (en src/main/resources):
// - el bloque: texturas (madera de nogal, madera oscura, paneles, latón y talla de hojas, 16x16), el modelo 3D de las dos
//   mitades (models/block/wardrobe_lower.json y wardrobe_upper.json: el armario se describe entero, de 2 bloques de alto, y
//   el programa lo parte en dos), su blockstate, el icono del objeto, el loot table, la receta y la etiqueta de hacha
// - la pantalla: textures/gui/wardrobe.png (256x288: la ventana arriba y, debajo, los trozos sueltos: pestañas, iconos de
//   los huecos, copos del abrigo y las filas de prendas)
// - las prendas: su textura 3D (textures/entity/garment/<id>.png, 64x64) y su icono (textures/item/<id>.png, 16x16) con su
//   modelo de objeto (sin dibujarse en la cabeza de los zombis que lo llevan: eso lo hace el modelo 3D)
// Con una carpeta de vista previa guarda además todo ampliado, para verlo
public class GenerarGuardarropa {
    private static final String RES = "src/main/resources/assets/comfystales/";
    private static final String DATA = "src/main/resources/data/";
    private static File preview;

    public static void main(String[] args) throws IOException {
        if (args.length > 0) {
            preview = new File(args[0]);
            preview.mkdirs();
        }
        blockTextures();
        blockModels();
        gui();
        garments();
        icons();
        data();
        System.out.println("Guardarropa generado");
    }

    // ================================================================ utilidades
    private static int rgb(int r, int g, int b) {
        return 0xFF000000 | clamp(r) << 16 | clamp(g) << 8 | clamp(b);
    }

    private static int clamp(int v) {
        return Math.max(0, Math.min(255, v));
    }

    private static int shade(int c, double f) {
        return rgb((int) Math.round(((c >> 16) & 255) * f), (int) Math.round(((c >> 8) & 255) * f), (int) Math.round((c & 255) * f));
    }

    private static int mix(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return rgb(r, g, bl);
    }

    // Ruido fijo (siempre igual) entre 0 y 1
    private static double noise(int x, int y, int seed) {
        long h = x * 374761393L + y * 668265263L + seed * 2147483647L;
        h = (h ^ (h >>> 13)) * 1274126177L;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (double) 0x1000000;
    }

    private static void px(BufferedImage img, int x, int y, int c) {
        if (x >= 0 && y >= 0 && x < img.getWidth() && y < img.getHeight()) {
            img.setRGB(x, y, c);
        }
    }

    private static void rect(BufferedImage img, int x, int y, int w, int h, int c) {
        for (int j = 0; j < h; j++) {
            for (int i = 0; i < w; i++) {
                px(img, x + i, y + j, c);
            }
        }
    }

    // Marco biselado: claro arriba e izquierda, oscuro abajo y derecha (o al revés si "sunken")
    private static void bevel(BufferedImage img, int x, int y, int w, int h, int light, int dark, boolean sunken) {
        int top = sunken ? dark : light;
        int bottom = sunken ? light : dark;
        for (int i = 0; i < w; i++) {
            px(img, x + i, y, top);
            px(img, x + i, y + h - 1, bottom);
        }
        for (int j = 0; j < h; j++) {
            px(img, x, y + j, top);
            px(img, x + w - 1, y + j, bottom);
        }
    }

    private static void outline(BufferedImage img, int x, int y, int w, int h, int c) {
        bevel(img, x, y, w, h, c, c, false);
    }

    private static void save(BufferedImage img, String path, int previewScale) throws IOException {
        File file = new File(path);
        file.getParentFile().mkdirs();
        ImageIO.write(img, "png", file);
        if (preview != null) {
            ImageIO.write(enlarge(img, previewScale), "png", new File(preview, file.getName()));
        }
    }

    private static BufferedImage enlarge(BufferedImage img, int scale) {
        BufferedImage big = new BufferedImage(img.getWidth() * scale, img.getHeight() * scale, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < big.getHeight(); y++) {
            for (int x = 0; x < big.getWidth(); x++) {
                int c = img.getRGB(x / scale, y / scale);
                // Sobre un fondo gris oscuro, para ver lo transparente
                big.setRGB(x, y, (c >>> 24) == 0 ? 0xFF2A2A30 : c);
            }
        }
        return big;
    }

    private static void write(String path, String text) throws IOException {
        File file = new File(path);
        file.getParentFile().mkdirs();
        Files.writeString(file.toPath(), text, StandardCharsets.UTF_8);
    }

    // Pixel art a partir de un mapa de letras (cada letra, un color de la paleta; '.' = transparente)
    private static BufferedImage fromMap(String[] rows, Map<Character, Integer> palette) {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < rows.length && y < 16; y++) {
            if (rows[y].length() != 16) {
                System.out.println("Ojo: la fila " + y + " de un icono tiene " + rows[y].length() + " píxeles (deberían ser 16)");
            }
            for (int x = 0; x < rows[y].length() && x < 16; x++) {
                Integer c = palette.get(rows[y].charAt(x));
                if (c != null) {
                    img.setRGB(x, y, c);
                }
            }
        }
        return img;
    }

    // ================================================================ maderas y metales
    private static final int WALNUT = rgb(104, 66, 40);
    private static final int WALNUT_DARK = rgb(64, 39, 24);
    private static final int WALNUT_LIGHT = rgb(132, 86, 52);
    private static final int OUTLINE = rgb(26, 15, 9);
    private static final int BRASS = rgb(196, 154, 70);
    private static final int BRASS_HL = rgb(246, 214, 130);
    private static final int BRASS_SH = rgb(126, 92, 40);

    // Un píxel de madera con veta: "vertical" = las vetas van de arriba abajo
    private static int wood(int x, int y, int base, boolean vertical, int seed) {
        int a = vertical ? x : y;
        int b = vertical ? y : x;
        double stripe = 0.9 + 0.2 * noise(a, 0, seed);
        double fine = 0.96 + 0.08 * noise(a, b / 3, seed + 1);
        double grain = noise(a, b / 4, seed + 2) > 0.88 ? 0.82 : 1.0;
        double sheen = noise(a + 7, b / 6, seed + 3) > 0.93 ? 1.1 : 1.0;
        return shade(base, stripe * fine * grain * sheen);
    }

    private static void blockTextures() throws IOException {
        save(woodTile(WALNUT, true, 1), RES + "textures/block/wardrobe_wood.png", 16);
        save(woodTile(WALNUT_DARK, true, 5), RES + "textures/block/wardrobe_wood_dark.png", 16);
        save(woodTile(rgb(134, 88, 52), true, 9), RES + "textures/block/wardrobe_panel.png", 16);
        save(woodTile(rgb(168, 114, 68), true, 11), RES + "textures/block/wardrobe_panel_light.png", 16);
        save(brassTile(), RES + "textures/block/wardrobe_brass.png", 16);
        save(carvingTile(), RES + "textures/block/wardrobe_carving.png", 16);
    }

    private static BufferedImage woodTile(int base, boolean vertical, int seed) {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                img.setRGB(x, y, wood(x, y, base, vertical, seed));
            }
        }
        // Un nudo de la madera
        int kx = 4 + seed % 7;
        int ky = 3 + seed % 9;
        px(img, kx, ky, shade(base, 0.7));
        px(img, kx, ky + 1, shade(base, 0.62));
        px(img, kx - 1, ky, shade(base, 0.85));
        px(img, kx + 1, ky + 1, shade(base, 0.85));
        return img;
    }

    // Latón pulido: reflejos en diagonal, sombras y algún brillo
    private static BufferedImage brassTile() {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int band = (x + y) % 8;
                int c = band < 2 ? BRASS_HL : band < 5 ? BRASS : BRASS_SH;
                c = shade(c, 0.94 + 0.12 * noise(x, y, 31));
                img.setRGB(x, y, c);
            }
        }
        px(img, 3, 2, rgb(255, 240, 190));
        px(img, 11, 9, rgb(255, 240, 190));
        return img;
    }

    // Talla de hojas: una rama ondulada con hojas en relieve (claro arriba, sombra abajo) sobre madera oscura
    private static BufferedImage carvingTile() {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                img.setRGB(x, y, wood(x, y, rgb(92, 57, 34), false, 13));
            }
        }
        int raised = rgb(168, 114, 68);
        int top = rgb(204, 150, 92);
        int shadow = rgb(44, 26, 15);
        for (int x = 0; x < 16; x++) {
            int y = 8 + (int) Math.round(2.2 * Math.sin(x * Math.PI / 4));
            px(img, x, y, raised);
            px(img, x, y - 1, top);
            px(img, x, y + 1, shadow);
        }
        // Hojas alternas arriba y abajo de la rama
        int[][] leaves = { { 1, 5 }, { 5, 11 }, { 9, 5 }, { 13, 11 } };
        for (int[] leaf : leaves) {
            int lx = leaf[0];
            int ly = leaf[1];
            px(img, lx, ly, raised);
            px(img, lx + 1, ly, raised);
            px(img, lx + 1, ly - 1, top);
            px(img, lx + 2, ly - 1, top);
            px(img, lx, ly + 1, shadow);
            px(img, lx + 1, ly + 1, shadow);
            px(img, lx + 2, ly, raised);
        }
        return img;
    }

    // ================================================================ el modelo 3D del armario
    // Una caja del armario, en el espacio de los DOS bloques (x 0-16, y 0-32, z 0-16), mirando al norte (las puertas en z=0)
    private record Box(double x1, double y1, double z1, double x2, double y2, double z2, String tex) {
    }

    private static List<Box> wardrobe() {
        List<Box> b = new ArrayList<>();
        // ---- Patas (cuatro, torneadas en dos piezas) y zócalo
        for (double[] p : new double[][] { { 0.5, 1.5 }, { 13.5, 1.5 }, { 0.5, 13.5 }, { 13.5, 13.5 } }) {
            b.add(new Box(p[0], 0, p[1], p[0] + 2, 1, p[1] + 2, "wood_dark"));
            b.add(new Box(p[0] + 0.25, 1, p[1] + 0.25, p[0] + 1.75, 1.75, p[1] + 1.75, "brass"));
        }
        b.add(new Box(0.25, 1.75, 1.25, 15.75, 3.25, 15.75, "wood_dark"));
        b.add(new Box(0.5, 3.25, 1.5, 15.5, 3.75, 15.5, "wood"));
        // ---- El cuerpo del armario (la caja) y la trasera
        b.add(new Box(1, 3.75, 2.5, 15, 28.5, 15.5, "wood"));
        b.add(new Box(1.25, 4, 15.5, 14.75, 28.25, 15.9, "wood_dark"));
        // ---- Pilastras de las esquinas de delante: basa, fuste con acanaladura y capitel tallado
        for (double x : new double[] { 0.5, 14 }) {
            b.add(new Box(x, 3.75, 1.5, x + 1.5, 5.25, 3, "wood_dark"));
            b.add(new Box(x + 0.15, 5.25, 1.75, x + 1.35, 26.25, 2.75, "wood"));
            b.add(new Box(x + 0.55, 6, 1.6, x + 0.95, 25.5, 1.75, "wood_dark"));
            b.add(new Box(x, 26.25, 1.4, x + 1.5, 28, 3, "carving"));
        }
        // ---- Paneles en relieve de los costados (arriba y abajo, a cada lado)
        for (double x : new double[] { 0.75, 15 }) {
            b.add(new Box(x, 12, 4, x + 0.25, 26, 14, "panel"));
            b.add(new Box(x, 4.75, 4, x + 0.25, 10, 14, "panel"));
        }
        // ---- Marco de la fachada: travesaño de arriba, el del medio (entre cajones y puertas) y el de abajo
        b.add(new Box(2, 26.5, 1.9, 14, 28, 2.6, "wood_dark"));
        b.add(new Box(2, 9.25, 1.9, 14, 10.25, 2.6, "wood_dark"));
        b.add(new Box(2, 3.75, 1.9, 14, 4.5, 2.6, "wood_dark"));
        b.add(new Box(7.85, 4.5, 1.9, 8.15, 9.25, 2.6, "wood_dark"));
        // ---- Dos cajones con su tirador de latón
        for (double[] d : new double[][] { { 2.2, 7.7 }, { 8.3, 13.8 } }) {
            b.add(new Box(d[0], 4.7, 1.8, d[1], 9.05, 2.5, "panel"));
            b.add(new Box(d[0] + 0.4, 5.1, 1.7, d[1] - 0.4, 8.65, 1.8, "panel_light"));
            double mid = (d[0] + d[1]) / 2;
            b.add(new Box(mid - 1, 6.6, 1.3, mid + 1, 7.2, 1.7, "brass"));
            b.add(new Box(mid - 1.2, 6.4, 1.6, mid - 0.8, 7.4, 1.8, "brass"));
            b.add(new Box(mid + 0.8, 6.4, 1.6, mid + 1.2, 7.4, 1.8, "brass"));
        }
        // ---- Dos puertas: tablero, largueros y peinazos, y dos paneles en relieve cada una; bisagras y pomos de latón
        double[][] doors = { { 2.05, 7.95 }, { 8.05, 13.95 } };
        for (int i = 0; i < 2; i++) {
            double d0 = doors[i][0];
            double d1 = doors[i][1];
            // (el tablero de detrás, oscuro: se ve como la ranura alrededor de los paneles)
            b.add(new Box(d0, 10.45, 2.0, d1, 26.3, 2.5, "wood_dark"));
            b.add(new Box(d0, 10.45, 1.6, d0 + 1, 26.3, 2.0, "wood"));
            b.add(new Box(d1 - 1, 10.45, 1.6, d1, 26.3, 2.0, "wood"));
            b.add(new Box(d0 + 1, 25.1, 1.6, d1 - 1, 26.3, 2.0, "wood"));
            b.add(new Box(d0 + 1, 17.8, 1.6, d1 - 1, 18.9, 2.0, "wood"));
            b.add(new Box(d0 + 1, 10.45, 1.6, d1 - 1, 11.65, 2.0, "wood"));
            // Paneles: el de arriba más alto, con un rebaje alrededor
            b.add(new Box(d0 + 1.6, 19.5, 1.75, d1 - 1.6, 24.5, 2.0, "panel"));
            b.add(new Box(d0 + 1.6, 12.25, 1.75, d1 - 1.6, 17.2, 2.0, "panel"));
            b.add(new Box(d0 + 2.2, 20.1, 1.65, d1 - 2.2, 23.9, 1.75, "panel_light"));
            b.add(new Box(d0 + 2.2, 12.85, 1.65, d1 - 2.2, 16.6, 1.75, "panel_light"));
            // Bisagras en el lado de fuera
            double hinge = i == 0 ? d0 - 0.15 : d1 - 0.25;
            b.add(new Box(hinge, 12.2, 1.45, hinge + 0.4, 13.8, 1.95, "brass"));
            b.add(new Box(hinge, 22.8, 1.45, hinge + 0.4, 24.4, 1.95, "brass"));
            // Pomo junto al centro: base y bola
            double knob = i == 0 ? d1 - 0.85 : d0 + 0.35;
            b.add(new Box(knob, 17.6, 1.4, knob + 0.5, 19.1, 1.6, "brass"));
            b.add(new Box(knob - 0.1, 17.95, 0.9, knob + 0.6, 18.75, 1.4, "brass"));
        }
        // Bocallave de la puerta derecha
        b.add(new Box(8.45, 15.9, 1.5, 9.05, 17.1, 1.6, "brass"));
        // ---- Cornisa escalonada (cada escalón sale más) y friso tallado
        b.add(new Box(0.75, 28, 1.75, 15.25, 28.75, 16, "carving"));
        b.add(new Box(0.25, 28.75, 1.25, 15.75, 29.5, 16, "wood_dark"));
        b.add(new Box(-0.25, 29.5, 0.75, 16.25, 30.5, 16, "wood"));
        b.add(new Box(0, 30.5, 1, 16, 31, 16, "wood_dark"));
        // ---- Copete tallado en el centro (frontón en tres escalones) con un remate de latón, y pináculos en las esquinas
        b.add(new Box(3.5, 31, 1.5, 12.5, 32.25, 2.75, "carving"));
        b.add(new Box(5, 32.25, 1.6, 11, 33.25, 2.65, "carving"));
        b.add(new Box(6.75, 33.25, 1.7, 9.25, 34.1, 2.55, "carving"));
        b.add(new Box(7.5, 34.1, 1.85, 8.5, 34.9, 2.4, "brass"));
        for (double x : new double[] { 0.25, 14.75 }) {
            b.add(new Box(x, 31, 1.25, x + 1, 32.25, 2.25, "wood_dark"));
            b.add(new Box(x + 0.2, 32.25, 1.45, x + 0.8, 32.85, 2.05, "brass"));
        }
        return b;
    }

    private static void blockModels() throws IOException {
        List<Box> lower = new ArrayList<>();
        List<Box> upper = new ArrayList<>();
        for (Box box : wardrobe()) {
            if (box.y1() < 16) {
                lower.add(new Box(box.x1(), box.y1(), box.z1(), box.x2(), Math.min(16, box.y2()), box.z2(), box.tex()));
            }
            if (box.y2() > 16) {
                upper.add(new Box(box.x1(), Math.max(16, box.y1()) - 16, box.z1(), box.x2(), box.y2() - 16, box.z2(), box.tex()));
            }
        }
        write(RES + "models/block/wardrobe_lower.json", modelJson(lower));
        write(RES + "models/block/wardrobe_upper.json", modelJson(upper));
        // El blockstate: cada lado y cada mitad
        StringBuilder states = new StringBuilder("{\n  \"variants\": {\n");
        String[] facings = { "north", "east", "south", "west" };
        int[] rotations = { 0, 90, 180, 270 };
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            for (String half : new String[] { "lower", "upper" }) {
                lines.add("    \"facing=" + facings[i] + ",half=" + half + "\": { \"model\": \"comfystales:block/wardrobe_" + half
                        + "\"" + (rotations[i] != 0 ? ", \"y\": " + rotations[i] : "") + " }");
            }
        }
        states.append(String.join(",\n", lines)).append("\n  }\n}\n");
        write(RES + "blockstates/wardrobe.json", states.toString());
        write(RES + "models/item/wardrobe.json", itemModel("comfystales:item/wardrobe", false));
        System.out.println("Modelo del armario: " + lower.size() + " piezas abajo y " + upper.size() + " arriba");
    }

    private static String modelJson(List<Box> boxes) {
        StringBuilder s = new StringBuilder();
        s.append("{\n  \"textures\": {\n");
        s.append("    \"particle\": \"comfystales:block/wardrobe_wood\",\n");
        s.append("    \"wood\": \"comfystales:block/wardrobe_wood\",\n");
        s.append("    \"wood_dark\": \"comfystales:block/wardrobe_wood_dark\",\n");
        s.append("    \"panel\": \"comfystales:block/wardrobe_panel\",\n");
        s.append("    \"panel_light\": \"comfystales:block/wardrobe_panel_light\",\n");
        s.append("    \"brass\": \"comfystales:block/wardrobe_brass\",\n");
        s.append("    \"carving\": \"comfystales:block/wardrobe_carving\"\n  },\n  \"elements\": [\n");
        List<String> elements = new ArrayList<>();
        for (Box b : boxes) {
            StringBuilder e = new StringBuilder();
            e.append("    { \"from\": [").append(n(b.x1())).append(", ").append(n(b.y1())).append(", ").append(n(b.z1()))
                    .append("], \"to\": [").append(n(b.x2())).append(", ").append(n(b.y2())).append(", ").append(n(b.z2()))
                    .append("], \"faces\": {\n");
            List<String> faces = new ArrayList<>();
            for (String face : new String[] { "down", "up", "north", "south", "west", "east" }) {
                double[] uv = uv(face, b);
                faces.add("      \"" + face + "\": { \"uv\": [" + n(uv[0]) + ", " + n(uv[1]) + ", " + n(uv[2]) + ", " + n(uv[3])
                        + "], \"texture\": \"#" + b.tex() + "\" }");
            }
            e.append(String.join(",\n", faces)).append("\n    } }");
            elements.add(e.toString());
        }
        s.append(String.join(",\n", elements)).append("\n  ]\n}\n");
        return s.toString();
    }

    // Las coordenadas de textura de una cara, como las pone Minecraft por defecto, pero metidas dentro de la textura (0-16):
    // así las piezas que salen del bloque no cogen trozos de otras texturas
    private static double[] uv(String face, Box b) {
        double[] uv = switch (face) {
            case "down" -> new double[] { b.x1(), 16 - b.z2(), b.x2(), 16 - b.z1() };
            case "up" -> new double[] { b.x1(), b.z1(), b.x2(), b.z2() };
            case "north" -> new double[] { 16 - b.x2(), 16 - b.y2(), 16 - b.x1(), 16 - b.y1() };
            case "south" -> new double[] { b.x1(), 16 - b.y2(), b.x2(), 16 - b.y1() };
            case "west" -> new double[] { b.z1(), 16 - b.y2(), b.z2(), 16 - b.y1() };
            default -> new double[] { 16 - b.z2(), 16 - b.y2(), 16 - b.z1(), 16 - b.y1() };
        };
        return new double[] { fit(uv[0], uv[2])[0], fit(uv[1], uv[3])[0], fit(uv[0], uv[2])[1], fit(uv[1], uv[3])[1] };
    }

    private static double[] fit(double a, double b) {
        double w = Math.min(16, b - a);
        double start = a - 16 * Math.floor(a / 16);
        if (start + w > 16) {
            start = 16 - w;
        }
        return new double[] { start, start + w };
    }

    private static String n(double v) {
        String s = String.format(Locale.ROOT, "%.3f", v);
        s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        return s.equals("-0") ? "0" : s;
    }

    private static String itemModel(String texture, boolean hideOnHead) {
        String head = hideOnHead
                ? ",\n  \"display\": {\n    \"head\": { \"rotation\": [0, 0, 0], \"translation\": [0, 0, 0], \"scale\": [0, 0, 0] }\n  }"
                : "";
        return "{\n  \"parent\": \"minecraft:item/generated\",\n  \"textures\": {\n    \"layer0\": \"" + texture + "\"\n  }" + head
                + "\n}\n";
    }

    // ================================================================ la pantalla
    private static final int VELVET = rgb(112, 28, 38);
    private static final int VELVET_DARK = rgb(64, 14, 22);
    private static final int VELVET_LIGHT = rgb(156, 48, 56);
    private static final int GOLD = rgb(230, 184, 78);
    private static final int GOLD_HL = rgb(255, 232, 150);
    private static final int GOLD_SH = rgb(150, 108, 40);
    private static final int GREEN_VELVET = rgb(34, 62, 50);
    private static final int PARCHMENT = rgb(238, 222, 182);

    private static void gui() throws IOException {
        BufferedImage img = new BufferedImage(256, 288, BufferedImage.TYPE_INT_ARGB);
        // ---- El marco: madera de nogal con la veta en horizontal arriba y abajo y en vertical a los lados
        for (int y = 0; y < 196; y++) {
            for (int x = 0; x < 256; x++) {
                boolean side = x < 8 || x >= 248;
                img.setRGB(x, y, wood(x, y, WALNUT, side, 3));
            }
        }
        outline(img, 0, 0, 256, 196, OUTLINE);
        bevel(img, 1, 1, 254, 194, WALNUT_LIGHT, WALNUT_DARK, false);
        bevel(img, 2, 2, 252, 192, shade(WALNUT_LIGHT, 0.9), shade(WALNUT_DARK, 1.1), false);
        // El interior del armario: madera oscura, hundida
        for (int y = 18; y < 190; y++) {
            for (int x = 8; x < 248; x++) {
                img.setRGB(x, y, wood(x, y, WALNUT_DARK, true, 4));
            }
        }
        bevel(img, 7, 17, 242, 174, OUTLINE, WALNUT_LIGHT, false);
        bevel(img, 8, 18, 240, 172, shade(WALNUT_DARK, 0.6), shade(WALNUT, 1.0), true);

        alcove(img);
        pillar(img, 97, 20, 8, 168);
        rightPanel(img);
        titlePlaque(img);
        for (int[] corner : new int[][] { { 0, 0, 1, 1 }, { 255, 0, -1, 1 }, { 0, 195, 1, -1 }, { 255, 195, -1, -1 } }) {
            cornerBracket(img, corner[0], corner[1], corner[2], corner[3]);
        }

        // ---- Trozos sueltos (debajo de la ventana)
        tab(img, 0, 200, false);
        tab(img, 22, 200, true);
        String[][] tabIcons = { HAT_ICON, SCARF_ICON, SHIRT_ICON, CAPE_ICON, TROUSERS_ICON, BOOTS_ICON };
        for (int i = 0; i < tabIcons.length; i++) {
            BufferedImage icon = fromMap(tabIcons[i], ICON_PALETTE);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int c = icon.getRGB(x, y);
                    if ((c >>> 24) != 0) {
                        img.setRGB(44 + i * 16 + x, 200 + y, c);
                    }
                }
            }
        }
        flake(img, 140, 200, true);
        flake(img, 148, 200, false);
        row(img, 0, 224, false);
        row(img, 0, 248, true);
        save(img, RES + "textures/gui/wardrobe.png", 4);
    }

    // El nicho del personaje: un arco de madera clara, fondo de terciopelo granate con pliegues, cortinas recogidas con
    // cordones dorados, una cenefa festoneada con flecos arriba y una peana redonda de madera con aro de latón abajo
    private static void alcove(BufferedImage img) {
        int x0 = 10;
        int y0 = 20;
        int w = 86;
        int h = 168;
        int cx = x0 + w / 2;
        int archY = y0 + w / 2;
        int radius = w / 2;
        for (int y = y0; y < y0 + h; y++) {
            for (int x = x0; x < x0 + w; x++) {
                double dx = x + 0.5 - cx;
                double dy = y + 0.5 - archY;
                boolean inArch = y >= archY || dx * dx + dy * dy <= radius * radius;
                boolean inInner = y >= archY ? (x >= x0 + 4 && x < x0 + w - 4) : dx * dx + dy * dy <= (radius - 4) * (radius - 4);
                if (!inArch) {
                    continue;
                }
                if (!inInner || y >= y0 + h - 4) {
                    // El marco del arco: madera clara tallada, con brillo hacia dentro
                    double edge = inInner ? 1.0 : (dx * dx + dy * dy > (radius - 1) * (radius - 1) && y < archY ? 0.7 : 1.0);
                    img.setRGB(x, y, shade(wood(x, y, WALNUT_LIGHT, false, 7), edge));
                    continue;
                }
                // Fondo de terciopelo: pliegues verticales y más oscuro arriba
                double fold = 0.82 + 0.18 * Math.sin((x - x0) * Math.PI / 5.0);
                double depth = 0.75 + 0.25 * Math.min(1.0, (y - y0) / 90.0);
                img.setRGB(x, y, shade(VELVET, fold * depth * (0.97 + 0.06 * noise(x, y, 21))));
            }
        }
        // Borde exterior del arco y del nicho
        for (int y = y0; y < y0 + h; y++) {
            for (int x = x0 - 1; x <= x0 + w; x++) {
                double dx = x + 0.5 - cx;
                double dy = y + 0.5 - archY;
                double d = Math.sqrt(dx * dx + dy * dy);
                if (y < archY && Math.abs(d - radius) < 0.6) {
                    px(img, x, y, OUTLINE);
                } else if (y < archY && Math.abs(d - (radius - 4)) < 0.55) {
                    px(img, x, y, WALNUT_DARK);
                }
            }
        }
        for (int y = archY; y < y0 + h; y++) {
            px(img, x0, y, OUTLINE);
            px(img, x0 + w - 1, y, OUTLINE);
            px(img, x0 + 4, y, WALNUT_DARK);
            px(img, x0 + w - 5, y, WALNUT_DARK);
        }
        // Cenefa festoneada arriba, con flecos dorados
        int valanceY = y0 + 14;
        for (int x = x0 + 8; x < x0 + w - 8; x++) {
            int scallop = (int) Math.round(3 * Math.abs(Math.sin((x - x0) * Math.PI / 10.0)));
            for (int y = valanceY - 6; y < valanceY + scallop; y++) {
                double dx = x + 0.5 - cx;
                double dy = y + 0.5 - archY;
                if (dx * dx + dy * dy <= (radius - 4.5) * (radius - 4.5) || y >= archY) {
                    px(img, x, y, shade(VELVET_LIGHT, 0.85 + 0.15 * Math.sin((x - x0) * Math.PI / 10.0)));
                }
            }
            px(img, x, valanceY + scallop, (x % 2 == 0) ? GOLD : GOLD_SH);
            if (x % 2 == 0) {
                px(img, x, valanceY + scallop + 1, GOLD_SH);
            }
        }
        // Cortinas a los lados, recogidas a media altura con un cordón dorado y una borla
        curtain(img, x0 + 4, y0 + 22, true, h - 30);
        curtain(img, x0 + w - 4, y0 + 22, false, h - 30);
        // La peana: madera con la cara de arriba más clara y un aro de latón
        int py = y0 + h - 16;
        for (int y = py - 6; y < py + 9; y++) {
            for (int x = cx - 32; x <= cx + 32; x++) {
                double ex = (x + 0.5 - cx) / 32.0;
                double eyTop = (y + 0.5 - py) / 6.0;
                boolean topFace = ex * ex + eyTop * eyTop <= 1.0;
                double eyBottom = (y + 0.5 - (py + 5)) / 6.0;
                boolean side = !topFace && y >= py && ex * ex + eyBottom * eyBottom <= 1.0;
                if (topFace) {
                    boolean rim = ex * ex + eyTop * eyTop > 0.78;
                    px(img, x, y, rim ? (y < py ? GOLD_HL : GOLD) : wood(x, y, WALNUT_LIGHT, false, 17));
                } else if (side) {
                    px(img, x, y, shade(wood(x, y, WALNUT, false, 18), 0.8 + 0.2 * (1 - Math.abs(ex))));
                }
            }
        }
    }

    private static void curtain(BufferedImage img, int edgeX, int y0, boolean left, int length) {
        int dir = left ? 1 : -1;
        int tieY = y0 + length / 2;
        for (int y = y0; y < y0 + length; y++) {
            // Ancho: arriba ancha, se estrecha en el cordón y vuelve a abrirse abajo
            double t = Math.abs(y - tieY) / (double) (length / 2);
            int width = (int) Math.round(6 + 11 * Math.pow(t, 0.8));
            for (int i = 0; i < width; i++) {
                int x = edgeX + dir * i;
                double fold = 0.7 + 0.3 * Math.sin(i * Math.PI / 2.5 + (y - y0) * 0.05);
                int c = i == width - 1 ? VELVET_DARK : shade(VELVET_LIGHT, fold);
                px(img, x, y, c);
            }
        }
        // El cordón y la borla
        for (int i = 0; i < 7; i++) {
            px(img, edgeX + dir * i, tieY, i % 2 == 0 ? GOLD : GOLD_SH);
            px(img, edgeX + dir * i, tieY + 1, GOLD_SH);
        }
        int tx = edgeX + dir * 7;
        for (int j = 0; j < 6; j++) {
            px(img, tx, tieY + 2 + j, j < 2 ? GOLD_HL : GOLD);
            px(img, tx + dir, tieY + 3 + j, GOLD_SH);
            if (j > 2) {
                px(img, tx - dir, tieY + 2 + j, GOLD_SH);
            }
        }
    }

    // Columna separadora: redondeada (luz a la izquierda, sombra a la derecha) con anillos de latón
    private static void pillar(BufferedImage img, int x0, int y0, int w, int h) {
        for (int y = y0; y < y0 + h; y++) {
            for (int x = x0; x < x0 + w; x++) {
                double t = (x - x0 + 0.5) / w;
                double round = 0.7 + 0.5 * Math.sin(t * Math.PI) - 0.15 * t;
                img.setRGB(x, y, shade(wood(x, y, WALNUT_LIGHT, true, 23), round));
            }
            px(img, x0 - 1, y, OUTLINE);
            px(img, x0 + w, y, OUTLINE);
        }
        for (int ringY : new int[] { y0 + 2, y0 + 70, y0 + h - 6 }) {
            for (int x = x0 - 1; x <= x0 + w; x++) {
                px(img, x, ringY, GOLD_HL);
                px(img, x, ringY + 1, GOLD);
                px(img, x, ringY + 2, GOLD_SH);
            }
        }
    }

    // A la derecha: la franja de las pestañas, el panel de terciopelo verde capitoné (con botones dorados) donde van las filas
    // de prendas, y abajo la barra del abrigo
    private static void rightPanel(BufferedImage img) {
        int x0 = 106;
        int x1 = 246;
        // Panel de terciopelo
        for (int y = 44; y < 170; y++) {
            for (int x = x0; x < x1; x++) {
                int gx = Math.floorMod(x - x0 + (y - 44), 12);
                int gy = Math.floorMod(x - x0 - (y - 44), 12);
                double tuft = (gx == 0 || gy == 0) ? 0.75 : 0.95 + 0.08 * Math.sin(gx * Math.PI / 12) * Math.sin(gy * Math.PI / 12);
                int c = shade(GREEN_VELVET, tuft * (0.96 + 0.06 * noise(x, y, 41)));
                if (gx == 0 && gy == 0) {
                    c = GOLD;
                }
                img.setRGB(x, y, c);
            }
        }
        bevel(img, x0 - 1, 43, x1 - x0 + 2, 128, OUTLINE, WALNUT_LIGHT, false);
        bevel(img, x0, 44, x1 - x0, 126, shade(GREEN_VELVET, 0.5), shade(GREEN_VELVET, 1.4), true);
        // Barra de abajo (madera oscura hundida, con remaches de latón en los extremos)
        for (int y = 172; y < 188; y++) {
            for (int x = x0; x < x1; x++) {
                img.setRGB(x, y, wood(x, y, shade(WALNUT_DARK, 0.85), false, 43));
            }
        }
        bevel(img, x0 - 1, 171, x1 - x0 + 2, 18, OUTLINE, WALNUT_LIGHT, false);
        for (int rx : new int[] { x0 + 2, x1 - 4 }) {
            px(img, rx, 175, GOLD_HL);
            px(img, rx + 1, 175, GOLD);
            px(img, rx, 176, GOLD);
            px(img, rx + 1, 176, GOLD_SH);
            px(img, rx, 183, GOLD_HL);
            px(img, rx + 1, 183, GOLD);
            px(img, rx, 184, GOLD);
            px(img, rx + 1, 184, GOLD_SH);
        }
    }

    // La placa del título: latón con pergamino dentro y volutas a los lados
    private static void titlePlaque(BufferedImage img) {
        int x0 = 72;
        int w = 112;
        rect(img, x0, 1, w, 15, GOLD_SH);
        rect(img, x0 + 1, 2, w - 2, 13, GOLD);
        bevel(img, x0 + 1, 2, w - 2, 13, GOLD_HL, GOLD_SH, false);
        for (int y = 4; y < 13; y++) {
            for (int x = x0 + 4; x < x0 + w - 4; x++) {
                img.setRGB(x, y, shade(PARCHMENT, 0.95 + 0.06 * noise(x, y, 51)));
            }
        }
        bevel(img, x0 + 3, 3, w - 6, 11, GOLD_SH, GOLD_HL, false);
        outline(img, x0 - 1, 0, w + 2, 17, OUTLINE);
        // Volutas
        for (int side = 0; side < 2; side++) {
            int sx = side == 0 ? x0 - 6 : x0 + w + 1;
            int[][] curl = { { 1, 5 }, { 2, 4 }, { 3, 4 }, { 4, 5 }, { 4, 6 }, { 3, 7 }, { 2, 7 }, { 2, 6 }, { 0, 6 }, { 0, 7 } };
            for (int[] p : curl) {
                int cx = side == 0 ? sx + 5 - p[0] : sx + p[0];
                px(img, cx, 3 + p[1], GOLD);
                px(img, cx, 4 + p[1], GOLD_SH);
            }
        }
    }

    // Escuadra de latón en una esquina, con remaches
    private static void cornerBracket(BufferedImage img, int x, int y, int dx, int dy) {
        for (int i = 0; i < 14; i++) {
            for (int t = 0; t < 4; t++) {
                int c = t == 0 ? GOLD_HL : t == 3 ? GOLD_SH : GOLD;
                px(img, x + dx * i, y + dy * t, c);
                px(img, x + dx * t, y + dy * i, c);
            }
        }
        for (int[] r : new int[][] { { 2, 2 }, { 9, 1 }, { 1, 9 } }) {
            px(img, x + dx * r[0], y + dy * r[1], rgb(255, 245, 200));
            px(img, x + dx * (r[0] + 1), y + dy * (r[1] + 1), GOLD_SH);
        }
    }

    // Pestaña de un hueco (22x24). La elegida: madera clara con ribete dorado y abierta por abajo (se une al panel)
    private static void tab(BufferedImage img, int x0, int y0, boolean selected) {
        int base = selected ? WALNUT_LIGHT : shade(WALNUT, 0.85);
        int top = selected ? 0 : 2;
        for (int y = top; y < 24; y++) {
            for (int x = 0; x < 22; x++) {
                boolean corner = (y - top < 2 && (x < 2 - (y - top) || x > 19 + (y - top)));
                if (corner) {
                    continue;
                }
                img.setRGB(x0 + x, y0 + y, wood(x0 + x, y0 + y, base, false, selected ? 61 : 62));
            }
        }
        // Contorno
        for (int x = 2; x < 20; x++) {
            px(img, x0 + x, y0 + top, OUTLINE);
            px(img, x0 + x, y0 + top + 1, selected ? GOLD_HL : shade(base, 1.2));
        }
        px(img, x0 + 1, y0 + top + 1, OUTLINE);
        px(img, x0 + 20, y0 + top + 1, OUTLINE);
        for (int y = top + 2; y < 24; y++) {
            px(img, x0, y0 + y, OUTLINE);
            px(img, x0 + 21, y0 + y, OUTLINE);
            px(img, x0 + 1, y0 + y, shade(base, 1.15));
            px(img, x0 + 20, y0 + y, shade(base, 0.75));
        }
        if (!selected) {
            for (int x = 0; x < 22; x++) {
                px(img, x0 + x, y0 + 23, OUTLINE);
            }
        } else {
            for (int x = 1; x < 21; x++) {
                px(img, x0 + x, y0 + 23, shade(GREEN_VELVET, 1.2));
            }
        }
    }

    // Copo de nieve del abrigo (7x7): lleno (hielo azul) o vacío (gris)
    private static void flake(BufferedImage img, int x0, int y0, boolean full) {
        int c = full ? rgb(150, 212, 255) : rgb(78, 86, 96);
        int center = full ? rgb(240, 250, 255) : rgb(110, 118, 128);
        int[][] arms = { { 3, 0 }, { 3, 1 }, { 3, 2 }, { 3, 4 }, { 3, 5 }, { 3, 6 }, { 0, 3 }, { 1, 3 }, { 2, 3 }, { 4, 3 }, { 5, 3 },
                { 6, 3 }, { 1, 1 }, { 5, 1 }, { 1, 5 }, { 5, 5 } };
        for (int[] p : arms) {
            px(img, x0 + p[0], y0 + p[1], c);
        }
        px(img, x0 + 3, y0 + 3, center);
    }

    // Fila de una prenda (132x24): madera oscura con un hueco para el icono; la puesta, con marco dorado
    private static void row(BufferedImage img, int x0, int y0, boolean worn) {
        for (int y = 0; y < 24; y++) {
            for (int x = 0; x < 132; x++) {
                int c = wood(x0 + x, y0 + y, worn ? rgb(92, 62, 34) : rgb(72, 46, 28), false, worn ? 71 : 72);
                img.setRGB(x0 + x, y0 + y, c);
            }
        }
        outline(img, x0, y0, 132, 24, OUTLINE);
        if (worn) {
            bevel(img, x0 + 1, y0 + 1, 130, 22, GOLD_HL, GOLD_SH, false);
            bevel(img, x0 + 2, y0 + 2, 128, 20, GOLD, GOLD_SH, false);
        } else {
            bevel(img, x0 + 1, y0 + 1, 130, 22, shade(WALNUT_LIGHT, 1.0), shade(WALNUT_DARK, 0.8), false);
        }
        // Hueco del icono
        rect(img, x0 + 3, y0 + 3, 18, 18, worn ? rgb(46, 34, 18) : rgb(24, 40, 32));
        bevel(img, x0 + 3, y0 + 3, 18, 18, OUTLINE, worn ? GOLD : WALNUT_LIGHT, false);
    }

    // ================================================================ las prendas (texturas 3D, 64x64)
    private static void garments() throws IOException {
        save(strawHat(), RES + "textures/entity/garment/straw_hat.png", 6);
        save(woolCap(), RES + "textures/entity/garment/wool_cap.png", 6);
        save(woolScarf(), RES + "textures/entity/garment/wool_scarf.png", 6);
        save(linenShirt(), RES + "textures/entity/garment/linen_shirt.png", 6);
        save(clothTrousers(), RES + "textures/entity/garment/cloth_trousers.png", 6);
        save(leatherBoots(), RES + "textures/entity/garment/leather_boots.png", 6);
    }

    private interface FacePainter {
        int color(String face, int x, int y, int w, int h);
    }

    // Pinta una caja con la distribución de Minecraft (arriba y abajo en la primera fila; derecha, delante, izquierda y detrás)
    private static void paintBox(BufferedImage img, int u, int v, int w, int h, int d, FacePainter painter) {
        paintFace(img, u + d, v, w, d, "top", painter);
        paintFace(img, u + d + w, v, w, d, "bottom", painter);
        paintFace(img, u, v + d, d, h, "right", painter);
        paintFace(img, u + d, v + d, w, h, "front", painter);
        paintFace(img, u + d + w, v + d, d, h, "left", painter);
        paintFace(img, u + d + w + d, v + d, w, h, "back", painter);
    }

    private static void paintFace(BufferedImage img, int x0, int y0, int w, int h, String face, FacePainter painter) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = painter.color(face, x, y, w, h);
                if (c != 0) {
                    img.setRGB(x0 + x, y0 + y, c);
                }
            }
        }
    }

    private static double faceShade(String face) {
        return switch (face) {
            case "top" -> 1.06;
            case "bottom" -> 0.78;
            case "front" -> 1.0;
            case "back" -> 0.9;
            default -> 0.94;
        };
    }

    // Paja trenzada: cruces en diagonal, clara y oscura alternas
    private static int straw(int x, int y, double shade) {
        int light = rgb(238, 210, 132);
        int mid = rgb(214, 178, 96);
        int dark = rgb(170, 134, 64);
        int k = Math.floorMod(x + y, 4);
        int c = k == 0 ? light : k == 3 ? dark : mid;
        if (Math.floorMod(x - y, 4) == 0) {
            c = mix(c, light, 0.4);
        }
        return shade(c, shade * (0.96 + 0.08 * noise(x, y, 81)));
    }

    private static BufferedImage strawHat() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        int band = rgb(168, 46, 38);
        // Copa (9x4x9): cinta roja en la fila de abajo, con un lazo por delante
        paintBox(img, 0, 0, 9, 4, 9, (face, x, y, w, h) -> {
            double s = faceShade(face);
            if (!face.equals("top") && !face.equals("bottom") && y == h - 1) {
                return shade(face.equals("front") && x == 6 ? rgb(208, 70, 56) : band, s);
            }
            if (face.equals("top")) {
                // La copa abombada: más oscura en el borde
                boolean edge = x == 0 || y == 0 || x == w - 1 || y == h - 1;
                return straw(x, y, edge ? 0.9 : 1.08);
            }
            return straw(x + 3, y, s);
        });
        // Ala (16x1x16): trenzado en círculos con el borde más oscuro; por debajo, en sombra
        paintBox(img, 0, 16, 16, 1, 16, (face, x, y, w, h) -> {
            if (face.equals("top") || face.equals("bottom")) {
                double dx = x - 7.5;
                double dy = y - 7.5;
                double r = Math.sqrt(dx * dx + dy * dy);
                double s = face.equals("bottom") ? 0.72 : 1.0;
                if (r > 7.2) {
                    s *= 0.82;
                }
                int ring = (int) r;
                int c = straw((int) (Math.atan2(dy, dx) * 6), ring, s);
                return ring % 3 == 0 ? shade(c, 0.93) : c;
            }
            return straw(x, y, 0.8);
        });
        return img;
    }

    // Punto de lana: canalé (columnas claras y oscuras) con un poco de pelusa
    private static int knit(int base, int x, int y, double shade) {
        double rib = x % 2 == 0 ? 1.06 : 0.9;
        double row = y % 2 == 0 ? 1.0 : 0.96;
        return shade(base, shade * rib * row * (0.95 + 0.1 * noise(x, y, 91)));
    }

    private static BufferedImage woolCap() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        int red = rgb(158, 40, 42);
        int cream = rgb(232, 222, 200);
        // Gorro (8x5x8): rojo con una franja crema
        paintBox(img, 0, 0, 8, 5, 8, (face, x, y, w, h) -> {
            double s = faceShade(face);
            if (face.equals("top")) {
                // Las costuras que se juntan arriba
                boolean seam = x == y || x == w - 1 - y;
                return knit(red, x, y, seam ? 0.8 : 1.0);
            }
            return knit(y == 2 ? cream : red, x, y, s);
        });
        // La vuelta doblada (8x2x8): crema
        paintBox(img, 0, 16, 8, 2, 8, (face, x, y, w, h) -> knit(cream, x, y, faceShade(face) * (y == 0 ? 1.04 : 0.94)));
        // Pompón (3x3x3): crema esponjoso
        paintBox(img, 40, 0, 3, 3, 3, (face, x, y, w, h) -> shade(cream, faceShade(face) * (0.88 + 0.2 * noise(x, y + face.length(), 93))));
        return img;
    }

    private static BufferedImage woolScarf() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        int blue = rgb(46, 78, 150);
        int cream = rgb(228, 218, 196);
        // La vuelta al cuello (8x3x4): rayas
        paintBox(img, 0, 0, 8, 3, 4, (face, x, y, w, h) -> {
            if (face.equals("top") || face.equals("bottom")) {
                return knit(blue, x, y, faceShade(face));
            }
            return knit(y == 1 ? cream : blue, x, y, faceShade(face));
        });
        // La punta que cuelga (3x9x1): rayas y flecos abajo
        paintBox(img, 0, 16, 3, 9, 1, (face, x, y, w, h) -> {
            if (face.equals("top") || face.equals("bottom")) {
                return knit(blue, x, y, faceShade(face));
            }
            if (y == h - 1) {
                return x % 2 == 0 ? shade(cream, faceShade(face)) : 0;
            }
            int stripe = y % 3 == 1 ? cream : blue;
            return knit(stripe, x, y, faceShade(face));
        });
        return img;
    }

    // Lino: trama fina, color crudo
    private static int linen(int x, int y, double shade) {
        int base = rgb(226, 214, 186);
        double weave = ((x + y) % 2 == 0) ? 1.02 : 0.97;
        return shade(base, shade * weave * (0.97 + 0.05 * noise(x, y, 101)));
    }

    private static BufferedImage linenShirt() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        int button = rgb(120, 96, 70);
        // Torso (8x12x4): cuello en pico abierto delante, tapeta con botones, bajo algo más oscuro
        paintBox(img, 16, 16, 8, 12, 4, (face, x, y, w, h) -> {
            double s = faceShade(face);
            if (face.equals("front")) {
                // Pico del cuello (se ve la piel)
                if ((y == 0 && (x == 3 || x == 4)) || (y == 1 && (x == 3 || x == 4))) {
                    return 0;
                }
                if (y == 0 && (x == 2 || x == 5)) {
                    return linen(x, y, 1.12);
                }
                if (x == 4 && y >= 2) {
                    return y == 3 || y == 6 || y == 9 ? button : linen(x, y, 0.9);
                }
            }
            if (face.equals("back") && y == 0) {
                return linen(x, y, 1.1);
            }
            if (y == h - 1 && !face.equals("top")) {
                return linen(x, y, s * 0.88);
            }
            return linen(x, y, s);
        });
        // Mangas (4x12x4): hasta el antebrazo, con el puño doblado
        paintBox(img, 40, 16, 4, 12, 4, (face, x, y, w, h) -> {
            double s = faceShade(face);
            if (face.equals("bottom")) {
                return 0;
            }
            if (face.equals("top")) {
                return linen(x, y, s);
            }
            if (y > 8) {
                return 0;
            }
            if (y == 8) {
                return linen(x, y, s * 1.1);
            }
            if (y == 7) {
                return linen(x, y, s * 0.88);
            }
            return linen(x, y, s);
        });
        return img;
    }

    // Tela de los pantalones: sarga marrón (diagonales)
    private static int twill(int x, int y, double shade) {
        int base = rgb(104, 74, 48);
        double diagonal = Math.floorMod(x - y, 3) == 0 ? 1.08 : 0.97;
        return shade(base, shade * diagonal * (0.96 + 0.07 * noise(x, y, 111)));
    }

    private static BufferedImage clothTrousers() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        int belt = rgb(58, 38, 24);
        // Cintura (8x4x4): cinturón de cuero con hebilla de latón delante, y la tela debajo
        paintBox(img, 16, 16, 8, 4, 4, (face, x, y, w, h) -> {
            double s = faceShade(face);
            if (face.equals("top") || face.equals("bottom")) {
                return twill(x, y, s);
            }
            if (y <= 1) {
                if (face.equals("front") && (x == 3 || x == 4)) {
                    return y == 0 ? BRASS_HL : BRASS;
                }
                return shade(belt, s * (y == 0 ? 1.1 : 0.95));
            }
            return twill(x, y, s);
        });
        // Perneras (4x12x4): con un remiendo en la rodilla y el bajo vuelto
        paintBox(img, 0, 16, 4, 12, 4, (face, x, y, w, h) -> {
            double s = faceShade(face);
            if (face.equals("top")) {
                return twill(x, y, s);
            }
            if (face.equals("bottom")) {
                return 0;
            }
            if (face.equals("front") && y >= 6 && y <= 7 && x >= 1 && x <= 2) {
                return shade(rgb(140, 112, 70), s);
            }
            if (y == h - 1) {
                return twill(x, y, s * 1.12);
            }
            return twill(x, y, s);
        });
        return img;
    }

    private static BufferedImage leatherBoots() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        int leather = rgb(120, 76, 44);
        int sole = rgb(46, 32, 22);
        int lace = rgb(214, 196, 150);
        // Botas (4x7x4): caña con la vuelta clara arriba, cordones cruzados delante y suela oscura
        paintBox(img, 0, 16, 4, 7, 4, (face, x, y, w, h) -> {
            double s = faceShade(face);
            if (face.equals("top")) {
                return shade(leather, 0.6);
            }
            if (face.equals("bottom")) {
                return sole;
            }
            if (y == h - 1) {
                return shade(sole, s);
            }
            if (y == 0) {
                return shade(leather, s * 1.3);
            }
            if (face.equals("front") && y >= 1 && y <= 4 && (x == 1 || x == 2) && (x + y) % 2 == 0) {
                return lace;
            }
            return shade(leather, s * (0.92 + 0.12 * noise(x, y + face.length(), 121)) * (y == h - 2 ? 0.85 : 1.0));
        });
        return img;
    }

    // ================================================================ iconos de las prendas y del armario (16x16)
    private static final Map<Character, Integer> ICON_PALETTE = Map.ofEntries(
            Map.entry('k', rgb(40, 26, 14)), Map.entry('Y', rgb(244, 216, 140)), Map.entry('y', rgb(214, 178, 96)),
            Map.entry('s', rgb(166, 130, 62)), Map.entry('R', rgb(196, 58, 50)), Map.entry('r', rgb(140, 36, 36)),
            Map.entry('C', rgb(240, 232, 214)), Map.entry('c', rgb(200, 190, 170)), Map.entry('B', rgb(70, 108, 186)),
            Map.entry('b', rgb(40, 66, 130)), Map.entry('L', rgb(234, 222, 194)), Map.entry('l', rgb(192, 178, 148)),
            Map.entry('o', rgb(120, 96, 70)), Map.entry('G', rgb(74, 140, 70)), Map.entry('g', rgb(40, 90, 46)),
            Map.entry('d', rgb(26, 60, 32)), Map.entry('A', rgb(240, 196, 84)), Map.entry('T', rgb(132, 96, 62)),
            Map.entry('t', rgb(92, 64, 40)), Map.entry('P', rgb(150, 118, 76)), Map.entry('E', rgb(146, 96, 56)),
            Map.entry('e', rgb(100, 64, 36)), Map.entry('n', rgb(50, 34, 22)), Map.entry('W', rgb(132, 86, 52)),
            Map.entry('w', rgb(96, 60, 36)), Map.entry('v', rgb(64, 40, 24)));

    private static final String[] HAT_ICON = {
            "................",
            "................",
            "................",
            "................",
            ".....kkkkkk.....",
            "....kYyYyyYk....",
            "....kyYyyYyk....",
            "....kRRRRRrk....",
            "..kkYyyyyyyykk..",
            ".kYyyYyyyyYyyyk.",
            "kyyYyyyyyyyYyysk",
            ".kssyyyyyyyyssk.",
            "...kkkkkkkkkk...",
            "................",
            "................",
            "................" };

    private static final String[] CAP_ICON = {
            "................",
            ".......kk.......",
            "......kCCk......",
            "......kCck......",
            ".....kkkkkk.....",
            "....kRrRrRrk....",
            "...kRrRrRrRrk...",
            "...kRrRrRrRrk...",
            "..kCcCcCcCcCck..",
            "..kRrRrRrRrRrk..",
            "..kRrRrRrRrRrk..",
            "..kCcCcCcCcCck..",
            "..kCcCcCcCcCck..",
            "..kkkkkkkkkkkk..",
            "................",
            "................" };

    private static final String[] SCARF_ICON = {
            "................",
            "................",
            "...kkkkkkkkkk...",
            "..kBbBbBbBbBbk..",
            "..kCcCcCcCcCck..",
            "..kBbkkkkkkBbk..",
            "..kBbk....kBbk..",
            "..kCck....kCck..",
            "..kBbkkk..kBbk..",
            "...kkBbk..kBbk..",
            ".....kCck.kCck..",
            ".....kBbk.kBbk..",
            ".....kCck.kCck..",
            ".....kBbk.kBbk..",
            ".....kckc.kckc..",
            "................" };

    private static final String[] SHIRT_ICON = {
            "................",
            "................",
            "....kkk..kkk....",
            "..kkLLLkkLLLkk..",
            ".kLLLLLLLLLLLLk.",
            "kLLLLLLoLLLLLLLk",
            "kLlkLLLLLLLLklLk",
            ".kk.kLLoLLLk.kk.",
            "....kLLLLLLk....",
            "....kLLoLLLk....",
            "....kLLLLLLk....",
            "....klLoLLlk....",
            "....kllllllk....",
            ".....kkkkkk.....",
            "................",
            "................" };

    private static final String[] CAPE_ICON = {
            "................",
            "......kkkk......",
            ".....kGGGGk.....",
            "....kGgddgGk....",
            "....kGdddgGk....",
            "...kGGkAAkGGk...",
            "..kGGGgAAgGGGk..",
            "..kGGgGGGGgGGk..",
            ".kGGgGGGGGGgGGk.",
            ".kGGgGGGGGGgGGk.",
            ".kGgGGGGGGGGgGk.",
            "kGGgGGGGGGGGgGGk",
            "kGgGGGGGGGGGGgGk",
            "kggggggggggggggk",
            ".kkkkkkkkkkkkkk.",
            "................" };

    private static final String[] TROUSERS_ICON = {
            "................",
            "...kkkkkkkkkk...",
            "...knnnAAnnnk...",
            "...kTTTTTTTTk...",
            "...kTTTtTTTTk...",
            "...kTTTkTTTTk...",
            "...kTTTkkTTTk...",
            "...kTTk.kTTTk...",
            "...kTTk.kTTk....",
            "...kPTk.kTPk....",
            "...kTTk.kTTk....",
            "...kTTk.kTTk....",
            "...kTTk.kTTk....",
            "...ktTk.ktTk....",
            "...kkkk.kkkk....",
            "................" };

    private static final String[] BOOTS_ICON = {
            "................",
            "................",
            "..kkkk...kkkk...",
            "..kEEk...kEEk...",
            "..keEk...keEk...",
            "..kECk...kECk...",
            "..kEEk...kEEk...",
            "..kCEk...kCEk...",
            "..kEEkk..kEEkk..",
            "..kEEEEk.kEEEEk.",
            ".keEEEEEkkEEEEEk",
            ".keeeeeekkeeeeek",
            ".knnnnnnkknnnnnk",
            "..kkkkkk..kkkkk.",
            "................",
            "................" };

    private static final String[] MANTLE_ICON = {
            "................",
            "......kkkk......",
            ".....kGGGGk.....",
            "....kGgddgGk....",
            "....kGdddgGk....",
            "...kGGkAAkGGk...",
            "..kGGGgAAgGGGk..",
            "..kGGgGGGGgGGk..",
            ".kGGgGGGGGGgGGk.",
            ".kGGgGGGGGGgGGk.",
            ".kGgGGGGGGGGgGk.",
            "kGGgGGGGGGGGgGGk",
            "kGgGGGGGGGGGGgGk",
            "kggdggdggdggdggk",
            ".kkkkkkkkkkkkkk.",
            "................" };

    private static final String[] WARDROBE_ICON = {
            "......kkkk......",
            "..kkkkWWWWkkkk..",
            ".kWWWWWWWWWWWWk.",
            ".kvvvvvvvvvvvvk.",
            "..kWWWWkkWWWWk..",
            "..kWwwWkkWwwWk..",
            "..kWwwWkkWwwWk..",
            "..kWWWAkkAWWWk..",
            "..kWwwWkkWwwWk..",
            "..kWwwWkkWwwWk..",
            "..kWWWWkkWWWWk..",
            "..kvvvvvvvvvvk..",
            "..kWWAWkkWAWWk..",
            "..kvvvvvvvvvvk..",
            "..kvk......kvk..",
            "..kk........kk.." };

    private static void icons() throws IOException {
        save(fromMap(HAT_ICON, ICON_PALETTE), RES + "textures/item/straw_hat.png", 16);
        save(fromMap(CAP_ICON, ICON_PALETTE), RES + "textures/item/wool_cap.png", 16);
        save(fromMap(SCARF_ICON, ICON_PALETTE), RES + "textures/item/wool_scarf.png", 16);
        save(fromMap(SHIRT_ICON, ICON_PALETTE), RES + "textures/item/linen_shirt.png", 16);
        save(fromMap(MANTLE_ICON, ICON_PALETTE), RES + "textures/item/elf_mantle.png", 16);
        save(fromMap(TROUSERS_ICON, ICON_PALETTE), RES + "textures/item/cloth_trousers.png", 16);
        save(fromMap(BOOTS_ICON, ICON_PALETTE), RES + "textures/item/leather_boots.png", 16);
        save(fromMap(WARDROBE_ICON, ICON_PALETTE), RES + "textures/item/wardrobe.png", 16);
        for (String id : new String[] { "straw_hat", "wool_cap", "wool_scarf", "linen_shirt", "elf_mantle", "cloth_trousers",
                "leather_boots" }) {
            write(RES + "models/item/" + id + ".json", itemModel("comfystales:item/" + id, true));
        }
    }

    // ================================================================ datos: loot table, receta y etiqueta de hacha
    private static void data() throws IOException {
        // Solo la mitad de abajo suelta el armario (como las puertas)
        write(DATA + "comfystales/loot_table/blocks/wardrobe.json", """
                {
                  "type": "minecraft:block",
                  "pools": [
                    {
                      "rolls": 1,
                      "bonus_rolls": 0,
                      "entries": [
                        {
                          "type": "minecraft:item",
                          "name": "comfystales:wardrobe",
                          "conditions": [
                            {
                              "condition": "minecraft:block_state_property",
                              "block": "comfystales:wardrobe",
                              "properties": { "half": "lower" }
                            }
                          ]
                        }
                      ],
                      "conditions": [ { "condition": "minecraft:survives_explosion" } ]
                    }
                  ]
                }
                """);
        // Tablas alrededor de un cofre
        write(DATA + "comfystales/recipe/wardrobe.json", """
                {
                  "type": "minecraft:crafting_shaped",
                  "category": "misc",
                  "pattern": [ "PPP", "PCP", "PPP" ],
                  "key": {
                    "P": { "tag": "minecraft:planks" },
                    "C": { "item": "minecraft:chest" }
                  },
                  "result": { "id": "comfystales:wardrobe", "count": 1 }
                }
                """);
        write(DATA + "minecraft/tags/block/mineable/axe.json", """
                {
                  "replace": false,
                  "values": [ "comfystales:wardrobe" ]
                }
                """);
    }
}
