import java.awt.image.BufferedImage;
import java.io.File;

import javax.imageio.ImageIO;

// Genera las texturas de Comfy's Climate (textures/gui):
// - heat_vignette.png (128x128): el brillo del calor en los bordes de la pantalla: transparente en el centro y anaranjado, cada vez más
//   rojizo, hacia los bordes (se estira a toda la pantalla)
// - sweat_drop.png (5x7): una gota de sudor en pixel art, clara y algo transparente, con su brillo
// Uso: java herramientas/GenerarClima.java <carpeta textures/gui>
public class GenerarClima {
    public static void main(String[] args) throws Exception {
        File dir = new File(args[0]);
        dir.mkdirs();
        int n = 128;
        BufferedImage vignette = new BufferedImage(n, n, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                double dx = (x + 0.5 - n / 2.0) / (n / 2.0);
                double dy = (y + 0.5 - n / 2.0) / (n / 2.0);
                // Algo más fuerte abajo (como el calor que sube del suelo)
                double r = Math.hypot(dx * 0.95, dy * (dy > 0 ? 1.05 : 0.9));
                double t = smooth((r - 0.55) / 0.6);
                int alpha = (int) Math.round(t * 170);
                int color = mix(0xFFB35A, 0xE0461E, Math.min(1.0, t * 1.2));
                vignette.setRGB(x, y, (alpha << 24) | color);
            }
        }
        ImageIO.write(vignette, "png", new File(dir, "heat_vignette.png"));
        String[] drop = { "..B..", "..B..", ".BLB.", "BLWLB", "BLLLB", "BLLDB", ".BBB." };
        BufferedImage img = new BufferedImage(5, 7, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 7; y++) {
            for (int x = 0; x < 5; x++) {
                char c = drop[y].charAt(x);
                int argb = switch (c) {
                    case 'B' -> 0xC07FB8D8;
                    case 'L' -> 0xA0CDEFFF;
                    case 'W' -> 0xF0FFFFFF;
                    case 'D' -> 0xB09ACFE6;
                    default -> 0;
                };
                img.setRGB(x, y, argb);
            }
        }
        ImageIO.write(img, "png", new File(dir, "sweat_drop.png"));
        System.out.println("ok");
    }

    private static double smooth(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    private static int mix(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }
}
