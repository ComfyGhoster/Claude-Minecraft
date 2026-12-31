import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;

// Genera el arte del HUD de Comfy's HUD (textures/gui/hud) en pixel art, con la MADERA VIVA del título de Comfy's Tales
// (GenerarTitulo.java): madera con vetas y volumen, enredaderas, hojas y raíces, contorno oscuro.
// - Orbes: aro de madera con cristal oscuro; cada uno en dos capas: el fondo del cristal (*_back: también es la máscara por donde
//   va el líquido) y el marco (*_frame: la madera, el borde del cristal y sus brillos, que van por encima del líquido)
//   orb_life (vida), orb_small (armadura y maná), orb_side_left / orb_side_right (frío y calor, a los lados de la hotbar)
// - apple: la manzana del hambre, con su rabito y su hoja
// - hotbar: la viga con las 9 casillas talladas, la ranura de la experiencia, la enredadera de arriba y las raíces de abajo
// - slot_selected (el marco del hueco elegido), slot_offhand (la mano izquierda), leaf (las hojas que brotan con la experiencia),
//   log_portrait (la rama bajo el retrato)
// - liquid_*: los líquidos marmolados (32x32, se repiten sin cortes) que fluyen dentro de los orbes
// Uso: java herramientas/GenerarHud.java <carpeta textures/gui/hud>
public class GenerarHud {
    private static final int[] RAMP = { 0x2E1A0E, 0x46291A, 0x603A22, 0x7E4E2D, 0x9E6A3E, 0xC4925A };
    private static final int OUTLINE = 0x1C110A;
    private static final int RIM = 0x150D07;
    private static final int VINE = 0x3F7F30;
    private static final int VINE_LIGHT = 0x5C9F3E;
    private static final int LEAF_DARK = 0x2F6B2A;
    private static final int LEAF_MID = 0x4E9A3A;
    private static final int LEAF_LIGHT = 0x84C653;
    private static final int MOSS = 0x6A9A3C;

    private static File dir;

    public static void main(String[] args) throws Exception {
        dir = new File(args[0]);
        dir.mkdirs();
        orb("orb_life", 46, 14.0, 4.0, 3, new double[][] { { 105, 235 } }, new double[] { -95, -60 });
        orb("orb_small", 28, 7.0, 3.0, 7, new double[][] { { 20, 110 } }, new double[] { -120 });
        orb("orb_side_left", 40, 11.0, 4.0, 11, new double[][] { { 115, 250 } }, new double[] { -110 });
        orb("orb_side_right", 40, 11.0, 4.0, 13, new double[][] { { -70, 65 } }, new double[] { -70 });
        apple();
        shirt();
        icons();
        hotbar();
        xpBar("xp_bar_short", 126, new int[] { 16, 44, 88, 110 });
        bar("bar_mana", IRON, MANA_ICON, 0x2A5FD0);
        bar("bar_heat", GOLD, HEAT_ICON, 0xE0601A);
        bar("bar_cold", FROST, COLD_ICON, 0x58B2D6);
        bar("bar_mount", GOLD, MOUNT_ICON, 0xA81C22);
        selected();
        offhand();
        freeHand();
        leaf();
        logPortrait();
        inventory();
        liquid("liquid_red", new int[] { 0x4A0B10, 0x7A1018, 0xA81C22, 0xD03A33, 0xF07A60 }, 1);
        liquid("liquid_blue", new int[] { 0x0B1F5A, 0x16399A, 0x2A5FD0, 0x4E8EF0, 0x9CCBFF }, 2);
        liquid("liquid_steel", new int[] { 0x2E333C, 0x4A515E, 0x6C7584, 0x98A2B0, 0xD2DAE4 }, 3);
        liquid("liquid_ice", new int[] { 0x1B4E6E, 0x2E7FA8, 0x58B2D6, 0x95DCF0, 0xE2F8FF }, 4);
        liquid("liquid_fire", new int[] { 0x6A1606, 0xA8300A, 0xE0601A, 0xF5A030, 0xFFE07A }, 5);
        liquid("liquid_amber", new int[] { 0x5A2E08, 0x8A4A10, 0xB8701E, 0xDA9A38, 0xF6CE70 }, 6);
        liquid("liquid_gold", new int[] { 0x6A4A08, 0xA07A12, 0xD8AE2A, 0xF2D25A, 0xFFF2A8 }, 7);
        liquid("liquid_poison", new int[] { 0x1E3A0E, 0x2F5E16, 0x4C8A22, 0x7AB83A, 0xB8E870 }, 8);
        liquid("liquid_wither", new int[] { 0x0E0C10, 0x1E1A22, 0x2E2834, 0x46404E, 0x6E6878 }, 9);
        liquid("liquid_wool", new int[] { 0x6A4A3A, 0x9A6E52, 0xC89A72, 0xE6C09A, 0xFBE6CC }, 11);
        liquid("liquid_frost", new int[] { 0x5A7A98, 0x7FA4C4, 0xA8CCE6, 0xCDE6F6, 0xF2FAFF }, 10);
        System.out.println("ok");
    }

    // ================================================================ orbes

    // Un orbe: cristal de radio rGlass rodeado de un aro de madera de grosor "thick", con una enredadera en los arcos "vines" (grados:
    // 0 a la derecha, 90 abajo) y ramitas con hojas en los ángulos "twigs"
    private static void orb(String name, int size, double rGlass, double thick, int seed, double[][] vines, double[] twigs)
            throws Exception {
        Canvas frame = new Canvas(size, size);
        Canvas back = new Canvas(size, size);
        double c = size / 2.0;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double dx = x + 0.5 - c;
                double dy = y + 0.5 - c;
                double d = Math.hypot(dx, dy);
                double a = Math.toDegrees(Math.atan2(dy, dx));
                if (d <= rGlass - 0.9) {
                    back.set(x, y, glass(dx, dy, d, rGlass));
                    frame.setA(x, y, highlight(dx, dy, d, a, rGlass));
                } else if (d <= rGlass) {
                    frame.set(x, y, RIM);
                } else if (d <= rGlass + thick) {
                    frame.set(x, y, ringWood(dx, dy, d, a, rGlass, thick, seed));
                }
            }
        }
        // La enredadera que se enrosca al aro, con hojas donde sale por fuera
        for (double[] arc : vines) {
            for (double ang = arc[0]; ang <= arc[1]; ang += 1.5) {
                double wave = Math.sin(Math.toRadians(ang) * (rGlass > 10 ? 9 : 6));
                double rv = rGlass + thick / 2.0 + (thick / 2.0 + 0.6) * wave;
                if (rv < rGlass + 0.6) {
                    continue;
                }
                int px = (int) Math.floor(c + rv * Math.cos(Math.toRadians(ang)));
                int py = (int) Math.floor(c + rv * Math.sin(Math.toRadians(ang)));
                frame.set(px, py, (px + py) % 3 == 0 ? VINE_LIGHT : VINE);
                if (wave > 0.97 && hash((int) ang, seed, 3) < 0.8) {
                    leafOut(frame, c, c, rv + 1.0, ang);
                }
            }
        }
        // Ramitas con hojas
        for (double ang : twigs) {
            double cos = Math.cos(Math.toRadians(ang));
            double sin = Math.sin(Math.toRadians(ang));
            for (double r = rGlass + thick; r <= rGlass + thick + 2.6; r += 0.5) {
                frame.set((int) Math.floor(c + r * cos), (int) Math.floor(c + r * sin), RAMP[3]);
            }
            leafOut(frame, c, c, rGlass + thick + 2.6, ang - 18);
            leafOut(frame, c, c, rGlass + thick + 2.2, ang + 22);
        }
        frame.outline((x, y) -> Math.hypot(x + 0.5 - c, y + 0.5 - c) > rGlass);
        frame.save(name + "_frame");
        if (name.equals("orb_side_left")) {
            back.save("orb_side_back");
        } else if (!name.equals("orb_side_right")) {
            back.save(name + "_back");
        }
    }

    // El cristal vacío: oscuro, más aún hacia el borde, con un tinte algo más claro arriba a la izquierda
    private static int glass(double dx, double dy, double d, double r) {
        int c = mix(0x16222A, 0x04070A, Math.pow(d / r, 2.5));
        if (dx + dy < -r * 0.55) {
            c = mix(c, 0x24384A, 0.25);
        }
        return (0xE6 << 24) | c;
    }

    // Los brillos del cristal (por encima del líquido): un arco claro arriba a la izquierda, un puntito y un reflejo tenue abajo
    private static int highlight(double dx, double dy, double d, double a, double r) {
        double arc = r > 10 ? 1.3 : 0.8;
        if (d >= r - 2.0 - arc && d <= r - 2.0 && a >= -168 && a <= -102) {
            return 0xB4FFFFFF;
        }
        if (Math.hypot(dx + r * 0.42, dy + r * 0.42) <= Math.max(0.8, r * 0.09)) {
            return 0xE0FFFFFF;
        }
        if (d >= r - 2.4 && d <= r - 1.5 && a >= 25 && a <= 70) {
            return 0x50FFFFFF;
        }
        return 0;
    }

    // La madera del aro: redondeada (luz arriba a la izquierda), con vetas a lo largo del aro y motas
    private static int ringWood(double dx, double dy, double d, double a, double rGlass, double thick, int seed) {
        double u = (d - rGlass) / thick;
        double s = 2.0 * u - 1.0;
        double nl = (dx / d) * -0.707 + (dy / d) * -0.707;
        double light = s * nl * 1.1 + (1.0 - s * s) * 0.55 - 0.15;
        int index = (int) Math.round(2.6 + light * 2.2);
        double along = d * 1.1 + 1.3 * noise(a / 360.0 * 22.0, seed);
        if (Math.floorMod((int) Math.floor(along), 3) == 0) {
            index--;
        }
        if (hash((int) Math.round(a * 3), (int) Math.round(d * 4), seed) < 0.05) {
            index++;
        }
        return RAMP[clamp(index, 0, RAMP.length - 1)];
    }

    // Una hoja que sale hacia fuera desde el punto a radio r y ángulo ang
    private static void leafOut(Canvas f, double cx, double cy, double r, double ang) {
        double cos = Math.cos(Math.toRadians(ang));
        double sin = Math.sin(Math.toRadians(ang));
        double tx = -sin;
        double ty = cos;
        f.set((int) Math.floor(cx + r * cos), (int) Math.floor(cy + r * sin), LEAF_DARK);
        f.set((int) Math.floor(cx + (r + 1) * cos), (int) Math.floor(cy + (r + 1) * sin), LEAF_MID);
        f.set((int) Math.floor(cx + (r + 1) * cos + tx), (int) Math.floor(cy + (r + 1) * sin + ty), LEAF_LIGHT);
        f.set((int) Math.floor(cx + (r + 2) * cos + tx), (int) Math.floor(cy + (r + 2) * sin + ty), LEAF_LIGHT);
        f.set((int) Math.floor(cx + (r + 2) * cos), (int) Math.floor(cy + (r + 2) * sin), LEAF_MID);
    }

    // ================================================================ la manzana (el hambre)

    // El cristal con forma de manzana: dos lóbulos (con el hoyuelo de arriba y de abajo donde se juntan)
    private static boolean appleWindow(int x, int y) {
        double px = x + 0.5;
        double py = y + 0.5;
        double left = sq((px - 13.5) / 8.5) + sq((py - 21.5) / 9.0);
        double right = sq((px - 22.5) / 8.5) + sq((py - 21.5) / 9.0);
        return left <= 1.0 || right <= 1.0;
    }

    // 36 x 36: la manzana de cristal con su aro de madera, el rabito (una ramita que sale del hoyuelo) y una hoja grande
    private static void apple() throws Exception {
        int w = 36;
        int h = 36;
        Canvas frame = new Canvas(w, h);
        Canvas back = new Canvas(w, h);
        double thick = 3.2;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (appleWindow(x, y)) {
                    boolean edge = !appleWindow(x + 1, y) || !appleWindow(x - 1, y) || !appleWindow(x, y + 1) || !appleWindow(x, y - 1);
                    if (edge) {
                        frame.set(x, y, RIM);
                    } else {
                        double d = Math.hypot(x + 0.5 - 18.0, y + 0.5 - 21.5);
                        back.set(x, y, glass(x + 0.5 - 18.0, y + 0.5 - 21.5, d * 0.85, 10.5));
                    }
                    continue;
                }
                // Distancia a la ventana (y desde dónde): para el grosor y la luz de la madera
                double best = 99;
                double nx = 0;
                double ny = 0;
                for (int yy = Math.max(0, y - 4); yy <= Math.min(h - 1, y + 4); yy++) {
                    for (int xx = Math.max(0, x - 4); xx <= Math.min(w - 1, x + 4); xx++) {
                        if (appleWindow(xx, yy)) {
                            double d = Math.hypot(x - xx, y - yy);
                            if (d < best) {
                                best = d;
                                nx = x - xx;
                                ny = y - yy;
                            }
                        }
                    }
                }
                if (best <= thick) {
                    double d = Math.max(0.5, best);
                    double s = 2.0 * (d / thick) - 1.0;
                    double nl = (nx / d) * -0.707 + (ny / d) * -0.707;
                    double light = s * nl * 1.1 + (1.0 - s * s) * 0.55 - 0.15;
                    int index = (int) Math.round(2.6 + light * 2.2);
                    double a = Math.toDegrees(Math.atan2(y + 0.5 - 21.5, x + 0.5 - 18.0));
                    if (Math.floorMod((int) Math.floor(Math.hypot(x + 0.5 - 18.0, y + 0.5 - 21.5) * 1.1 + 1.3 * noise(a / 360.0 * 20.0, 21)), 3) == 0) {
                        index--;
                    }
                    if (hash(x, y, 22) < 0.05) {
                        index++;
                    }
                    frame.set(x, y, RAMP[clamp(index, 0, 5)]);
                }
            }
        }
        // Brillos del cristal: un arco arriba a la izquierda del lóbulo izquierdo y un puntito
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (back.alpha(x, y) > 0) {
                    double e = sq((x + 0.5 - 13.5) / 8.5) + sq((y + 0.5 - 21.5) / 9.0);
                    if (e > 0.5 && e < 0.72 && x < 13 && y < 21) {
                        frame.setA(x, y, 0xA8FFFFFF);
                    }
                }
            }
        }
        frame.setA(9, 18, 0xE0FFFFFF);
        // El rabito: una ramita de 2 px que sale del hoyuelo y se curva un poco a la derecha
        int[][] stem = { { 17, 12 }, { 17, 11 }, { 17, 10 }, { 18, 9 }, { 18, 8 }, { 18, 7 }, { 19, 6 }, { 19, 5 } };
        for (int[] p : stem) {
            frame.set(p[0], p[1], RAMP[2]);
            frame.set(p[0] + 1, p[1], p[1] < 9 ? RAMP[4] : RAMP[3]);
        }
        // La hoja: sale del rabito hacia la derecha, con su nervio
        for (int y = 0; y < 12; y++) {
            for (int x = 20; x < 34; x++) {
                // Una hoja alargada inclinada (de (20,8) a (32,3)): elipse girada
                double u = (x + 0.5 - 26.0) * 0.92 + (y + 0.5 - 5.5) * -0.39;
                double v = (x + 0.5 - 26.0) * 0.39 + (y + 0.5 - 5.5) * 0.92;
                double e = sq(u / 6.5) + sq(v / 2.6);
                if (e <= 1.0) {
                    int c = v < -0.6 ? LEAF_LIGHT : v > 0.9 ? LEAF_DARK : LEAF_MID;
                    if (Math.abs(v) < 0.5 && u > -5.0) {
                        c = 0xA6D86A;
                    }
                    frame.set(x, y, c);
                }
            }
        }
        frame.outline((x, y) -> !appleWindow(x, y));
        frame.save("apple_frame");
        back.save("apple_back");
    }

    // ================================================================ la camiseta (el abrigo de la ropa)

    // El cristal con forma de camiseta: el cuerpo, los hombros, las dos mangas inclinadas y el hueco del cuello
    private static boolean shirtWindow(int x, int y) {
        double px = x + 0.5;
        double py = y + 0.5;
        boolean body = px >= 10.0 && px <= 22.0 && py >= 8.0 && py <= 25.5;
        boolean shoulders = px >= 7.0 && px <= 25.0 && py >= 7.0 && py <= 11.0;
        boolean sleeves = segDist(px, py, 9.0, 9.5, 4.5, 14.0) <= 2.7 || segDist(px, py, 23.0, 9.5, 27.5, 14.0) <= 2.7;
        boolean neck = Math.hypot(px - 16.0, py - 6.0) <= 3.4;
        return (body || shoulders || sleeves) && !neck;
    }

    // 32 x 30: la camiseta de cristal con su marco de madera y un brote en el cuello
    private static void shirt() throws Exception {
        int w = 32;
        int h = 30;
        Canvas frame = new Canvas(w, h);
        Canvas back = new Canvas(w, h);
        double thick = 2.6;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (shirtWindow(x, y)) {
                    boolean edge = !shirtWindow(x + 1, y) || !shirtWindow(x - 1, y) || !shirtWindow(x, y + 1) || !shirtWindow(x, y - 1);
                    if (edge) {
                        frame.set(x, y, RIM);
                    } else {
                        double d = Math.hypot(x + 0.5 - 16.0, y + 0.5 - 16.0);
                        back.set(x, y, glass(x + 0.5 - 16.0, y + 0.5 - 16.0, d * 0.8, 10.0));
                    }
                    continue;
                }
                double best = 99;
                double nx = 0;
                double ny = 0;
                for (int yy = Math.max(0, y - 3); yy <= Math.min(h - 1, y + 3); yy++) {
                    for (int xx = Math.max(0, x - 3); xx <= Math.min(w - 1, x + 3); xx++) {
                        if (shirtWindow(xx, yy)) {
                            double d = Math.hypot(x - xx, y - yy);
                            if (d < best) {
                                best = d;
                                nx = x - xx;
                                ny = y - yy;
                            }
                        }
                    }
                }
                if (best <= thick) {
                    double d = Math.max(0.5, best);
                    double s = 2.0 * (d / thick) - 1.0;
                    double nl = (nx / d) * -0.707 + (ny / d) * -0.707;
                    double light = s * nl * 1.1 + (1.0 - s * s) * 0.55 - 0.15;
                    int index = (int) Math.round(2.6 + light * 2.2);
                    if (hash(x, y, 51) < 0.06) {
                        index++;
                    }
                    frame.set(x, y, RAMP[clamp(index, 0, 5)]);
                }
            }
        }
        // Brillo del cristal (arriba a la izquierda del cuerpo) y un brote verde en el cuello
        for (int y = 9; y < 15; y++) {
            frame.setA(12, y, 0xA0FFFFFF);
        }
        frame.setA(13, 9, 0xA0FFFFFF);
        frame.setA(6, 12, 0x90FFFFFF);
        frame.set(18, 2, LEAF_MID);
        frame.set(19, 1, LEAF_LIGHT);
        frame.set(20, 1, LEAF_LIGHT);
        frame.set(19, 2, LEAF_DARK);
        frame.outline((x, y) -> !shirtWindow(x, y));
        frame.save("shirt_frame");
        back.save("shirt_back");
    }

    // ================================================================ los iconos de los huecos vacíos

    // Siluetas RELLENAS de un solo color oscuro (16 x 16) para los huecos vacíos del inventario: la armadura (casco, peto, perneras, botas
    // y el escudo de la mano izquierda) y la ropa de Comfy's Tales (sombrero, bufanda, camiseta, capa, pantalón y zapato)
    private static final int ICON_COLOR = 0x4E3826;
    private static final String[][] ICONS = {
            { "icon_helmet",
                    "................",
                    "................",
                    "................",
                    ".....######.....",
                    "....########....",
                    "...##########...",
                    "...##########...",
                    "...##########...",
                    "...###....###...",
                    "...##......##...",
                    "...##......##...",
                    "...##......##...",
                    "....#......#....",
                    "................",
                    "................",
                    "................" },
            { "icon_chestplate",
                    "................",
                    "................",
                    "...###....###...",
                    "..####....####..",
                    "..############..",
                    "..############..",
                    "...##########...",
                    "....########....",
                    "....########....",
                    "....########....",
                    "....########....",
                    "....########....",
                    "....########....",
                    "....###..###....",
                    "................",
                    "................" },
            { "icon_leggings",
                    "................",
                    "................",
                    "....########....",
                    "....########....",
                    "....########....",
                    "....###..###....",
                    "....###..###....",
                    "....###..###....",
                    "....###..###....",
                    "....###..###....",
                    "....###..###....",
                    "....###..###....",
                    "....###..###....",
                    "................",
                    "................",
                    "................" },
            { "icon_boots",
                    "................",
                    "................",
                    "................",
                    "................",
                    "...###....###...",
                    "...###....###...",
                    "...###....###...",
                    "...###....###...",
                    "...###....###...",
                    "...###....###...",
                    "...####...####..",
                    "..#####..#####..",
                    "..#####..#####..",
                    "................",
                    "................",
                    "................" },
            { "icon_shield",
                    "................",
                    "................",
                    "...##########...",
                    "...##########...",
                    "...##########...",
                    "...##########...",
                    "...##########...",
                    "...##########...",
                    "....########....",
                    "....########....",
                    ".....######.....",
                    "......####......",
                    ".......##.......",
                    "................",
                    "................",
                    "................" },
            { "icon_hat",
                    "................",
                    "................",
                    "................",
                    "................",
                    "......####......",
                    ".....######.....",
                    ".....######.....",
                    ".....######.....",
                    ".....######.....",
                    "...##########...",
                    ".##############.",
                    "..############..",
                    "................",
                    "................",
                    "................",
                    "................" },
            { "icon_scarf",
                    "................",
                    "................",
                    "................",
                    "....########....",
                    "...##########...",
                    "...##......##...",
                    "...##########...",
                    "....########....",
                    ".........###....",
                    ".........###....",
                    ".........###....",
                    ".........###....",
                    ".........#.#....",
                    "................",
                    "................",
                    "................" },
            { "icon_shirt",
                    "................",
                    "................",
                    "....###..###....",
                    "..############..",
                    ".##############.",
                    ".###.######.###.",
                    ".##..######..##.",
                    ".....######.....",
                    ".....######.....",
                    ".....######.....",
                    ".....######.....",
                    ".....######.....",
                    ".....######.....",
                    "................",
                    "................",
                    "................" },
            { "icon_cape",
                    "................",
                    "................",
                    "....########....",
                    "....########....",
                    "...##########...",
                    "...##########...",
                    "..############..",
                    "..############..",
                    "..############..",
                    ".##############.",
                    ".##############.",
                    ".##############.",
                    ".###.######.###.",
                    "................",
                    "................",
                    "................" },
            { "icon_trousers",
                    "................",
                    "................",
                    "...##########...",
                    "...##########...",
                    "...##########...",
                    "...####..####...",
                    "...####..####...",
                    "...####..####...",
                    "...####..####...",
                    "...####..####...",
                    "...####..####...",
                    "...####..####...",
                    "...####..####...",
                    "................",
                    "................",
                    "................" },
            { "icon_shoe",
                    "................",
                    "................",
                    "................",
                    "................",
                    "................",
                    "....####........",
                    "....####........",
                    "....####........",
                    "....####........",
                    "....#######.....",
                    "....#########...",
                    "...###########..",
                    "...###########..",
                    "................",
                    "................",
                    "................" } };

    private static void icons() throws Exception {
        // La camiseta del abrigo del inventario (32 x 30): la misma forma de camiseta, rellena de un solo color y un píxel más gruesa
        Canvas warmth = new Canvas(32, 30);
        for (int y = 0; y < 30; y++) {
            for (int x = 0; x < 32; x++) {
                boolean near = false;
                for (int dy = -1; dy <= 1 && !near; dy++) {
                    for (int dx = -1; dx <= 1 && !near; dx++) {
                        near = shirtWindow(x + dx, y + dy);
                    }
                }
                if (near) {
                    warmth.set(x, y, ICON_COLOR);
                }
            }
        }
        warmth.save("icon_warmth");
        for (String[] icon : ICONS) {
            Canvas c = new Canvas(16, 16);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    if (icon[y + 1].charAt(x) == '#') {
                        c.set(x, y, ICON_COLOR);
                    }
                }
            }
            c.save(icon[0]);
        }
    }

    // La barra de la EXPERIENCIA (w x 10), que sostiene el retrato: una rama con un tubo de cristal en medio (3 de alto, de x 4 a w - 5 y
    // en las filas 4-6) que el juego llena de savia verde; nudos redondos en las puntas y unas hojitas encima
    private static void xpBar(String name, int w, int[] leaves) throws Exception {
        int h = 10;
        Canvas c = new Canvas(w, h);
        for (int y = 2; y <= 8; y++) {
            for (int x = 1; x < w - 1; x++) {
                boolean cap = x < 4 || x > w - 5;
                // Las puntas redondeadas
                if (cap && (y == 2 || y == 8) && (x < 2 || x > w - 3)) {
                    continue;
                }
                if (!cap && y >= 4 && y <= 6) {
                    // El tubo de cristal (vacío): oscuro, con un brillo arriba
                    c.set(x, y, y == 4 ? 0x24343C : 0x0E1418);
                    continue;
                }
                int index;
                if (cap) {
                    index = x < 4 ? (x == 1 ? 2 : 4) : (x == w - 2 ? 1 : 2);
                    if (y == 2) {
                        index++;
                    }
                } else {
                    index = y == 2 ? 5 : y == 3 ? 3 : y == 7 ? 2 : 1;
                    if (noise(x * 0.3 + y * 4.0, 60) > 0.6) {
                        index--;
                    }
                }
                c.set(x, y, RAMP[clamp(index, 0, 5)]);
            }
        }
        // Hojitas sobre la rama
        for (int x : leaves) {
            c.set(x, 1, LEAF_MID);
            c.set(x + 1, 0, LEAF_LIGHT);
            c.set(x - 1, 1, LEAF_DARK);
        }
        c.outline((x, y) -> true);
        c.save(name);
    }

    // ================================================================ las barras del retrato

    private static final int[] GOLD = { 0x3A200C, 0x6A4214, 0x96641E, 0xC08C30, 0xE8BC58, 0xFFEBA8 };
    private static final int[] FROST = { 0x223848, 0x3E6078, 0x6490AC, 0x94C0D6, 0xC8E8F4, 0xFFFFFF };
    // Los dibujos de los medallones (9 x 9): 1 oscuro, 2 medio, 3 claro, 4 blanco
    private static final String[] MANA_ICON = { "....4....", "....3....", "...343...", ".2334332.", "433444334", ".2334332.", "...343...", "....3....",
            "....4...." };
    private static final String[] HEAT_ICON = { "....2....", "...22....", "...232.2.", ".2.2332..", ".2233322.", "223344322", "223444322", ".2234432.",
            "..22222.." };
    private static final String[] COLD_ICON = { "....4....", ".3..3..3.", "..3.4.3..", "...343...", "434444434", "...343...", "..3.4.3..", ".3..3..3.",
            "....4...." };
    // (una herradura)
    private static final String[] MOUNT_ICON = { "..33333..", ".3322233.", "332...233", "32.....23", "32.....23", "332...233", ".32...23.", "332...233",
            "222...222" };

    // Una barra (58 x 15) para el lado del muñeco: un medallón redondo de metal con su dibujo y un tubo de cristal enmarcado en madera
    // que termina en punta de metal. El líquido va de x 14 a 53 (40 de largo) en las filas 6 a 9
    private static void bar(String name, int[] metal, String[] icon, int tint) throws Exception {
        Canvas c = new Canvas(58, 15);
        for (int x = 11; x < 56; x++) {
            for (int y = 4; y <= 11; y++) {
                if (x == 55 && (y < 6 || y > 9) || x == 54 && (y == 4 || y == 11)) {
                    continue;
                }
                if (x >= 14 && x < 54 && y >= 6 && y <= 9) {
                    // El tubo vacío, con un poco del color de su líquido
                    c.set(x, y, mix(y == 6 ? 0x0A0C10 : 0x15181E, tint, y == 9 ? 0.26 : 0.14));
                } else if (x >= 53) {
                    c.set(x, y, metal[clamp(y <= 5 ? 5 : y <= 7 ? 4 : y <= 9 ? 3 : 1, 0, 5)]);
                } else if (y == 5 || y == 10) {
                    c.set(x, y, metal[y == 5 ? 3 : 1]);
                } else {
                    int index = (y == 4 ? 4 : 2) - (noise(x * 0.4 + y * 3.0, 70) > 0.6 ? 1 : 0);
                    c.set(x, y, RAMP[index]);
                }
            }
        }
        // El medallón, con centro en (7,5, 7,5)
        for (int y = 0; y < 15; y++) {
            for (int x = 0; x < 15; x++) {
                double dx = x + 0.5 - 7.5;
                double dy = y + 0.5 - 7.5;
                double d = Math.hypot(dx, dy);
                if (d > 6.6) {
                    continue;
                }
                if (d > 5.2) {
                    double light = -(dx * 0.7 + dy * 0.75) / d;
                    c.set(x, y, metal[clamp((int) Math.round(2.9 + light * 2.3), 0, 5)]);
                } else {
                    c.set(x, y, mix(0x12131A, tint, d < 3.5 ? 0.34 : 0.16));
                }
            }
        }
        for (int y = 0; y < 9; y++) {
            for (int x = 0; x < 9; x++) {
                char k = icon[y].charAt(x);
                if (k != '.' && Math.hypot(x - 4, y - 4) < 5.0) {
                    c.set(x + 3, y + 3, k == '4' ? 0xFFFFFF : k == '3' ? mix(tint, 0xFFFFFF, 0.55) : mix(tint, 0xFFFFFF, 0.12));
                }
            }
        }
        // Un brote en la junta
        c.set(15, 3, LEAF_MID);
        c.set(16, 2, LEAF_LIGHT);
        c.set(14, 2, LEAF_LIGHT);
        c.set(47, 12, LEAF_MID);
        c.set(48, 13, LEAF_LIGHT);
        c.outline((x, y) -> true);
        c.save(name);
    }

    // ================================================================ la hotbar

    // 202 x 39: arriba 4 filas para hojas; la viga de arriba en las filas 4-8; el marco de hierro en 9-28 con las casillas (18x18, cada 20)
    // en las filas 10-27 desde x 12; la viga de abajo en 29-31; las raíces en 32-38
    private static final int[] IRON = { 0x23262B, 0x3B4046, 0x5A6168, 0x838B92, 0xB3BBC0, 0xE3E9EA };

    private static void hotbar() throws Exception {
        int w = 202;
        int h = 39;
        Canvas c = new Canvas(w, h);
        // Las dos vigas de madera, entre los troncos de los extremos
        int[] top = { 5, 4, 3, 2, 1 };
        int[] bottom = { 3, 2, 1 };
        for (int x = 6; x < w - 6; x++) {
            for (int y = 4; y <= 8; y++) {
                int index = top[y - 4] - (noise(x * 0.31 + y * 5.0, 1) > 0.55 ? 1 : 0) + (hash(x, y, 4) < 0.04 ? 1 : 0);
                c.set(x, y, RAMP[clamp(index, 0, 5)]);
            }
            for (int y = 29; y <= 31; y++) {
                int index = bottom[y - 29] - (noise(x * 0.29 + y * 7.0, 2) > 0.6 ? 1 : 0) + (hash(x, y, 4) < 0.06 ? 1 : 0);
                c.set(x, y, RAMP[clamp(index, 0, 5)]);
            }
        }
        // El marco de hierro de los huecos: un listón con luz arriba, postes de dos píxeles y el cristal oscuro (se ve algo a través)
        for (int y = 9; y <= 28; y++) {
            for (int x = 10; x < w - 10; x++) {
                int sx = x - 12;
                int slot = Math.floorMod(sx, 20);
                if (y > 9 && y < 28 && sx >= 0 && sx < 178 && slot < 18) {
                    c.setA(x, y, pane(slot, y - 10));
                    continue;
                }
                int index = y == 9 ? 4 : y == 28 ? 2 : slot == 18 ? 4 : 2;
                double wear = hash(x, y, 21);
                if (wear < 0.10) {
                    index--;
                } else if (wear > 0.93) {
                    index++;
                }
                c.set(x, y, IRON[clamp(index, 0, 5)]);
            }
        }
        // Remaches donde se cruzan los postes
        for (int i = 0; i <= 9; i++) {
            int x = 10 + i * 20;
            for (int y : new int[] { 9, 28 }) {
                c.set(x, y, IRON[5]);
                c.set(x + 1, y, IRON[3]);
            }
        }
        // Los extremos: un tronco retorcido que abraza la barra, con un gancho arriba y raíces que se abren abajo
        for (int side = 0; side < 2; side++) {
            root(c, side == 1, new double[][] { { 8, 3, 2.6 }, { 5.5, 9, 3.0 }, { 7, 16, 2.7 }, { 5, 23, 3.0 }, { 7.5, 31, 3.2 } });
            root(c, side == 1, new double[][] { { 7, 5, 2.2 }, { 4, 2.5, 1.6 }, { 1.6, 4, 1.2 }, { 2, 6.5, 0.8 } });
            root(c, side == 1, new double[][] { { 6, 28, 2.2 }, { 3.5, 32, 1.7 }, { 1.4, 34.5, 1.1 }, { 1.2, 37, 0.7 } });
            root(c, side == 1, new double[][] { { 7.5, 30, 2.2 }, { 9, 34, 1.5 }, { 7.5, 37.5, 0.8 } });
            root(c, side == 1, new double[][] { { 8, 31, 1.8 }, { 14, 32.5, 1.3 }, { 18, 35.5, 0.8 } });
        }
        // La enredadera: sube por los troncos y corre por la viga de arriba, con hojas y alguna flor
        int prevY = 4;
        for (int x = 3; x < w - 3; x++) {
            double wave = Math.sin(x * 0.19 + 0.8) + 0.5 * Math.sin(x * 0.053 + 2.0);
            int y = wave > 0.6 ? 2 : wave > -0.3 ? 3 : 4;
            for (int yy = Math.min(y, prevY); yy <= Math.max(y, prevY); yy++) {
                c.set(x, yy, (x + yy) % 3 == 0 ? VINE_LIGHT : VINE);
            }
            prevY = y;
            if (hash(x, 4, 5) < 0.3) {
                c.set(x, 5, MOSS);
            }
        }
        for (int x = 8; x < w - 8; x += 11) {
            int lx = x + (int) (hash(x, 1, 15) * 5) - 2;
            int d = hash(x, 2, 16) < 0.5 ? 1 : -1;
            c.set(lx, 2, LEAF_DARK);
            c.set(lx + d, 1, LEAF_MID);
            c.set(lx + 2 * d, 1, LEAF_LIGHT);
            c.set(lx + 2 * d, 0, LEAF_LIGHT);
            c.set(lx - d, 1, LEAF_MID);
            c.set(lx - d, 0, LEAF_LIGHT);
            if (hash(x, 3, 17) < 0.2) {
                int fx = lx + 3 * d;
                c.set(fx, 1, 0xF2C94C);
                c.set(fx - 1, 1, 0xF4A6C8);
                c.set(fx + 1, 1, 0xF4A6C8);
                c.set(fx, 0, 0xFFD7E8);
            }
        }
        for (int[] leaf : new int[][] { { 3, 12, -1 }, { 8, 20, 1 }, { 3, 26, -1 }, { 198, 14, 1 }, { 193, 22, -1 }, { 198, 27, 1 } }) {
            c.set(leaf[0], leaf[1], VINE);
            c.set(leaf[0] + leaf[2], leaf[1] - 1, LEAF_MID);
            c.set(leaf[0] + 2 * leaf[2], leaf[1] - 1, LEAF_LIGHT);
            c.set(leaf[0] + leaf[2], leaf[1] - 2, LEAF_LIGHT);
        }
        // Raicillas y hiedra que cuelgan de la viga de abajo
        int k = 0;
        for (int x = 24; x < w - 22; x += 9 + (int) (hash(x, 34, 9) * 9)) {
            int rx = x;
            int length = 2 + (int) (hash(x, 33, 6) * 4);
            for (int y = 32; y < 32 + length; y++) {
                if (k % 3 == 1) {
                    c.set(rx, y, y % 2 == 0 ? VINE : VINE_LIGHT);
                    if (y % 2 == 1) {
                        int d = y % 4 == 1 ? 1 : -1;
                        c.set(rx + d, y, LEAF_MID);
                        c.set(rx + 2 * d, y, LEAF_LIGHT);
                    }
                } else {
                    c.set(rx, y, y < 34 ? RAMP[2] : RAMP[1]);
                    if (y == 32) {
                        c.set(rx + 1, y, RAMP[1]);
                    }
                    if (hash(rx, y, 7) < 0.4) {
                        rx += hash(rx, y, 8) < 0.5 ? -1 : 1;
                    }
                }
            }
            k++;
        }
        c.outline((px, py) -> true);
        c.save("hotbar");
    }

    // Una raíz gruesa por una lista de puntos {x, y, radio}, redondeada (luz arriba a la izquierda) y con vetas a lo largo
    private static void root(Canvas c, boolean mirror, double[][] points) {
        for (int y = 0; y < c.h; y++) {
            for (int x = 0; x < c.w; x++) {
                double px = (mirror ? c.w - 1 - x : x) + 0.5;
                double py = y + 0.5;
                double best = 9;
                int color = -1;
                for (int i = 0; i + 1 < points.length; i++) {
                    double[] a = points[i];
                    double[] b = points[i + 1];
                    double vx = b[0] - a[0];
                    double vy = b[1] - a[1];
                    double t = Math.max(0, Math.min(1, ((px - a[0]) * vx + (py - a[1]) * vy) / (vx * vx + vy * vy)));
                    double dx = px - (a[0] + vx * t);
                    double dy = py - (a[1] + vy * t);
                    double r = a[2] + (b[2] - a[2]) * t;
                    double d = Math.hypot(dx, dy) / r;
                    if (d <= 1.0 && d < best) {
                        best = d;
                        double light = -((mirror ? -dx : dx) * 0.75 + dy * 0.65) / r;
                        double grain = noise((i + t) * 5.0 + (dx - dy) * 1.3, 31) - 0.5;
                        color = RAMP[clamp((int) Math.round(2.6 + light * 2.4 + grain * 1.6), 0, 5)];
                    }
                }
                if (color >= 0) {
                    c.set(x, y, color);
                }
            }
        }
    }

    // El fondo de un hueco: cristal oscuro translúcido, con sombra arriba y a la izquierda
    private static int pane(int sx, int sy) {
        if (sy == 0 || sx == 0) {
            return 0xF00B0A0C;
        }
        if (sy == 17 || sx == 17) {
            return 0xD82C2E33;
        }
        return sy == 1 || sx == 1 ? 0xD0101014 : 0xB4141519;
    }

    // El marco del hueco elegido: madera clara dorada de 2 px, con brotes en dos esquinas (26x26; el hueco va en 4..21)
    private static void selected() throws Exception {
        Canvas c = new Canvas(26, 26);
        for (int y = 2; y < 24; y++) {
            for (int x = 2; x < 24; x++) {
                boolean outer = x == 2 || x == 23 || y == 2 || y == 23;
                boolean inner = x == 3 || x == 22 || y == 3 || y == 22;
                if (outer) {
                    c.set(x, y, (x + y) % 5 == 0 ? 0xFFF6C8 : 0xF2DC8A);
                } else if (inner) {
                    c.set(x, y, y == 22 || x == 22 ? 0xA9822E : 0xD8B456);
                }
            }
        }
        // Brotes: arriba a la izquierda y abajo a la derecha
        c.set(1, 2, LEAF_MID);
        c.set(0, 1, LEAF_LIGHT);
        c.set(1, 1, LEAF_LIGHT);
        c.set(2, 1, LEAF_MID);
        c.set(2, 0, LEAF_LIGHT);
        c.set(24, 23, LEAF_MID);
        c.set(25, 24, LEAF_LIGHT);
        c.set(24, 24, LEAF_LIGHT);
        c.set(23, 24, LEAF_MID);
        c.set(23, 25, LEAF_LIGHT);
        c.outline((x, y) -> !(x > 3 && x < 22 && y > 3 && y < 22));
        c.save("slot_selected");
    }

    // La mano izquierda: un hueco tallado con su marco de madera (24x24; el hueco de 18 va en 3..20)
    private static void offhand() throws Exception {
        Canvas c = new Canvas(24, 24);
        for (int y = 1; y < 23; y++) {
            for (int x = 1; x < 23; x++) {
                int sx = x - 3;
                int sy = y - 3;
                if (sx >= 0 && sx < 18 && sy >= 0 && sy < 18) {
                    c.setA(x, y, pane(sx, sy));
                } else if (sx >= -1 && sx <= 18 && sy >= -1 && sy <= 18) {
                    // (el marco de hierro, como en la barra)
                    c.set(x, y, IRON[sy == -1 || sx == -1 ? 4 : 2]);
                } else {
                    int index = y <= 2 ? 5 - (y - 1) : y >= 21 ? 2 - (y - 21) : x <= 2 ? 4 : 2;
                    if (hash(x, y, 11) < 0.06) {
                        index++;
                    }
                    c.set(x, y, RAMP[clamp(index, 0, 5)]);
                }
            }
        }
        c.set(20, 1, VINE);
        c.set(21, 1, VINE_LIGHT);
        c.set(22, 0, LEAF_LIGHT);
        c.set(21, 0, LEAF_MID);
        c.outline((x, y) -> true);
        c.save("slot_offhand");
    }

    // La mano abierta de la casilla de la mano libre (16x16): piel con luz a la izquierda, sombra a la derecha y puño de tela
    private static void freeHand() throws Exception {
        Canvas c = new Canvas(16, 16);
        String[] rows = { "................", "......L.M.......", "....L.L.M.M.....", "....L.L.M.M.....", "....L.L.M.M.....",
                "....L.L.M.M.....", "....LLLMMMD.L...", "....LLMMMMDLM...", "....LMMMMMMMD...", "....LMMMMMMD....", "....LMMMMMD.....",
                ".....MMMMD......", ".....VVVVW......", ".....VVVVW......", "................", "................" };
        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < 16; x++) {
                char k = rows[y].charAt(x);
                if (k != '.') {
                    c.set(x, y, k == 'L' ? 0xF0C49C : k == 'M' ? 0xD9A074 : k == 'D' ? 0xA86E4A : k == 'V' ? VINE_LIGHT : LEAF_DARK);
                }
            }
        }
        c.outline((x, y) -> true);
        c.save("icon_free_hand");
    }

    // Una hojita (7x6, con contorno) de las que brotan en la viga al ganar experiencia
    private static void leaf() throws Exception {
        Canvas c = new Canvas(7, 6);
        String[] rows = { "......", "...LL.", "..LML.", ".LMD..", ".D....", "......" };
        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < rows[y].length(); x++) {
                char k = rows[y].charAt(x);
                if (k != '.') {
                    c.set(x, y, k == 'L' ? LEAF_LIGHT : k == 'M' ? LEAF_MID : LEAF_DARK);
                }
            }
        }
        c.outline((x, y) -> true, 0x14290E);
        c.save("leaf");
    }

    // La rama bajo el retrato (126x10): un tronco de 5 de alto en las filas 3-7, con brotes encima y hojas colgando
    private static void logPortrait() throws Exception {
        int w = 126;
        int h = 10;
        Canvas c = new Canvas(w, h);
        int[] shade = { 5, 4, 3, 2, 1 };
        for (int y = 3; y <= 7; y++) {
            for (int x = 1; x < w - 1; x++) {
                // La punta de la izquierda se afina
                if (x < 4 && (y == 3 || y == 7)) {
                    continue;
                }
                int index = shade[y - 3];
                if (noise(x * 0.33 + y * 6.0, 12) > 0.55) {
                    index--;
                }
                if (hash(x, y, 13) < 0.04) {
                    index++;
                }
                c.set(x, y, RAMP[clamp(index, 0, 5)]);
            }
        }
        for (int[] k : new int[][] { { 30, 5 }, { 88, 5 } }) {
            c.set(k[0], k[1], RAMP[0]);
            c.set(k[0] + 1, k[1], RAMP[1]);
        }
        // Brotes arriba y hojas colgando
        for (int x : new int[] { 14, 47, 76, 103 }) {
            c.set(x, 2, RAMP[3]);
            c.set(x, 1, LEAF_MID);
            c.set(x + 1, 0, LEAF_LIGHT);
            c.set(x - 1, 1, LEAF_LIGHT);
        }
        for (int x : new int[] { 24, 62, 95 }) {
            c.set(x, 8, LEAF_MID);
            c.set(x + 1, 8, LEAF_DARK);
            c.set(x + 1, 9, LEAF_MID);
        }
        for (int x = 2; x < w - 2; x++) {
            if (hash(x, 3, 14) < 0.15) {
                c.set(x, 3, MOSS);
            }
        }
        c.outline((x, y) -> true);
        c.save("log_portrait");
    }

    // ================================================================ el inventario (el interior de un árbol hueco)

    // El panel: un marco de corteza (vetas a lo largo del borde, grietas), el canto de madera cortada más claro y, dentro, la madera
    // oscura del interior del tronco con sus fibras. "period" > 0: el dibujo se repite cada tantos píxeles (para el panel de 9 trozos
    // de Minecraft, que repite los bordes y el centro); "decor": con enredadera, musgo, raíces y setas que sobresalen (ox, oy: dónde
    // empieza el panel dentro de la textura)
    private static void panelArt(Canvas c, int ox, int oy, int pw, int ph, boolean decor, int period) {
        for (int y = oy; y < oy + ph; y++) {
            for (int x = ox; x < ox + pw; x++) {
                int lx = x - ox;
                int ly = y - oy;
                int px = period > 0 ? Math.floorMod(lx, period) : lx;
                int py = period > 0 ? Math.floorMod(ly, period) : ly;
                int left = lx;
                int right = pw - 1 - lx;
                int top = ly;
                int bottom = ph - 1 - ly;
                int e = Math.min(Math.min(left, right), Math.min(top, bottom));
                // Esquinas redondeadas
                if (Math.min(left, right) + Math.min(top, bottom) < 2) {
                    continue;
                }
                int color;
                if (e < 7) {
                    // Corteza: las grietas van a lo largo del borde
                    boolean side = Math.min(left, right) <= Math.min(top, bottom);
                    int along = side ? py : px;
                    int across = side ? px : py;
                    double fissure = noise(along * 0.35, side ? 31 : 32);
                    int index = e == 0 ? 1 : e >= 5 ? 2 : 3;
                    if (Math.floorMod(across * 3 + (int) (fissure * 4), 5) == 0) {
                        index = 0;
                    } else if ((left < 5 || top < 5) && e >= 1 && e <= 2) {
                        index++;
                    }
                    if (hash(px, py, 33) < 0.05) {
                        index++;
                    }
                    color = RAMP[clamp(index, 0, 5)];
                } else if (e == 7) {
                    // El canto de la madera cortada (claro arriba e izquierda)
                    color = (top == 7 || left == 7) ? RAMP[5] : RAMP[4];
                } else if (e == 8) {
                    color = (top == 8 || left == 8) ? RAMP[3] : RAMP[2];
                } else {
                    // Dentro del tronco: madera oscura con fibras verticales, más oscura junto al canto (su sombra)
                    double fiber = noise(px * 0.9, 34) + 0.4 * noise(py * 0.08 + px * 0.5, 35);
                    color = fiber > 0.95 ? 0x2E1D11 : fiber > 0.55 ? 0x271810 : 0x21140C;
                    if (e <= 10 && (top <= 10 || left <= 10)) {
                        color = 0x170D07;
                    } else if (e <= 9) {
                        color = 0x1B100A;
                    }
                }
                c.set(x, y, color);
            }
        }
        if (!decor) {
            return;
        }
        // Enredadera por el borde de arriba, con hojas hacia arriba y musgo
        int prevY = oy + 1;
        for (int x = ox + 2; x < ox + pw - 2; x++) {
            double wave = Math.sin(x * 0.17 + 0.5) + 0.5 * Math.sin(x * 0.045 + 1.0);
            int y = oy + (wave > 0.5 ? 0 : wave > -0.4 ? 1 : 2);
            for (int yy = Math.min(y, prevY); yy <= Math.max(y, prevY); yy++) {
                c.set(x, yy, (x + yy) % 3 == 0 ? VINE_LIGHT : VINE);
            }
            prevY = y;
            if (hash(x, 0, 36) < 0.25) {
                c.set(x, oy + 3, MOSS);
            }
        }
        for (int x = ox + 8; x < ox + pw - 8; x += 11) {
            int lx = x + (int) (hash(x, 1, 37) * 4) - 2;
            int d = hash(x, 2, 38) < 0.5 ? 1 : -1;
            c.set(lx, oy - 1, LEAF_DARK);
            c.set(lx + d, oy - 2, LEAF_MID);
            c.set(lx + 2 * d, oy - 2, LEAF_LIGHT);
            c.set(lx + 2 * d, oy - 3, LEAF_LIGHT);
            c.set(lx - d, oy - 2, LEAF_MID);
            c.set(lx - d, oy - 3, LEAF_LIGHT);
        }
        // Tallos que cuelgan por dentro de las esquinas de arriba
        int[][] hangs = { { ox + 5, 26 }, { ox + 10, 15 }, { ox + 16, 8 }, { ox + 23, 4 }, { ox + pw - 6, 22 }, { ox + pw - 12, 12 },
                { ox + pw - 19, 6 } };
        for (int[] hang : hangs) {
            int hx = hang[0];
            for (int k = 0; k < hang[1]; k++) {
                int yy = oy + 2 + k;
                if (k % 5 == 4) {
                    hx += hash(hx, yy, 39) < 0.5 ? 1 : -1;
                }
                c.set(hx, yy, (k % 2 == 0) ? VINE : VINE_LIGHT);
                if (k % 3 == 2) {
                    int s = (k / 3) % 2 == 0 ? 1 : -1;
                    c.set(hx + s, yy, LEAF_MID);
                    c.set(hx + 2 * s, yy, LEAF_LIGHT);
                    c.set(hx + s, yy + 1, LEAF_DARK);
                }
            }
        }
        // Raíces que salen del borde de abajo
        int bottomY = oy + ph;
        for (int x = ox + 3; x < ox + pw - 3;) {
            int length = 3 + (int) (hash(x, 3, 40) * 6);
            int rx = x;
            for (int k = 0; k < length && bottomY + k < c.h; k++) {
                c.set(rx, bottomY + k, k < 2 ? RAMP[2] : RAMP[1]);
                if (k < 3) {
                    c.set(rx + 1, bottomY + k, RAMP[1]);
                }
                if (k % 2 == 1 && hash(rx, k, 41) < 0.6) {
                    rx += hash(rx, k, 42) < 0.5 ? -1 : 1;
                }
            }
            x += 7 + (int) (hash(x, 4, 43) * 9);
        }
        // Setas en la esquina de abajo a la izquierda y hojas a la derecha
        mushroomAt(c, ox + 3, bottomY - 1);
        mushroomAt(c, ox + 9, bottomY + 1);
        for (int k = 0; k < 3; k++) {
            int lx = ox + pw - 2 + k;
            int ly = oy + ph - 14 + k * 3;
            c.set(lx, ly, LEAF_MID);
            c.set(lx + 1, ly - 1, LEAF_LIGHT);
            c.set(lx + 1, ly, LEAF_DARK);
        }
    }

    private static void mushroomAt(Canvas c, int x, int ground) {
        int red = 0xD8413A;
        for (int[] p : new int[][] { { -1, -3 }, { 0, -3 }, { 1, -3 }, { -2, -2 }, { -1, -2 }, { 0, -2 }, { 1, -2 }, { 2, -2 } }) {
            c.set(x + p[0], ground + p[1], red);
        }
        c.set(x - 1, ground - 2, 0xFFF6E8);
        c.set(x + 1, ground - 3, 0xFFF6E8);
        for (int k = -2; k <= 2; k++) {
            c.set(x + k, ground - 1, 0x9E2A22);
        }
        c.set(x, ground - 1, 0xEFE6CF);
        c.set(x, ground, 0xEFE6CF);
    }

    private static void inventory() throws Exception {
        File sprites = new File(dir.getParentFile(), "sprites");
        // El panel grande de la pantalla del inventario (206 x 237, con 6 de margen a los lados, 8 arriba y 10 abajo para la decoración)
        Canvas panel = new Canvas(218, 255);
        panelArt(panel, 6, 8, 206, 237, true, 0);
        panel.outline((x, y) -> true);
        panel.save("inv_panel");
        // El de 9 trozos (64 x 64, bordes de 16) para las demás pantallas (Curios): se repite cada 32
        Canvas nine = new Canvas(64, 64);
        panelArt(nine, 0, 0, 64, 64, false, 32);
        nine.saveTo(sprites, "panel");
        // Los huecos: cajitas de madera talladas (borde con luz arriba a la izquierda y el fondo hundido)
        slotArt(sprites, "slot", 18, 1, RAMP[4], RAMP[1]);
        slotArt(sprites, "slot_hotbar", 18, 1, 0x8DB65A, 0x3F6A2A);
        slotArt(sprites, "slot_result", 26, 3, RAMP[5], RAMP[1]);
        // El hueco señalado: un borde verde claro y un velo de luz
        Canvas hover = new Canvas(18, 18);
        for (int y = 0; y < 18; y++) {
            for (int x = 0; x < 18; x++) {
                boolean edge = x == 0 || y == 0 || x == 17 || y == 17;
                hover.setA(x, y, edge ? 0xF0D8F5A0 : 0x30F4FFE0);
            }
        }
        hover.saveTo(sprites, "slot_hover");
        // El separador: una ramita con hojitas (178 x 5, con 1 px transparente alrededor: 180 x 7, para que al escalar no se cuele un
        // trozo de otro dibujo del atlas de Minecraft)
        Canvas body = new Canvas(178, 5);
        Canvas divider = body;
        for (int x = 2; x < 176; x++) {
            divider.set(x, 2, RAMP[3]);
            if (x % 7 < 4) {
                divider.set(x, 1, RAMP[4]);
            }
            divider.set(x, 3, RAMP[1]);
        }
        divider.set(1, 2, RAMP[2]);
        divider.set(176, 2, RAMP[2]);
        for (int x = 9; x < 170; x += 13) {
            boolean up = (x / 13) % 2 == 0;
            int y0 = up ? 0 : 4;
            divider.set(x, y0, LEAF_MID);
            divider.set(x + 1, y0, LEAF_LIGHT);
            divider.set(x - 1, up ? 1 : 3, LEAF_DARK);
        }
        Canvas padded = new Canvas(180, 7);
        for (int y = 0; y < 5; y++) {
            for (int x = 0; x < 178; x++) {
                padded.setA(x + 1, y + 1, body.px[y * 178 + x]);
            }
        }
        padded.saveTo(sprites, "divider");
        // La flecha del crafteo: una ramita con punta de hoja hacia la derecha (9 x 9)
        Canvas arrow = new Canvas(9, 9);
        for (int x = 0; x < 5; x++) {
            arrow.set(x, 4, RAMP[4]);
            arrow.set(x, 5, RAMP[2]);
        }
        int[][] tip = { { 5, 2, 1 }, { 5, 3, 1 }, { 6, 3, 1 }, { 5, 4, 2 }, { 6, 4, 2 }, { 7, 4, 1 }, { 5, 5, 2 }, { 6, 5, 3 }, { 7, 5, 3 },
                { 5, 6, 3 }, { 6, 6, 3 }, { 5, 7, 3 } };
        for (int[] p : tip) {
            arrow.set(p[0], p[1], p[2] == 1 ? LEAF_LIGHT : p[2] == 2 ? LEAF_MID : LEAF_DARK);
        }
        arrow.saveTo(sprites, "arrow");
        // El emblema de arriba (72 x 18): un nudo de madera redondo con una gema verde (es un botón) y ramas con hojas a los lados
        Canvas crest = new Canvas(72, 18);
        for (int x = 4; x < 68; x++) {
            if (x > 26 && x < 46) {
                continue;
            }
            crest.set(x, 8, RAMP[4]);
            crest.set(x, 9, RAMP[2]);
            if (x > 8 && x < 63) {
                crest.set(x, 10, RAMP[1]);
            }
        }
        for (int x : new int[] { 10, 18, 52, 60 }) {
            boolean up = x % 4 == 2;
            int y0 = up ? 7 : 11;
            int d = up ? -1 : 1;
            crest.set(x, y0, LEAF_DARK);
            crest.set(x + 1, y0 + d, LEAF_MID);
            crest.set(x + 2, y0 + d, LEAF_LIGHT);
            crest.set(x + 2, y0 + 2 * d, LEAF_LIGHT);
        }
        for (int y = 0; y < 18; y++) {
            for (int x = 26; x < 46; x++) {
                double dx = x + 0.5 - 36.0;
                double dy = y + 0.5 - 9.0;
                double d = Math.hypot(dx, dy);
                if (d <= 4.2) {
                    // La gema: verde, con brillo arriba a la izquierda
                    int g = d < 1.5 && dx < 0 && dy < 0 ? 0xD8FFB0 : (dx + dy < -2 ? 0x9BE36A : dx + dy > 2.5 ? 0x2E7A2A : 0x55B043);
                    crest.set(x, y, g);
                } else if (d <= 5.0) {
                    crest.set(x, y, RIM);
                } else if (d <= 8.6) {
                    crest.set(x, y, ringWood(dx, dy, d, Math.toDegrees(Math.atan2(dy, dx)), 5.0, 3.6, 44));
                }
            }
        }
        crest.outline((x, y) -> true);
        crest.saveTo(sprites, "crest");
        stump();
    }

    // Un hueco: borde de "frame" px (claro arriba e izquierda, oscuro abajo y derecha) y el fondo hundido con su sombra
    private static void slotArt(File sprites, String name, int size, int frame, int light, int dark) throws Exception {
        Canvas c = new Canvas(size, size);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int e = Math.min(Math.min(x, y), Math.min(size - 1 - x, size - 1 - y));
                if (e < frame) {
                    boolean lit = (x == e || y == e) && x < size - 1 - e && y < size - 1 - e;
                    int col = lit ? light : dark;
                    if (frame > 1 && e == 0) {
                        col = OUTLINE;
                    }
                    c.set(x, y, col);
                } else if (e == frame && (x == frame || y == frame)) {
                    c.set(x, y, 0x0D0805);
                } else {
                    c.set(x, y, hash(x, y, 45 + size) < 0.07 ? 0x22160D : 0x170F09);
                }
            }
        }
        if (frame > 1) {
            // Brotes en dos esquinas del hueco del resultado
            c.set(1, 1, LEAF_LIGHT);
            c.set(2, 1, LEAF_MID);
            c.set(1, 2, LEAF_MID);
            c.set(size - 2, size - 2, LEAF_LIGHT);
            c.set(size - 3, size - 2, LEAF_MID);
            c.set(size - 2, size - 3, LEAF_MID);
        }
        c.saveTo(sprites, name);
    }

    // El TOCÓN de un árbol cortado, donde se pone el personaje (112 x 34; el centro de su cara de arriba en la fila 14): la cara cortada
    // con sus anillos, el centro y una grieta; el lado de corteza con grietas; raíces que se abren por el suelo; musgo, una seta y hierba
    private static void stump() throws Exception {
        int w = 112;
        int h = 34;
        Canvas c = new Canvas(w, h);
        double cx = 56.0;
        double rx = 46.0;
        double ry = 10.0;
        double topY = 14.0;
        double baseY = 25.0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double px = x + 0.5;
                double py = y + 0.5;
                double dTop = Math.hypot((px - cx) / rx, (py - topY) / ry);
                double dBase = Math.hypot((px - cx) / rx, (py - baseY) / ry);
                boolean inSide = Math.abs(px - cx) <= rx && py >= topY && dBase <= 1.0;
                if (dTop <= 1.0) {
                    double ring = dTop * 7.0 + 0.4 * noise((Math.atan2(py - topY, px - cx) + Math.PI) * 4.0, 46);
                    int col = Math.floorMod((int) Math.floor(ring), 2) == 0 ? 0xC8965C : 0xAE7C46;
                    if (dTop < 0.12) {
                        col = 0x8A5A30;
                    }
                    if (dTop > 0.9) {
                        col = dTop > 0.96 ? RAMP[1] : RAMP[2];
                    }
                    if (Math.abs((px - cx) * 0.25 - (py - topY) - 1.0) < 0.5 && px > cx && dTop < 0.8) {
                        col = 0x6A4024;
                    }
                    if (py < topY - ry * 0.6 && dTop > 0.85 && hash(x, y, 47) < 0.6) {
                        col = MOSS;
                    }
                    c.set(x, y, col);
                } else if (inSide) {
                    double shade = (px - cx) / rx;
                    int index = shade < -0.5 ? 3 : shade < 0.3 ? 2 : 1;
                    if (Math.floorMod(x + (int) (noise(y * 0.3, 48) * 3), 4) == 0) {
                        index--;
                    }
                    if (py > baseY + ry * 0.6) {
                        index--;
                    }
                    c.set(x, y, RAMP[clamp(index, 0, 5)]);
                }
            }
        }
        // Raíces que se abren por el suelo
        int[][] roots = { { 14, 24, -1 }, { 26, 29, -1 }, { 86, 29, 1 }, { 98, 24, 1 }, { 50, 32, 0 } };
        for (int[] r : roots) {
            int x = r[0];
            int y = r[1];
            for (int k = 0; k < 9; k++) {
                c.set(x, y, k < 4 ? RAMP[2] : RAMP[1]);
                c.set(x, y + 1, RAMP[1]);
                x += r[2] == 0 ? (k % 2 == 0 ? 1 : 0) : r[2];
                if (k % 3 == 2) {
                    y++;
                }
                if (y >= h - 1) {
                    break;
                }
            }
        }
        mushroomAt(c, 92, 27);
        for (int x : new int[] { 20, 34, 41, 69, 77, 104 }) {
            c.set(x, 30, LEAF_MID);
            c.set(x, 29, LEAF_LIGHT);
            c.set(x + 1, 30, LEAF_DARK);
        }
        c.outline((x, y) -> true);
        c.save("stump");
    }

    // ================================================================ los líquidos

    // Mármol con REMOLINOS que se repite sin cortes (32x32): un ruido suave deformado dos veces por otro ruido (los remolinos) y
    // convertido en vetas, en 5 tonos sueltos (pixel art)
    private static void liquid(String name, int[] palette, int seed) throws Exception {
        int n = 32;
        Canvas c = new Canvas(n, n);
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                double qx = fbm(x, y, seed);
                double qy = fbm(x + 11.3, y + 5.7, seed + 1);
                double rx = fbm(x + 9.0 * qx + 1.7, y + 9.0 * qy + 9.2, seed + 2);
                double ry = fbm(x + 9.0 * qx + 8.3, y + 9.0 * qy + 2.8, seed + 3);
                double v = fbm(x + 11.0 * rx, y + 11.0 * ry, seed + 4);
                double q = 0.5 + 0.5 * Math.sin(v * Math.PI * 2.0 * 2.2);
                int index = clamp((int) Math.floor(q * 4.7), 0, 4);
                c.set(x, y, palette[index]);
            }
        }
        c.save(name);
    }

    // Ruido suave que se repite cada 32 px (de 0 a 1): dos escalas (celdas de 8 y de 4 px)
    private static double fbm(double x, double y, int seed) {
        return 0.65 * wrapNoise(x / 8.0, y / 8.0, 4, seed) + 0.35 * wrapNoise(x / 4.0, y / 4.0, 8, seed + 50);
    }

    private static double wrapNoise(double x, double y, int period, int seed) {
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        double fx = x - x0;
        double fy = y - y0;
        double sx = fx * fx * (3 - 2 * fx);
        double sy = fy * fy * (3 - 2 * fy);
        double a = hash(Math.floorMod(x0, period), Math.floorMod(y0, period), seed);
        double b = hash(Math.floorMod(x0 + 1, period), Math.floorMod(y0, period), seed);
        double cc = hash(Math.floorMod(x0, period), Math.floorMod(y0 + 1, period), seed);
        double d = hash(Math.floorMod(x0 + 1, period), Math.floorMod(y0 + 1, period), seed);
        return (a + (b - a) * sx) * (1 - sy) + (cc + (d - cc) * sx) * sy;
    }

    // ================================================================ ayudas

    private interface Allowed {
        boolean test(int x, int y);
    }

    private static final class Canvas {
        final int w;
        final int h;
        final int[] px;

        Canvas(int w, int h) {
            this.w = w;
            this.h = h;
            this.px = new int[w * h];
        }

        void set(int x, int y, int rgb) {
            if (x >= 0 && y >= 0 && x < w && y < h) {
                px[y * w + x] = 0xFF000000 | rgb;
            }
        }

        void setA(int x, int y, int argb) {
            if (x >= 0 && y >= 0 && x < w && y < h) {
                px[y * w + x] = argb;
            }
        }

        int alpha(int x, int y) {
            return x >= 0 && y >= 0 && x < w && y < h ? px[y * w + x] >>> 24 : 0;
        }

        void outline(Allowed allowed) {
            outline(allowed, OUTLINE);
        }

        // Contorno de 1 px alrededor de lo opaco (donde "allowed")
        void outline(Allowed allowed, int color) {
            int[] copy = px.clone();
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if ((copy[y * w + x] >>> 24) != 0 || !allowed.test(x, y)) {
                        continue;
                    }
                    boolean near = false;
                    for (int dy = -1; dy <= 1 && !near; dy++) {
                        for (int dx = -1; dx <= 1 && !near; dx++) {
                            int nx = x + dx;
                            int ny = y + dy;
                            near = nx >= 0 && ny >= 0 && nx < w && ny < h && (copy[ny * w + nx] >>> 24) == 0xFF;
                        }
                    }
                    if (near) {
                        px[y * w + x] = 0xFF000000 | color;
                    }
                }
            }
        }

        void save(String name) throws Exception {
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            img.setRGB(0, 0, w, h, px, 0, w);
            ImageIO.write(img, "png", new File(dir, name + ".png"));
        }

        void saveTo(File folder, String name) throws Exception {
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            img.setRGB(0, 0, w, h, px, 0, w);
            ImageIO.write(img, "png", new File(folder, name + ".png"));
        }
    }

    private static double segDist(double px, double py, double ax, double ay, double bx, double by) {
        double vx = bx - ax;
        double vy = by - ay;
        double t = Math.max(0, Math.min(1, ((px - ax) * vx + (py - ay) * vy) / (vx * vx + vy * vy)));
        return Math.hypot(px - (ax + vx * t), py - (ay + vy * t));
    }

    private static double sq(double v) {
        return v * v;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static int mix(int a, int b, double t) {
        t = Math.max(0, Math.min(1, t));
        int r = (int) Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }

    private static double noise(double x, int seed) {
        int i = (int) Math.floor(x);
        double f = x - i;
        double a = hash(i, seed, 99);
        double b = hash(i + 1, seed, 99);
        double s = f * f * (3 - 2 * f);
        return a + (b - a) * s;
    }

    private static double hash(int x, int y, int seed) {
        long h = x * 73856093L ^ y * 19349663L ^ seed * 83492791L;
        h ^= h >>> 13;
        h *= 0x5bd1e995L;
        h ^= h >>> 15;
        return (h & 0xFFFF) / 65535.0;
    }
}
